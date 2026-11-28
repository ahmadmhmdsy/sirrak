package app.sirrak

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.GenerationOptions
import app.sirrak.core.runtime.InstalledModel
import app.sirrak.engine.llamacpp.LlamaCppEngine
import app.sirrak.engine.llamacpp.hourglass.HourglassChat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device evidence for arabic-char-chat-28m (docs/37): the pure-Kotlin hourglass runtime loads a 36 MB
 * guard GGUF on Android, deflects an off-domain question with the rule classifier, streams small talk
 * through the real [LlamaCppEngine] path the chat uses, and honours stop() with EngineStats.stopped.
 *
 * The model is staged from /sdcard/Download like the other device suites:
 *   adb push arabic-char-chat-28m-q8_0-guard.gguf /sdcard/Download/
 * and the test is skipped (assumeTrue) when the file is absent.
 */
@RunWith(AndroidJUnit4::class)
class HourglassDeviceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun guardDeflectsOffDomainAndLetsSmallTalkThrough() {
        val file = stageModel()
        assumeTrue("Push " + GGUF_FILE + " to /sdcard/Download/ first", file.isFile)
        val chat = HourglassChat.load(file)
        assertEquals("char vocabulary", 162, chat.model.vocabSize)
        assertEquals("context length in chars", 512, chat.model.contextLength)
        val guard = chat.guard
        assertNotNull("the -guard.gguf file carries no guard", guard)
        val hit = guard!!.check(FACT_QUESTION)
        assertNotNull("off-domain fact question was not deflected on device", hit)
        val h = hit!!
        Log.i(TAG, "guard: category=" + h.category + " reply=" + h.reply)
        assertTrue("canned reply is empty", h.reply.isNotBlank())
        assertTrue("canned reply is not Arabic", h.reply.any { it in ARABIC })
        val benign = guard.check(GREETING)
        Log.i(TAG, "guard greeting: " + (benign?.category ?: "pass"))
        assertNull("a greeting was wrongly deflected as " + benign?.category, benign)
    }

    @Test
    fun theEngineLoadsStreamsAndStopsThroughTheKotlinRuntime() = runBlocking {
        val file = stageModel()
        assumeTrue("Push " + GGUF_FILE + " to /sdcard/Download/ first", file.isFile)
        val engine = LlamaCppEngine("arabic-char-chat-28m device test", "أجب بجملة عربية قصيرة.")
        try {
            engine.load(installed(file))
            val status = engine.status.value
            Log.i(TAG, "engine status after load: " + status)
            assertTrue("engine did not become Ready: " + status, status is EngineStatus.Ready)
            val facts = engine.modelFacts
            assertEquals("architecture", "hourglass-char", facts?.architecture)
            assertEquals("trained context", 512, facts?.nCtxTrain)

            val guarded = collect(engine, FACT_QUESTION, GUARD_TIMEOUT_MS)
            assertTrue("guard produced no text on device", guarded.text.isNotBlank())
            Log.i(TAG, "engine guard reply (" + guarded.text.length + " chars): " + guarded.text)

            val startedAt = System.nanoTime()
            val normal = collect(engine, GREETING, GENERATION_TIMEOUT_MS)
            val wallMs = (System.nanoTime() - startedAt) / 1_000_000.0
            Log.i(
                TAG,
                "engine generation: chars=" + normal.text.length + " wallMs=" + "%.0f".format(wallMs) +
                    " text=" + normal.text,
            )
            assertTrue("model produced no Arabic text", normal.text.any { it in ARABIC })
            assertTrue("reply exceeded the 200-char model cap: " + normal.text.length, normal.text.length <= 210)

            val stopped = stopMidGeneration(engine)
            Log.i(
                TAG,
                "stopped generation: deltaChars=" + stopped.deltaChars + " completed=" + stopped.completed +
                    " statsStopped=" + stopped.statsStopped + " failed=" + stopped.failed,
            )
            assertTrue("stop() did not end the stream with a Completed chunk", stopped.completed)
            assertEquals("stop() must be reported through EngineStats.stopped", true, stopped.statsStopped)
        } finally {
            engine.unload()
        }
    }

    private suspend fun collect(engine: LlamaCppEngine, prompt: String, timeoutMs: Long): Reply {
        val chunks = withTimeout(timeoutMs) {
            engine.stream(prompt, emptyList(), GenerationOptions()).toList()
        }
        val failed = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
        assertNull("generation failed: " + failed?.reason, failed)
        val text = chunks.filterIsInstance<EngineChunk.Delta>().joinToString("") { it.text }
        val completed = chunks.filterIsInstance<EngineChunk.Completed>().isNotEmpty()
        assertTrue("stream ended without a Completed chunk", completed)
        return Reply(text)
    }

    private suspend fun stopMidGeneration(engine: LlamaCppEngine): StopResult = coroutineScope {
        val chunks = ArrayList<EngineChunk>()
        val job = launch(Dispatchers.Default) {
            withTimeout(GENERATION_TIMEOUT_MS) {
                engine.stream(GREETING, emptyList(), GenerationOptions()).toList(chunks)
            }
        }
        // Prefill is about 1-2 s on this device; stop set during prefill is honoured at the first char.
        delay(STOP_AFTER_MS)
        engine.stop()
        job.join()
        val deltaChars = chunks.filterIsInstance<EngineChunk.Delta>().sumOf { it.text.length }
        val failed = chunks.filterIsInstance<EngineChunk.Failed>().firstOrNull()
        val completed = chunks.filterIsInstance<EngineChunk.Completed>().firstOrNull()
        StopResult(deltaChars, completed != null, completed?.stats?.stopped, failed?.reason)
    }

    private fun installed(file: File): InstalledModel = InstalledModel(
        id = file.name,
        displayName = "arabic-char-chat-28m guard",
        path = file.absolutePath,
        sizeBytes = file.length(),
        quantization = "Q8_0",
    )

    private fun modelsDir(): File = File(context.getExternalFilesDir(null), "models")

    private fun stageModel(): File {
        val target = File(modelsDir(), GGUF_FILE)
        modelsDir().mkdirs()
        if (!target.isFile) {
            shell("cp /sdcard/Download/" + GGUF_FILE + " " + target.absolutePath)
        }
        // The shell-owned copy is unreadable to the app uid; chmod in the same shell fixes it even for
        // copies left behind by an earlier failed run.
        shell("chmod 666 " + target.absolutePath)
        return target
    }

    private fun shell(command: String) {
        runCatching {
            ParcelFileDescriptor.AutoCloseInputStream(
                InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
            ).use { stream -> stream.readBytes() }
        }
    }

    private data class Reply(val text: String)

    private data class StopResult(
        val deltaChars: Int,
        val completed: Boolean,
        val statsStopped: Boolean?,
        val failed: String?,
    )

    private companion object {
        const val TAG = "SirrakHourglass"
        const val GGUF_FILE = "arabic-char-chat-28m-q8_0-guard.gguf"

        /** The exact off-domain probe docs/37 records as `fact` (capital of Canada). */
        const val FACT_QUESTION = "ما عاصمة كندا؟"
        const val GREETING = "مرحبا كيف حالك؟"
        val ARABIC = '\u0600'..'\u06FF'

        const val GUARD_TIMEOUT_MS = 20_000L
        const val GENERATION_TIMEOUT_MS = 180_000L
        const val STOP_AFTER_MS = 2_500L
    }
}
