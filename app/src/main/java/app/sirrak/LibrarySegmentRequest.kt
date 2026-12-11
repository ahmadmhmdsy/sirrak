package app.sirrak

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * One-shot host request to open the Library on a named segment: 0 models, 1 downloads, 2 media.
 *
 * The Library is a bottom destination with three internal segments, not a page, so a surface that
 * must send the reader to the download desk (the Hugging Face repo page after a queued download)
 * records the segment here and selects the destination. The Library consumes the request when it
 * composes, so a later plain tab switch never re-opens a stale segment.
 */
class LibrarySegmentRequest {
    var requested by mutableStateOf<Int?>(null)
        private set

    fun open(segment: Int) {
        require(segment in SEGMENTS) { "unknown Library segment: $segment" }
        requested = segment
    }

    /** Returns the pending segment once, then clears it. */
    fun take(): Int? {
        val value = requested
        requested = null
        return value
    }

    companion object {
        const val MODELS = 0
        const val DOWNLOADS = 1
        const val MEDIA = 2
        private val SEGMENTS = MODELS..MEDIA
    }
}
