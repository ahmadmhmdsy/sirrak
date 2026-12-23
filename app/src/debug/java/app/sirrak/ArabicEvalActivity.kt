package app.sirrak

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.GenerationParams
import app.sirrak.core.runtime.GgufFile
import app.sirrak.engine.llamacpp.LlamaCppEngine
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * 2.8 (docs/89 step 12, AC-11): debug-only harness for the Arabic task set. It pushes nothing into
 * the app; the host script (`docs/2.8-arabic-eval/run.ps1`) places `tasks.json` in
 * `files/arabic-eval/` and the GGUF models in `files/models/`, then starts this activity:
 *
 *   adb shell am start -n app.sirrak/.ArabicEvalActivity --es models "qwen2.5-0.5b-instruct-q4_k_m.gguf"
 *
 * For each task it asks the prompt through the real [LlamaCppEngine] (the same tokenizer, chat
 * template, sampler and native build the chat screen uses) and writes every raw answer and its
 * elapsed time to `files/arabic-eval/results/<model>.json`. The machine checks live on the host
 * (`score.ps1`), not here: the harness must not pre-judge the model. Debug source set only, so a
 * release build never contains this activity. This measures answer properties a machine can see; it
 * does not show that answers are good.
 */
class ArabicEvalActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val out = File(filesDir, "arabic-eval").apply { mkdirs() }
        val resultsDir = File(out, "results").apply { mkdirs() }
        val requested = intent.getStringExtra("models")
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val models = File(filesDir, "models").listFiles().orEmpty()
            .filter { it.isFile && it.extension.equals("gguf", ignoreCase = true) }
            .filter { requested.isEmpty() || it.name in requested }
            .sortedBy { it.name }
        val tasks = readTasks(File(out, "tasks.json"))
        // The chat screen always sends a model the app's default system prompt unless the user set
        // their own; measuring the raw user prompt alone would test a configuration the app never
        // runs. This reads the same asset the composition reads (assets/config/app.json).
        val systemPrompt = appDefaultSystemPrompt()

        scope.launch {
            val state = JSONObject()
            state.put("phase", "starting")
            state.put("done", false)
            state.put("taskCount", tasks.size)
            state.put("modelCount", models.size)
            state.put("startedAt", System.currentTimeMillis())
            writeAtomically(File(out, "state.json"), state.toString(2))
            if (tasks.isEmpty() || models.isEmpty()) {
                state.put("phase", "nothing-to-run")
                state.put("done", true)
                writeAtomically(File(out, "state.json"), state.toString(2))
                Log.w(TAG, "Arabic eval: tasks=" + tasks.size + " models=" + models.size)
                finishLater()
                return@launch
            }

            for ((index, file) in models.withIndex()) {
                val installed = GgufFile.toInstalledModel(file)
                if (installed == null) {
                    Log.w(TAG, "skipping unreadable GGUF " + file.name)
                    continue
                }
                state.put("phase", "loading")
                state.put("model", file.name)
                state.put("modelIndex", index)
                writeAtomically(File(out, "state.json"), state.toString(2))
                Log.i(TAG, "Arabic eval loading " + file.name + " (" + installed.sizeLabel + ")")

                val engine = LlamaCppEngine(
                    engineDisplayName = file.name,
                    defaultSystemPrompt = systemPrompt,
                    defaultContextTokens = CONTEXT_TOKENS,
                    defaultMaxTokens = MAX_TOKENS,
                    defaultTemperature = 0f,
                    defaultTopP = 1f,
                    defaultTopK = 1,
                )
                val result = JSONObject()
                result.put("model", file.name)
                result.put("displayName", installed.displayName)
                result.put("sizeBytes", installed.sizeBytes)
                result.put("contextTokens", CONTEXT_TOKENS)
                result.put("maxTokens", MAX_TOKENS)
                result.put("decoding", "greedy: temperature 0, topP 1, topK 1, seed 0")
                result.put("systemPrompt", systemPrompt)
                result.put("promptSource", "assets/config/app.json engine.systemPrompt (the app default, no user override)")
                result.put("startedAt", System.currentTimeMillis())
                result.put("items", JSONArray())
                val resultFile = File(resultsDir, file.name.removeSuffix(".gguf") + ".json")
                writeAtomically(resultFile, result.toString(2))

                var loadError: String? = null
                try {
                    engine.load(installed, contextTokens = CONTEXT_TOKENS)
                } catch (t: Throwable) {
                    loadError = t.message ?: t.javaClass.simpleName
                }
                if (loadError != null || engine.status.value !is EngineStatus.Ready) {
                    val reason = loadError ?: (engine.status.value as? EngineStatus.Failed)?.reason ?: "not-ready"
                    Log.w(TAG, "Arabic eval load failed for " + file.name + ": " + reason)
                    result.put("loaded", false)
                    result.put("error", reason)
                    result.put("finishedAt", System.currentTimeMillis())
                    writeAtomically(resultFile, result.toString(2))
                    engine.close()
                    continue
                }
                result.put("loaded", true)
                writeAtomically(resultFile, result.toString(2))
                Log.i(TAG, "Arabic eval loaded " + file.name)

                val options = GenerationOptions(
                    params = GenerationParams(
                        temperature = 0f,
                        topP = 1f,
                        topK = 1,
                        maxTokens = MAX_TOKENS,
                        repeatPenalty = 1.0f,
                        minP = 0f,
                        typicalP = 1f,
                        seed = 0,
                        stop = listOf("<|im_end|>", "<|endoftext|>", "</s>"),
                    ),
                    systemPrompt = systemPrompt,
                )

                for ((taskIndex, task) in tasks.withIndex()) {
                    state.put("phase", "running")
                    state.put("model", file.name)
                    state.put("taskIndex", taskIndex)
                    state.put("taskCount", tasks.size)
                    state.put("taskId", task.id)
                    writeAtomically(File(out, "state.json"), state.toString(2))

                    val builder = StringBuilder()
                    var failure: String? = null
                    val started = System.currentTimeMillis()
                    withTimeoutOrNull(ITEM_TIMEOUT_MS) {
                        engine.stream(task.prompt, emptyList(), options).collect { chunk ->
                            when (chunk) {
                                is EngineChunk.Delta -> builder.append(chunk.text)
                                is EngineChunk.Failed -> failure = chunk.reason
                                else -> Unit
                            }
                        }
                    }
                    val elapsed = System.currentTimeMillis() - started
                    val record = JSONObject()
                    record.put("id", task.id)
                    record.put("category", task.category)
                    record.put("prompt", task.prompt)
                    record.put("output", builder.toString().trim())
                    record.put("elapsedMs", elapsed)
                    record.put("failed", failure ?: JSONObject.NULL)
                    if (builder.isBlank() && failure == null) record.put("failed", "timeout-or-empty")
                    result.getJSONArray("items").put(record)
                    writeAtomically(resultFile, result.toString(2))
                    Log.i(TAG, "Arabic eval " + file.name + " " + task.id + " in " + elapsed + "ms: " + builder.toString().replace("\n", " ").take(100))
                }

                result.put("finishedAt", System.currentTimeMillis())
                writeAtomically(resultFile, result.toString(2))
                Log.i(TAG, "Arabic eval finished " + file.name)
                engine.close()
                delay(1500)
            }

            state.put("phase", "done")
            state.put("done", true)
            state.put("finishedAt", System.currentTimeMillis())
            writeAtomically(File(out, "state.json"), state.toString(2))
            Log.i(TAG, "Arabic eval all models done")
            finishLater()
        }
    }

    private fun finishLater() {
        runOnUiThread {
            // Keep the process alive briefly so the host can read the final files.
            window.decorView.postDelayed({ finish() }, FINISH_DELAY_MS)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private data class EvalTask(val id: String, val category: String, val prompt: String)

    /** The app's default system prompt, read from the same asset the composition reads. */
    private fun appDefaultSystemPrompt(): String = runCatching {
        val json = assets.open("config/app.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        JSONObject(json).optJSONObject("engine")?.optString("systemPrompt").orEmpty()
    }.onFailure { Log.w(TAG, "could not read config/app.json", it) }.getOrDefault("")

    private fun readTasks(file: File): List<EvalTask> {
        if (!file.isFile) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val array = root.getJSONArray("tasks")
            (0 until array.length()).map { index ->
                val task = array.getJSONObject(index)
                EvalTask(
                    id = task.getString("id"),
                    category = task.optString("category", ""),
                    prompt = task.getString("prompt"),
                )
            }
        }.onFailure { Log.e(TAG, "could not read tasks.json", it) }.getOrDefault(emptyList())
    }

    private fun writeAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }

    private companion object {
        const val TAG = "ArabicEval"
        const val CONTEXT_TOKENS = 2048
        const val MAX_TOKENS = 256
        const val ITEM_TIMEOUT_MS = 180_000L
        const val FINISH_DELAY_MS = 5_000L
    }
}
