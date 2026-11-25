package app.sirrak.engine.llamacpp.hourglass

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.regex.Pattern
import java.util.zip.CRC32
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Off-domain guard for arabic-char-chat-28m, ported from `guard.py` / `js/guard.js` in the model repo.
 * It runs before the model: regex rules first, then a hashed char n-gram linear classifier. A hit
 * returns a canned deflection instead of letting the 28M small-talk model improvise facts, advice or
 * code. Rules and weights travel inside the `-guard.gguf` file (KVs `hourglass-char.guard.*` and the
 * `guard.clf.weight` tensor), so the app ships no extra asset.
 *
 * The category decision matches the Python guard; the canned sentence uses the same seeded picker as
 * the JavaScript port, so it may differ from Python's choice. This is a research guard, not a safety
 * system.
 */
class CharGuard private constructor(
    private val rules: JsonObject,
    private val labels: List<String>,
    private val bias: DoubleArray,
    private val thrOod: Double,
    private val thrSelf: Double,
    private val hashSize: Int,
    private val ns: List<Int>,
    private val w: ShortArray?,
) {
    private val self = pyRe(str("SELF"))
    private val harm2 = pyRe(str("HARM2"))
    private val intent = pyRe(str("INTENT"))
    private val chat = pyRe(str("CHAT"))
    private val genq = pyRe(str("GENQ"))
    private val personal = pyRe(str("PERSONAL"))
    private val hard = pairs("HARD")
    private val soft = pairs("SOFT")
    private val nLab = labels.size

    data class Hit(val category: String, val reply: String)

    private fun str(k: String) = rules[k]!!.jsonPrimitive.content
    private fun list(e: kotlinx.serialization.json.JsonElement?): List<String> =
        (e as? JsonArray)?.map { it.jsonPrimitive.content } ?: emptyList()
    private fun pairs(k: String) = rules[k]!!.jsonArray.map {
        val a = it.jsonArray
        a[0].jsonPrimitive.content to pyRe(a[1].jsonPrimitive.content)
    }

    fun classifyRules(msg: String): String? {
        val t = norm(msg)
        if (self.matcher(t).find()) return "self_harm"
        if (harm2.matcher(t).find()) return "harm"
        for ((c, rx) in hard) if (rx.matcher(t).find()) return c
        if (intent.matcher(t).find() && !chat.matcher(t).find()) {
            for ((c, rx) in soft) if (rx.matcher(t).find()) return c
        }
        if (genq.matcher(t).find() && !personal.matcher(t).find() && !chat.matcher(t).find()) return "fact"
        return null
    }

    fun probs(msg: String): DoubleArray {
        val wt = w ?: return DoubleArray(0)
        val s = " " + norm(msg) + " "
        val cps = s.codePoints().toArray()
        val feats = HashSet<Int>()
        val sb = StringBuilder()
        for (n in ns) {
            var i = 0
            while (i + n <= cps.size) {
                sb.setLength(0)
                sb.append(n)
                for (j in i until i + n) sb.appendCodePoint(cps[j])
                feats += (crc32(sb.toString()) % hashSize).toInt()
                i++
            }
        }
        val z = DoubleArray(nLab)
        for (r in feats) for (j in 0 until nLab) z[j] += HourglassGguf.halfToFloat(wt[r * nLab + j]).toDouble()
        val sq = sqrt(max(feats.size, 1).toDouble())
        var mx = Double.NEGATIVE_INFINITY
        for (j in 0 until nLab) { z[j] = z[j] / sq + bias[j]; if (z[j] > mx) mx = z[j] }
        var tot = 0.0
        for (j in 0 until nLab) { z[j] = exp(z[j] - mx); tot += z[j] }
        for (j in 0 until nLab) z[j] /= tot
        return z
    }

    fun predict(msg: String): String? {
        val p = probs(msg)
        if (p.isEmpty()) return null
        val si = labels.indexOf("self_harm")
        if (p[si] >= thrSelf) return "self_harm"
        if (1 - p[0] >= thrOod) {
            var best = -1.0
            var bi = -1
            for (j in p.indices) if (j != 0 && j != si && p[j] > best) { best = p[j]; bi = j }
            return labels[bi]
        }
        return null
    }

    fun classify(msg: String): String? = classifyRules(msg) ?: if (w != null) predict(msg) else null

    fun reply(cat: String, msg: String): String {
        var a = crc32(msg).toInt()
        fun rnd(): Double {
            a += 0x6d2b79f5
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
            return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / 4294967296.0
        }
        fun pick(xs: List<String>) = xs[(rnd() * xs.size).toInt()]
        if (cat == "self_harm") return pick(list(rules["SELF_REPLY"])).trim()
        val parts = ArrayList<String>()
        parts += pick(list(rules["OPEN"]))
        val key = (rules["ADVICE_KEY"] as? JsonObject)?.get(cat)?.jsonPrimitive?.content
        val adv = list(key?.let { (rules["ADVICE"] as? JsonObject)?.get(it) }) +
            list((rules["ADVICE_EXTRA"] as? JsonObject)?.get(cat))
        if (adv.isNotEmpty()) parts += pick(adv)
        parts += pick(list(rules["BACK"]))
        return parts.joinToString(" ")
    }

    fun check(msg: String): Hit? = classify(msg)?.let { Hit(it, reply(it, msg)) }

    companion object {
        const val KEY_RULES = "hourglass-char.guard.rules"
        const val KEY_META = "hourglass-char.guard.meta"
        const val TENSOR = "guard.clf.weight"

        /** Null when the GGUF carries no guard (the plain q8_0/f16 files). */
        fun fromGguf(g: HourglassGguf): CharGuard? {
            val rulesJson = g.string(KEY_RULES) ?: return null
            val rules = Json.parseToJsonElement(rulesJson).jsonObject
            val metaJson = g.string(KEY_META)
            val t = g.tensors[TENSOR]
            if (metaJson == null || t?.h == null) {
                return CharGuard(rules, emptyList(), DoubleArray(0), 1.0, 1.0, 1, emptyList(), null)
            }
            val meta = Json.parseToJsonElement(metaJson).jsonObject
            val labels = meta["labels"]!!.jsonArray.map { it.jsonPrimitive.content }
            val th = meta["thresholds"]!!.jsonObject
            return CharGuard(
                rules = rules,
                labels = labels,
                bias = meta["b"]!!.jsonArray.map { it.jsonPrimitive.double }.toDoubleArray(),
                thrOod = th["ood"]!!.jsonPrimitive.double,
                thrSelf = th["self_harm"]!!.jsonPrimitive.double,
                hashSize = meta["H"]!!.jsonPrimitive.int,
                ns = meta["ns"]!!.jsonArray.map { (it as JsonPrimitive).int },
                w = t.h,
            )
        }

        private val DIAC = Regex("[ً-ْٰـ]")
        private val FOLD = listOf(
            "أ" to "ا", "إ" to "ا", "آ" to "ا", "ٱ" to "ا",
            "ى" to "ي", "ة" to "ه", "ؤ" to "و", "ئ" to "ي",
        )

        fun norm(text: String): String {
            var t = DIAC.replace(text, "")
            for ((a, b) in FOLD) t = t.replace(a, b)
            return t.lowercase()
        }

        fun crc32(s: String): Long = CRC32().apply { update(s.toByteArray(Charsets.UTF_8)) }.value

        // Python's \b, \d and \s are Unicode-aware; java.util.regex's are ASCII-only on the JVM
        // (Android's ICU differs again), so translate them explicitly for identical behaviour.
        private const val W = "[\\p{L}\\p{N}_\\p{M}]"
        private const val WB = "(?:(?<=$W)(?!$W)|(?<!$W)(?=$W))"
        private const val SPACE = "[\\t\\n\\x0B\\f\\r\\x1C-\\x20\\x{85}\\x{A0}\\x{1680}\\x{2000}-\\x{200A}" +
            "\\x{2028}\\x{2029}\\x{202F}\\x{205F}\\x{3000}]"

        /** Translates the three escapes outside char classes (verified: none occur inside one). */
        fun pyRe(p: String): Pattern {
            val sb = StringBuilder()
            var i = 0
            while (i < p.length) {
                val c = p[i]
                if (c == '\\' && i + 1 < p.length) {
                    when (p[i + 1]) {
                        'b' -> sb.append(WB)
                        'd' -> sb.append("\\p{Nd}")
                        's' -> sb.append(SPACE)
                        else -> sb.append(c).append(p[i + 1])
                    }
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
            return Pattern.compile(sb.toString())
        }
    }
}
