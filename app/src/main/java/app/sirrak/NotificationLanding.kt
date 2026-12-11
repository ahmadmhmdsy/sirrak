package app.sirrak

/**
 * IX-F-10: a download result notification is about a row that lives in the Library's Downloads
 * segment, not about wherever the app happened to be left. Tapping "download complete" used to
 * open the app on its last destination, so the row it announced could be two taps away; the tap
 * now names its landing and [MainActivity] applies it on both a cold and a warm start.
 *
 * The table is a plain enum so the mapping is a JVM test; the notification only carries [key].
 */
internal enum class NotificationLanding(
    val key: String,
    val destination: String,
    val segment: Int?,
) {
    /** A model download result: the queue row is on Library > Downloads. */
    LIBRARY_DOWNLOADS(
        key = "library.downloads",
        destination = "library",
        segment = LibrarySegmentRequest.DOWNLOADS,
    ),
    ;

    companion object {
        /** Null for an absent or unknown key, so an old notification is an ordinary open. */
        fun fromKey(key: String?): NotificationLanding? = entries.firstOrNull { it.key == key }
    }
}
