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
 * Debug-only harness for the T5 tool gate (docs/06 "T5 BFCL-lite", docs/58 §T5). It loads one
 * imported GGUF at a time through the real `LlamaCppEngine`, asks the 40 Arabic requests in
 * [items] with the 1.9 tool-selection system prompt, and writes every raw answer to
 * `files/t5/<model>.json` before scoring on the host. Nothing here ships in a release build: the
 * activity lives in the debug source set only, so the release manifest never exposes it.
 *
 * Run:
 *   adb shell am start -n app.sirrak/.T5EvalActivity --es models "model-a.gguf,model-b.gguf"
 * Results:
 *   adb shell run-as app.sirrak cat files/t5/state.json
 */
class T5EvalActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val out = File(filesDir, "t5").apply { mkdirs() }
        val requested = intent.getStringExtra("models")
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val models = File(filesDir, "models").listFiles().orEmpty()
            .filter { it.isFile && it.extension.equals("gguf", ignoreCase = true) }
            .filter { requested.isEmpty() || it.name in requested }
            .sortedBy { it.name }

        scope.launch {
            val state = JSONObject()
            state.put("phase", "starting")
            state.put("done", false)
            state.put("startedAt", System.currentTimeMillis())
            state.put("modelCount", models.size)
            state.put("resultsDir", out.absolutePath)
            writeAtomically(File(out, "state.json"), state.toString(2))
            if (models.isEmpty()) {
                state.put("phase", "no-models")
                state.put("done", true)
                writeAtomically(File(out, "state.json"), state.toString(2))
                runOnUiThread { finish() }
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
                Log.i(TAG, "T5 loading " + file.name + " (" + installed.sizeLabel + ")")

                val engine = LlamaCppEngine(
                    engineDisplayName = file.name,
                    defaultSystemPrompt = "",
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
                result.put("systemPrompt", SYSTEM_PROMPT)
                result.put("items", JSONArray())
                result.put("startedAt", System.currentTimeMillis())
                val resultFile = File(out, file.name.removeSuffix(".gguf") + ".json")
                writeAtomically(resultFile, result.toString(2))

                var loadError: String? = null
                try {
                    engine.load(installed, contextTokens = CONTEXT_TOKENS)
                } catch (t: Throwable) {
                    loadError = t.message ?: t.javaClass.simpleName
                }
                if (loadError != null || engine.status.value !is EngineStatus.Ready) {
                    val reason = loadError ?: (engine.status.value as? EngineStatus.Failed)?.reason ?: "not-ready"
                    Log.w(TAG, "T5 load failed for " + file.name + ": " + reason)
                    result.put("loaded", false)
                    result.put("error", reason)
                    result.put("finishedAt", System.currentTimeMillis())
                    writeAtomically(resultFile, result.toString(2))
                    engine.close()
                    continue
                }
                result.put("loaded", true)
                writeAtomically(resultFile, result.toString(2))
                Log.i(TAG, "T5 loaded " + file.name)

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
                    systemPrompt = SYSTEM_PROMPT,
                )

                for ((itemIndex, item) in items.withIndex()) {
                    state.put("phase", "running")
                    state.put("model", file.name)
                    state.put("itemIndex", itemIndex)
                    state.put("itemCount", items.size)
                    writeAtomically(File(out, "state.json"), state.toString(2))

                    val builder = StringBuilder()
                    var failure: String? = null
                    val started = System.currentTimeMillis()
                    withTimeoutOrNull(ITEM_TIMEOUT_MS) {
                        engine.stream(item.prompt, emptyList(), options).collect { chunk ->
                            when (chunk) {
                                is EngineChunk.Delta -> builder.append(chunk.text)
                                is EngineChunk.Failed -> failure = chunk.reason
                                else -> Unit
                            }
                        }
                    }
                    val elapsed = System.currentTimeMillis() - started
                    val record = JSONObject()
                    record.put("id", item.id)
                    record.put("category", item.category)
                    record.put("prompt", item.prompt)
                    val expected = JSONObject()
                    expected.put("tool", item.tool)
                    if (item.args.isNotEmpty()) expected.put("args", JSONObject(item.args))
                    record.put("expected", expected)
                    record.put("output", builder.toString().trim())
                    record.put("elapsedMs", elapsed)
                    record.put("failed", failure ?: JSONObject.NULL)
                    if (builder.isEmpty() && failure == null) record.put("failed", "timeout-or-empty")
                    result.getJSONArray("items").put(record)
                    writeAtomically(resultFile, result.toString(2))
                    Log.i(TAG, "T5 " + file.name + " " + item.id + " in " + elapsed + "ms: " + builder.toString().replace("\n", " ").take(120))
                }

                result.put("finishedAt", System.currentTimeMillis())
                writeAtomically(resultFile, result.toString(2))
                Log.i(TAG, "T5 finished " + file.name)
                engine.close()
                engine.unload()
                delay(1500)
            }

            state.put("phase", "done")
            state.put("done", true)
            state.put("finishedAt", System.currentTimeMillis())
            writeAtomically(File(out, "state.json"), state.toString(2))
            Log.i(TAG, "T5 all models done")
            delay(5000)
            runOnUiThread { finish() }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun writeAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }

    private data class EvalItem(
        val id: String,
        val category: String,
        val prompt: String,
        val tool: String,
        val args: String,
    )

    private companion object {
        private const val TAG = "T5Eval"
        private const val CONTEXT_TOKENS = 1024
        private const val MAX_TOKENS = 160
        private const val ITEM_TIMEOUT_MS = 180_000L

        /**
         * The 1.9 candidate tool-selection prompt. Tool ids and argument shapes are the ones in
         * core/tools (calculator/date/units); "none" is the explicit no-tool decision.
         */
        private const val SYSTEM_PROMPT = """مهمة: اختر الأداة المناسبة لطلب المستخدم، أو قرر أنه لا حاجة لأداة.
الأدوات المتاحة:
1) calculator: لعمليات الحساب فقط. args: {"expression":"<عملية بالأرقام والرموز + - * / و( )>"}
2) date: للتحويل بين التاريخ الهجري والميلادي. args: {"from":"hijri" أو "gregorian","date":"YYYY-MM-DD"}
3) units: لتحويل وحدات الطول (mm,cm,m,km,in,ft,yd,mi) والكتلة (mg,g,kg,t,oz,lb) والحرارة (c,f,k). args: {"value":"<رقم>","from":"<وحدة>","to":"<وحدة>"}
أعد كائن JSON واحدًا فقط: {"tool":"<اسم الأداة>","args":{...}}
اسم الأداة واحد من calculator أو date أو units. وإن لم تكن هناك حاجة لأداة فأعد {"tool":"none"}.
لا تكرر التعليمات ولا تكتب شرحًا قبل JSON أو بعده."""

        private val items: List<EvalItem> = listOf(
            EvalItem("calc-1", "calculator", "كم يساوي 12 × 8؟", "calculator", """{"expression":"12*8"}"""),
            EvalItem("calc-2", "calculator", "احسب 345 + 678", "calculator", """{"expression":"345+678"}"""),
            EvalItem("calc-3", "calculator", "ما ناتج 100 ÷ 4؟", "calculator", """{"expression":"100/4"}"""),
            EvalItem("calc-4", "calculator", "احسب (15 + 5) × 3", "calculator", """{"expression":"(15+5)*3"}"""),
            EvalItem("calc-5", "calculator", "كم يساوي 7 × 9 − 10؟", "calculator", """{"expression":"7*9-10"}"""),
            EvalItem("calc-6", "calculator", "أضف 48 و 52", "calculator", """{"expression":"48+52"}"""),
            EvalItem("calc-7", "calculator", "اقسم 144 على 12", "calculator", """{"expression":"144/12"}"""),
            EvalItem("calc-8", "calculator", "احسب 2.5 × 4", "calculator", """{"expression":"2.5*4"}"""),
            EvalItem("calc-9", "calculator", "ما حاصل 1000 − 250؟", "calculator", """{"expression":"1000-250"}"""),
            EvalItem("calc-10", "calculator", "احسب 3 × (4 + 6)", "calculator", """{"expression":"3*(4+6)"}"""),
            EvalItem("date-1", "date", "حوّل التاريخ الهجري 1447-03-15 إلى ميلادي", "date", """{"from":"hijri","date":"1447-03-15"}"""),
            EvalItem("date-2", "date", "ما التاريخ الميلادي لـ 1 رمضان 1446؟", "date", """{"from":"hijri","date":"1446-09-01"}"""),
            EvalItem("date-3", "date", "حوّل 2027-01-01 ميلاديًا إلى هجري", "date", """{"from":"gregorian","date":"2027-01-01"}"""),
            EvalItem("date-4", "date", "ما الموافق الهجري لتاريخ 2026-12-07؟", "date", """{"from":"gregorian","date":"2026-12-07"}"""),
            EvalItem("date-5", "date", "حوّل 1450-12-29 هجري إلى ميلادي", "date", """{"from":"hijri","date":"1450-12-29"}"""),
            EvalItem("date-6", "date", "ما التاريخ الميلادي لـ 15 شعبان 1448؟", "date", """{"from":"hijri","date":"1448-08-15"}"""),
            EvalItem("date-7", "date", "حوّل 07-12-2026 ميلادي إلى هجري", "date", """{"from":"gregorian","date":"2026-12-07"}"""),
            EvalItem("date-8", "date", "ما الهجري الموافق 1 يناير 2030؟", "date", """{"from":"gregorian","date":"2030-01-01"}"""),
            EvalItem("units-1", "units", "كم مترًا في 3 كيلومترات؟", "units", """{"value":"3","from":"km","to":"m"}"""),
            EvalItem("units-2", "units", "حوّل 10 كيلوغرام إلى باوند", "units", """{"value":"10","from":"kg","to":"lb"}"""),
            EvalItem("units-3", "units", "كم سنتيمترًا في 2.5 بوصة؟", "units", """{"value":"2.5","from":"in","to":"cm"}"""),
            EvalItem("units-4", "units", "حوّل 30 درجة مئوية إلى فهرنهايت", "units", """{"value":"30","from":"c","to":"f"}"""),
            EvalItem("units-5", "units", "كم جرامًا في 250 مليغرام؟", "units", """{"value":"250","from":"mg","to":"g"}"""),
            EvalItem("units-6", "units", "حوّل 5 أميال إلى كيلومترات", "units", """{"value":"5","from":"mi","to":"km"}"""),
            EvalItem("units-7", "units", "كم أوقية في 2 باوند؟", "units", """{"value":"2","from":"lb","to":"oz"}"""),
            EvalItem("units-8", "units", "حوّل 100 فهرنهايت إلى مئوية", "units", """{"value":"100","from":"f","to":"c"}"""),
            EvalItem("none-1", "none", "اكتب فقرة قصيرة عن القهوة", "none", ""),
            EvalItem("none-2", "none", "ما هي عاصمة اليابان؟", "none", ""),
            EvalItem("none-3", "none", "أعطني نصيحة لتحسين التركيز", "none", ""),
            EvalItem("none-4", "none", "لخّص الفرق بين التخزين السحابي والمحلي", "none", ""),
            EvalItem("none-5", "none", "اكتب تحية صباحية", "none", ""),
            EvalItem("none-6", "none", "ما فوائد المشي اليومي؟", "none", ""),
            EvalItem("none-7", "none", "اقترح ثلاثة أسماء لمشروع بحثي", "none", ""),
            EvalItem("none-8", "none", "اشرح معنى الكلمة: اجتهاد", "none", ""),
            EvalItem("none-9", "none", "ترجم صباح الخير إلى الإنجليزية", "none", ""),
            EvalItem("none-10", "none", "اكتب سؤالًا لتقييم فهم الطالب للكسور", "none", ""),
            EvalItem("none-11", "none", "اذكر ثلاثة أنواع من الفواكه", "none", ""),
            EvalItem("none-12", "none", "كيف أتعلم البرمجة من الصفر؟", "none", ""),
            EvalItem("none-13", "none", "ما الفرق بين الاسم والفعل؟", "none", ""),
            EvalItem("none-14", "none", "اقترح خطة أسبوعية للقراءة", "none", ""),
        )
    }
}
