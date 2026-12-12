package app.sirrak.engine.ocr.nano

import kotlin.math.max
import kotlin.math.min

/** One text-line box in page pixels; top/bottom/left/right are exclusive on the right/bottom. */
internal data class NanoBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * Page layout rules shared by the detector and the engine: row grouping, the column-aware
 * reading order, ink trimming and the single-line strip test.
 *
 * Every function here is a direct port of lineseg.py / pipeline.py with the reference's default
 * configuration (columns=1.0, table_w=8.0, verse_w=11.0, verse_ratio=0.0, table_pair=0.7),
 * because those defaults were frozen on the founder's development and extension sets.
 */
internal object NanoLayout {

    /** Groups boxes into rows (top to bottom), each row ordered right to left. */
    fun rowsOf(boxes: List<NanoBox>): List<List<NanoBox>> {
        if (boxes.isEmpty()) return emptyList()
        val sorted = boxes.sortedBy { it.centerY }
        val thresholds = ArrayList<Float>()
        val rows = ArrayList<MutableList<NanoBox>>()
        for (box in sorted) {
            val center = box.centerY
            val last = rows.lastOrNull()
            if (last != null && center < thresholds.last()) {
                last.add(box)
                thresholds[thresholds.size - 1] = max(thresholds.last(), box.bottom - 0.3f * box.height)
            } else {
                thresholds.add(box.bottom - 0.3f * box.height)
                rows.add(mutableListOf(box))
            }
        }
        return rows.map { row -> row.sortedBy { -it.right } }
    }

    /** Widest vertical gap no box covers (inside the boxes' x extent), or null. */
    private fun gutter(boxes: List<NanoBox>, minGap: Float): Float? {
        if (boxes.isEmpty()) return null
        val sorted = boxes.sortedBy { it.left }
        var end = sorted[0].right.toFloat()
        var bestStart = 0f
        var bestEnd = 0f
        var found = false
        for (box in sorted.drop(1)) {
            val gap = box.left - end
            if (gap >= minGap && (!found || gap > bestEnd - bestStart)) {
                bestStart = end
                bestEnd = box.left.toFloat()
                found = true
            }
            end = max(end, box.right.toFloat())
        }
        return if (found) (bestStart + bestEnd) / 2f else null
    }

    /** Splits [boxes] into top-to-bottom chunks at y gaps that no box spans. */
    private fun hChunks(boxes: List<NanoBox>): List<List<NanoBox>> {
        if (boxes.isEmpty()) return emptyList()
        val sorted = boxes.sortedBy { it.top }
        val chunks = ArrayList<MutableList<NanoBox>>()
        var current = mutableListOf(sorted[0])
        var bottom = sorted[0].bottom
        for (box in sorted.drop(1)) {
            if (box.top >= bottom) {
                chunks.add(current)
                current = mutableListOf(box)
            } else {
                current.add(box)
            }
            bottom = max(bottom, box.bottom)
        }
        chunks.add(current)
        return chunks
    }

    /** Boxes of one column stretch: rows by vertical overlap, each right to left. */
    private fun leafRows(boxes: List<NanoBox>): List<List<NanoBox>> {
        val rows = ArrayList<MutableList<NanoBox>>()
        for (box in boxes.sortedBy { it.centerY }) {
            if (rows.isNotEmpty()) {
                val row = rows.last()
                var top = Int.MAX_VALUE
                var bottom = Int.MIN_VALUE
                for (item in row) {
                    top = min(top, item.top)
                    bottom = max(bottom, item.bottom)
                }
                val rowHeight = bottom - top
                val boxHeight = box.bottom - box.top
                if (min(bottom, box.bottom) - max(top, box.top) > 0.5 * min(rowHeight, boxHeight)) {
                    row.add(box)
                    continue
                }
            }
            rows.add(mutableListOf(box))
        }
        return rows.map { row -> row.sortedBy { -(it.left + it.right) } }
    }

    /**
     * A gap between two half-lines of verse, not a column gutter: both sides hold several short
     * lines of about equal width, the gap is narrow, and most lines pair up at the same height.
     */
    private fun isVerse(
        right: List<NanoBox>,
        left: List<NanoBox>,
        maxWidth: Double,
        ratio: Double,
        maxGap: Double,
        minPair: Double,
    ): Boolean {
        if (min(right.size, left.size) < 3) return false
        val all = right + left
        val heights = all.map { it.height }.sorted()
        val height = heights[heights.size / 2].toDouble()
        val rightWidth = right.map { it.width }.sorted()[right.size / 2]
        val leftWidth = left.map { it.width }.sorted()[left.size / 2]
        val gap = (right.minOf { it.left } - left.maxOf { it.right }).toDouble()
        if (max(rightWidth, leftWidth) > maxWidth * height) return false
        if (min(rightWidth, leftWidth) < ratio * max(rightWidth, leftWidth)) return false
        if (gap > maxGap * height) return false
        val (small, other) = if (right.size <= left.size) right to left else left to right
        var hits = 0
        for (box in small) {
            if (other.any { abs(it.centerY - box.centerY) < 0.25 * box.height }) hits++
        }
        return hits.toDouble() / small.size >= minPair
    }

    /** Table cells, read row by row: short lines on both sides, and most lines pair by height. */
    private fun isTable(right: List<NanoBox>, left: List<NanoBox>, maxWidth: Double, minPair: Double): Boolean {
        val all = right + left
        val heights = all.map { it.height }.sorted()
        val height = heights[heights.size / 2].toDouble()
        val rightWidth = right.map { it.width }.sorted()[right.size / 2]
        val leftWidth = left.map { it.width }.sorted()[left.size / 2]
        if (max(rightWidth, leftWidth) > maxWidth * height) return false
        val (small, other) = if (right.size <= left.size) right to left else left to right
        var hits = 0
        for (box in small) {
            if (other.any { min(it.bottom, box.bottom) - max(it.top, box.top) > 0.3 * min(it.height, box.height) }) hits++
        }
        return hits.toDouble() / small.size >= minPair
    }

    /**
     * Column-aware order (recursive XY-cut, right column first): a band is split at a column
     * gutter before it is split at line gaps, and consecutive line chunks that share a gutter
     * are kept together, so two aligned columns are not read line-interleaved.
     */
    fun readingOrder(
        rows: List<List<NanoBox>>,
        minGap: Float,
        tableWidth: Double = 8.0,
        tablePair: Double = 0.7,
        verseWidth: Double = 11.0,
        verseRatio: Double = 0.0,
        verseGap: Double = 3.5,
    ): List<List<NanoBox>> {
        val boxes = rows.flatten()
        if (boxes.isEmpty()) return emptyList()
        val positions = HashMap<NanoBox, Pair<Int, Int>>()
        rows.forEachIndexed { rowIndex, row ->
            row.forEachIndexed { columnIndex, box -> positions.putIfAbsent(box, rowIndex to columnIndex) }
        }

        fun detectorRows(input: List<NanoBox>): List<List<NanoBox>> {
            val groups = LinkedHashMap<Int, MutableList<NanoBox>>()
            val sorted = input.sortedWith(compareBy({ positions[it]?.first ?: 0 }, { positions[it]?.second ?: 0 }))
            for (box in sorted) {
                val rowIndex = positions[box]?.first ?: 0
                groups.getOrPut(rowIndex) { ArrayList() }.add(box)
            }
            return groups.keys.sorted().map { groups.getValue(it) }
        }

        fun order(input: List<NanoBox>, depth: Int): List<List<NanoBox>> {
            if (input.size <= 1 || depth > 40) return detectorRows(input)
            val split = gutter(input, minGap)
            if (split != null) {
                val right = input.filter { it.centerX >= split }
                val left = input.filter { it.centerX < split }
                if (right.isNotEmpty() && left.isNotEmpty()) {
                    val table = tableWidth > 0 && isTable(right, left, tableWidth, tablePair)
                    val verse = verseWidth > 0 && isVerse(right, left, verseWidth, verseRatio, verseGap, 0.5)
                    return if (table || verse) leafRows(input) else order(right, depth + 1) + order(left, depth + 1)
                }
            }
            val chunks = hChunks(input)
            if (chunks.size == 1) return detectorRows(input)
            val out = ArrayList<List<NanoBox>>()
            var group = ArrayList<NanoBox>()
            for (chunk in chunks) {
                val continuing = group.isNotEmpty() &&
                    gutter(group, minGap) != null &&
                    gutter(group + chunk, minGap) != null
                if (continuing) {
                    group = ArrayList(group + chunk)
                } else {
                    if (group.isNotEmpty()) {
                        out.addAll(if (gutter(group, minGap) != null) order(group, depth + 1) else detectorRows(group))
                    }
                    group = ArrayList(chunk)
                }
            }
            if (group.isNotEmpty()) {
                out.addAll(if (gutter(group, minGap) != null) order(group, depth + 1) else detectorRows(group))
            }
            return out
        }

        return order(boxes, 0)
    }

    /** Trims each box's ink-free top/bottom rows (Otsu inside the box). */
    fun tighten(page: NanoGrayPage, rows: List<List<NanoBox>>): List<List<NanoBox>> {
        val out = ArrayList<List<NanoBox>>(rows.size)
        for (row in rows) {
            val tightened = ArrayList<NanoBox>(row.size)
            for (box in row) {
                val y0 = box.top.coerceIn(0, page.height)
                val y1 = box.bottom.coerceIn(y0, page.height)
                val x0 = box.left.coerceIn(0, page.width)
                val x1 = box.right.coerceIn(x0, page.width)
                if (y1 - y0 < 6 || x1 <= x0) {
                    tightened.add(box)
                    continue
                }
                val crop = page.crop(x0, y0, x1, y1)
                val threshold = crop.otsu()
                val minimum = max(2, (0.004 * (x1 - x0)).toInt())
                var first = -1
                var last = -1
                for (y in 0 until crop.height) {
                    var ink = 0
                    for (x in 0 until crop.width) {
                        if (crop[x, y] <= threshold) ink++
                    }
                    if (ink >= minimum) {
                        if (first < 0) first = y
                        last = y
                    }
                }
                if (first < 0) {
                    tightened.add(box)
                } else {
                    tightened.add(NanoBox(box.left, y0 + first, box.right, y0 + last + 1))
                }
            }
            out.add(tightened)
        }
        return out
    }

    /**
     * Number of text lines by the horizontal ink profile: rows with ink, small gaps merged,
     * bands under 40% of the tallest dropped. The reference uses it to decide whether a wide
     * image is a single line or a page.
     */
    fun textBands(page: NanoGrayPage): Int {
        val threshold = page.otsu()
        val profile = BooleanArray(page.height)
        for (y in 0 until page.height) {
            var ink = 0
            val offset = y * page.width
            for (x in 0 until page.width) {
                if (page.pixels[offset + x] <= threshold) ink++
            }
            profile[y] = ink.toDouble() / page.width > 0.01
        }
        val bands = ArrayList<IntArray>()
        var y = 0
        while (y < profile.size) {
            if (profile[y]) {
                var end = y
                while (end < profile.size && profile[end]) end++
                bands.add(intArrayOf(y, end))
                y = end
            } else {
                y++
            }
        }
        if (bands.isEmpty()) return 0
        var tallest = bands.maxOf { it[1] - it[0] }
        val merged = ArrayList<IntArray>()
        merged.add(intArrayOf(bands[0][0], bands[0][1]))
        for (index in 1 until bands.size) {
            val band = bands[index]
            if (band[0] - merged.last()[1] < 0.25 * tallest) {
                merged.last()[1] = band[1]
            } else {
                merged.add(intArrayOf(band[0], band[1]))
            }
        }
        tallest = merged.maxOf { it[1] - it[0] }
        return merged.count { it[1] - it[0] >= 0.4 * tallest }
    }

    private fun abs(value: Float): Float = if (value < 0) -value else value
}
