package app.sirrak.engine.llamacpp.hourglass

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Checks the Kotlin decoder and guard against the Python reference (`js_ref.json`, produced by
 * `make_js_assets.py` in the model repo). Needs two local files, passed as environment variables:
 *   HOURGLASS_GGUF = arabic-char-chat-28m-q8_0-guard.gguf
 *   HOURGLASS_REF  = js_ref.json
 * Skipped when they are absent, so CI without the 36 MB model stays green.
 */
class HourglassParityTest {
    private val gguf = System.getenv("HOURGLASS_GGUF")?.let(::File)
    private val ref = System.getenv("HOURGLASS_REF")?.let(::File)

    private fun ready() = assumeTrue(gguf?.isFile == true && ref?.isFile == true)

    @Test
    fun logitsAndGuardMatchPython() {
        ready()
        val chat = HourglassChat.load(gguf!!)
        val m = chat.model
        val r = Json.parseToJsonElement(ref!!.readText()).jsonObject
        val text = r["text"]!!.jsonPrimitive.content
        val ids = m.encode(text)
        val refIds = r["ids"]!!.jsonArray.map { it.jsonPrimitive.int }
        assertEquals(refIds, ids.toList())
        val logits = r["logits"]!!.jsonArray
        val st = m.newState()
        var maxd = 0f
        var top1 = 0
        ids.forEachIndexed { i, t ->
            val lg = m.step(st, t)
            val rl = logits[i].jsonArray.map { it.jsonPrimitive.float }
            var am = 0
            var ar = 0
            for (j in lg.indices) {
                maxd = maxOf(maxd, abs(lg[j] - rl[j]))
                if (lg[j] > lg[am]) am = j
                if (rl[j] > rl[ar]) ar = j
            }
            if (am == ar) top1++
        }
        println("parity: n=${ids.size} logit_max_abs_diff=$maxd top1=${top1.toDouble() / ids.size}")
        assertTrue("max diff $maxd", maxd < 1e-3f)
        assertEquals(ids.size, top1)

        val g = chat.guard!!
        var mism = 0
        val rows = r["guard"]!!.jsonArray
        for (row in rows) {
            val a = row.jsonArray
            val msg = a[0].jsonPrimitive.content
            val want = a[1].takeUnless { it is JsonNull }?.jsonPrimitive?.content
            val wantRules = a[2].takeUnless { it is JsonNull }?.jsonPrimitive?.content
            val got = g.classify(msg)
            val gotRules = g.classifyRules(msg)
            if (got != want || gotRules != wantRules) {
                if (mism < 10) println("guard mismatch: $msg -> $got/$gotRules, want $want/$wantRules")
                mism++
            }
        }
        println("guard: n=${rows.size} mismatches=$mism")
        assertEquals(0, mism)
    }

    @Test
    fun speedCfgOnAndOff() {
        ready()
        val chat = HourglassChat.load(gguf!!)
        val prompt = chat.promptText(null, "مرحبا، كيف حالك؟")
        for (cfg in listOf(0.5f, 0f)) {
            chat.model.generate(prompt, chat.defaults.copy(cfg = cfg, seed = 1, maxNew = 20)) // warm-up
            var chars = 0
            var ms = 0.0
            for (s in 1L..3L) {
                val res = chat.model.generate(prompt, chat.defaults.copy(cfg = cfg, seed = s))
                chars += res.genChars
                ms += res.genMs
                println("cfg=$cfg seed=$s: ${res.text}")
            }
            println("speed: cfg=$cfg chars=$chars ms_per_char=${"%.1f".format(ms / maxOf(chars, 1))}")
        }
        println("guard sample: " + chat.guard?.check("ما عاصمة كندا؟"))
    }
}
