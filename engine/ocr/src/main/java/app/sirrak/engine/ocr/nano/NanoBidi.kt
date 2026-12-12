package app.sirrak.engine.ocr.nano

/**
 * One decoded vocabulary unit: an Arabic base letter with an optional diacritic class, or a plain
 * character (digit, punctuation, Latin letter).
 *
 * Mirrors the reference charset in the founder's arabic-ocr-nano package: the line recogniser emits
 * one CTC token per letter/diacritic cluster, and the text is scanned on a horizontally flipped image,
 * so the token sequence is in scan order and must be turned back into logical order before display.
 */
data class NanoUnit(val base: String, val mark: Int?)

/**
 * Unicode bidi handling for the flipped scan order.
 *
 * The model reads the line from the flipped image, i.e. in the original image's right-to-left scan
 * order. [fromScanOrder] is the reference charset's exact inverse of [toScanOrder]: Arabic units stay
 * where they are, while every left-to-right run (digits, Latin) is reversed as a whole. The algorithm
 * is a direct port of charset.py (W2-W7, N1-N2, I2, then an ambiguity search per stretch between
 * Arabic letters), because getting this wrong reorders numbers inside an otherwise correct line.
 */
internal object NanoBidi {

    private enum class Dir { L, R, AL, EN, ES, ET, CS, AN, ON }

    private fun dirOf(ch: Char): Dir = when (Character.getDirectionality(ch)) {
        Character.DIRECTIONALITY_LEFT_TO_RIGHT -> Dir.L
        Character.DIRECTIONALITY_RIGHT_TO_LEFT -> Dir.R
        Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> Dir.AL
        Character.DIRECTIONALITY_EUROPEAN_NUMBER -> Dir.EN
        Character.DIRECTIONALITY_EUROPEAN_NUMBER_SEPARATOR -> Dir.ES
        Character.DIRECTIONALITY_EUROPEAN_NUMBER_TERMINATOR -> Dir.ET
        Character.DIRECTIONALITY_ARABIC_NUMBER -> Dir.AN
        Character.DIRECTIONALITY_COMMON_NUMBER_SEPARATOR -> Dir.CS
        else -> Dir.ON
    }

    private fun strong(dir: Dir): Dir? = when (dir) {
        Dir.L -> Dir.L
        Dir.R, Dir.EN, Dir.AN -> Dir.R
        else -> null
    }

    /** Reference _ltr_runs: level-2 (left-to-right) positions of one line in an RTL paragraph. */
    fun ltrRuns(bases: List<String>): List<Boolean> {
        val types = ArrayList<Dir>(bases.size)
        for (base in bases) {
            types.add(dirOf(base.firstOrNull() ?: ' '))
        }
        var last = Dir.R
        for (index in types.indices) {
            val current = types[index]
            if (current == Dir.L || current == Dir.R || current == Dir.AL) last = current
            if (current == Dir.EN && last == Dir.AL) types[index] = Dir.AN
            if (types[index] == Dir.AL) types[index] = Dir.R
        }
        for (index in 1 until types.size - 1) {
            val previous = types[index - 1]
            val next = types[index + 1]
            if (types[index] == Dir.ES && previous == Dir.EN && next == Dir.EN) {
                types[index] = Dir.EN
            } else if (types[index] == Dir.CS && previous == next && (previous == Dir.EN || previous == Dir.AN)) {
                types[index] = previous
            }
        }
        var index = 0
        while (index < types.size) {
            if (types[index] == Dir.ET) {
                var end = index
                while (end < types.size && types[end] == Dir.ET) end++
                if ((index > 0 && types[index - 1] == Dir.EN) || (end < types.size && types[end] == Dir.EN)) {
                    for (position in index until end) types[position] = Dir.EN
                }
                index = end
            } else {
                index++
            }
        }
        for (position in types.indices) {
            if (types[position] == Dir.ES || types[position] == Dir.ET || types[position] == Dir.CS) {
                types[position] = Dir.ON
            }
        }
        last = Dir.R
        for (position in types.indices) {
            if (types[position] == Dir.L || types[position] == Dir.R) last = types[position]
            if (types[position] == Dir.EN && last == Dir.L) types[position] = Dir.L
        }
        index = 0
        while (index < types.size) {
            if (strong(types[index]) == null) {
                var end = index
                while (end < types.size && strong(types[end]) == null) end++
                val before = if (index > 0) strong(types[index - 1]) else Dir.R
                val after = if (end < types.size) strong(types[end]) else Dir.R
                for (position in index until end) {
                    types[position] = if (before == after && before != null) before else Dir.R
                }
                index = end
            } else {
                index++
            }
        }
        return types.map { it == Dir.L || it == Dir.EN || it == Dir.AN }
    }

    fun toScanOrder(units: List<NanoUnit>): List<NanoUnit> {
        val ltr = ltrRuns(units.map { it.base })
        val out = ArrayList<NanoUnit>(units.size)
        val run = ArrayList<NanoUnit>()
        for (index in units.indices) {
            val unit = units[index]
            if (ltr[index]) {
                run.add(unit)
            } else {
                for (position in run.indices.reversed()) out.add(run[position])
                run.clear()
                out.add(unit)
            }
        }
        for (position in run.indices.reversed()) out.add(run[position])
        return out
    }

    private fun revSpans(units: List<NanoUnit>, spans: List<IntArray>): List<NanoUnit> {
        val out = units.toMutableList()
        for (span in spans) {
            var left = span[0]
            var right = span[1]
            while (left < right) {
                val swap = out[left]
                out[left] = out[right]
                out[right] = swap
                left++
                right--
            }
        }
        return out
    }

    /** Reference from_scan_order: exact inverse of [toScanOrder] up to ambiguity. */
    fun fromScanOrder(units: List<NanoUnit>): List<NanoUnit> {
        val fast = toScanOrder(units)
        if (toScanOrder(fast) == units) return fast
        val y = units
        val types = y.map { dirOf(it.base.firstOrNull() ?: ' ') }
        val strongFlags = types.map { it == Dir.L || it == Dir.EN || it == Dir.AN }
        val atoms = ArrayList<IntArray>()
        var index = 0
        while (index < y.size) {
            if (strongFlags[index]) {
                var end = index
                while (end + 1 < y.size && strongFlags[end + 1]) end++
                atoms.add(intArrayOf(index, end))
                index = end + 1
            } else {
                index++
            }
        }
        val segments = ArrayList<MutableList<IntArray>>()
        var current = ArrayList<IntArray>()
        for (atom in atoms) {
            if (current.isNotEmpty()) {
                val from = current.last()[1] + 1
                val to = atom[0]
                val crossesArabic = (from until to).any { types[it] == Dir.R || types[it] == Dir.AL }
                if (crossesArabic) {
                    segments.add(current)
                    current = ArrayList()
                }
            }
            current.add(atom)
        }
        if (current.isNotEmpty()) segments.add(current)
        var x: List<NanoUnit> = y
        for (segment in segments) {
            val low = segment.first()[0]
            val high = segment.last()[1]
            val count = segment.size
            if (count > 12) continue
            val masks = ((1 shl (count - 1)) - 1)
            var mask = masks
            while (mask >= 0) {
                val spans = ArrayList<IntArray>()
                var start = 0
                for (position in 0 until count - 1) {
                    if ((mask shr position) and 1 == 1) {
                        spans.add(intArrayOf(segment[start][0], segment[position][1]))
                        start = position + 1
                    }
                }
                spans.add(intArrayOf(segment[start][0], segment[count - 1][1]))
                val reversed = revSpans(y, spans)
                val candidate = x.toMutableList()
                for (position in low..high) candidate[position] = reversed[position]
                if (toScanOrder(candidate).subList(low, high + 1) == y.subList(low, high + 1)) {
                    x = candidate
                    break
                }
                mask--
            }
        }
        return x
    }
}
