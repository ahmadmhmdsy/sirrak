package app.sirrak.engine.ocr.nano

import java.text.Normalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The Arabic line vocabulary the Nano recogniser emits, loaded from the model package's
 * `vocab.json`.
 *
 * The recogniser has one CTC token per Arabic letter + diacritic cluster, plus digits,
 * punctuation and Latin letters. It reads the line on a horizontally flipped image, so its
 * tokens are in scan order; [decode] turns a collapsed token sequence back into logical
 * order using the reference charset's bidi rules (see [NanoBidi]).
 *
 * The vocabulary is data, not code: the same class reads the founder's 642-token vocabulary
 * and any retrained one, so a new checkpoint does not need a code change.
 */
class NanoVocab private constructor(private val tokens: List<NanoUnit?>) {

    /** Number of CTC classes, blank included; the recogniser's output width. */
    val size: Int get() = tokens.size

    /**
     * Turns collapsed CTC tokens (no blanks, no repeats, scan order) into display text.
     *
     * Out-of-range ids are dropped rather than crashing a page over one frame: a model that
     * emits a class the vocabulary does not name is a version mismatch the caller reports by
     * [size], not a reason to lose the whole extraction.
     */
    fun decode(tokenIds: IntArray): String {
        val units = ArrayList<NanoUnit>(tokenIds.size)
        for (id in tokenIds) {
            if (id <= 0 || id >= tokens.size) continue
            tokens[id]?.let { units.add(it) }
        }
        return unitsToText(NanoBidi.fromScanOrder(units))
    }

    /** Appends each unit's base and diacritic marks and NFC-normalises the line. */
    fun unitsToText(units: List<NanoUnit>): String {
        val text = StringBuilder()
        for (unit in units) {
            text.append(unit.base)
            val mark = unit.mark
            if (mark != null && mark in 1 until MARKS.size) text.append(MARKS[mark])
        }
        return Normalizer.normalize(text.toString(), Normalizer.Form.NFC)
    }

    companion object {

        /** The 15 diacritic classes, index 0 = bare; the rest mirror tashkeel_labels.py. */
        private val MARKS: Array<String> = arrayOf(
            "",
            "َ", // fatha
            "ُ", // damma
            "ِ", // kasra
            "ْ", // sukun
            "ً", // fathatan
            "ٌ", // dammatan
            "ٍ", // kasratan
            "ّ", // shadda
            nfc("َّ"),
            nfc("ُّ"),
            nfc("ِّ"),
            nfc("ًّ"),
            nfc("ٌّ"),
            nfc("ٍّ"),
        )

        private fun nfc(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

        /**
         * Reads the model package's vocab.json: {"blank":0,"tokens":["<blank>",["ا",0],...]}.
         *
         * Throws IllegalArgumentException on a malformed file so the installer can tell the
         * user the package is not the one this engine expects, instead of failing on the
         * first page.
         */
        fun parse(jsonText: String): NanoVocab {
            val root: JsonObject = Json.parseToJsonElement(jsonText).jsonObject
            val array: JsonArray = root["tokens"]?.jsonArray
                ?: throw IllegalArgumentException("vocab.json has no tokens array")
            val tokens = ArrayList<NanoUnit?>(array.size)
            for (element in array) {
                val primitive = element as? JsonPrimitive
                if (primitive != null && primitive.isString && primitive.content == BLANK) {
                    tokens.add(null)
                    continue
                }
                val pair = element.jsonArray
                require(pair.size == 2) { "vocab token is neither \"<blank>\" nor [base, mark]" }
                val base = pair[0].jsonPrimitive.content
                val mark = pair[1].jsonPrimitive.intOrNull()
                require(base.isNotEmpty()) { "vocab token has an empty base" }
                tokens.add(NanoUnit(base, mark))
            }
            require(tokens.size > 1 && tokens[0] == null) { "vocab.json must start with the CTC blank" }
            return NanoVocab(tokens)
        }

        private const val BLANK = "<blank>"

        private fun JsonPrimitive.intOrNull(): Int? {
            val raw = content
            return raw.toIntOrNull()
        }
    }
}
