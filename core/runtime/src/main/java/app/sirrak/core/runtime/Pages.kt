package app.sirrak.core.runtime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * A page pushed on top of a bottom destination. Pages are identified by a stable, never-localised id
 * declared in [PageIds]; [argument] carries the one detail a page needs (e.g. a model file name).
 * The content for an id is contributed by a plugin through [PageRegistry], so the shell renders pages
 * without naming them and features never import each other.
 */
data class PageRoute(
    val id: String,
    val argument: String? = null,
) {
    init {
        require(id.isNotBlank()) { "page id must not be blank" }
    }
}

/** Stable page ids shared by the host and the feature that owns the page. */
object PageIds {
    // The Library is a bottom destination with segments, not a page: its three shelves have no page
    // ids, so a surface that wants the download desk selects the destination (2.2.1, defects F-01/F-05).
    const val MODEL_DETAIL = "library.model-detail"
    const val HF_SEARCH = "library.hf-search"
    const val HF_REPO = "library.hf-repo"
    const val SETTINGS_APPEARANCE = "settings.appearance"
    // V-11: the language door pushes this page instead of unfolding inside the doors card.
    const val SETTINGS_LANGUAGE = "settings.language"
    const val SETTINGS_PRIVACY = "settings.privacy"
    const val SETTINGS_VOICE = "settings.voice"
    const val SETTINGS_TOOLS = "settings.tools"
    const val SETTINGS_ADVANCED = "settings.advanced"
    const val SETTINGS_UPDATES = "settings.updates"
    const val SETTINGS_ABOUT = "settings.about"
    const val SETTINGS_DIAGNOSTICS = "settings.diagnostics"
    const val SETTINGS_BACKUP = "settings.backup"
    const val LAB_OCR = "lab.ocr"
    const val LAB_AUDIO = "lab.audio"
    const val LAB_TASHKEEL = "lab.tashkeel"
    const val LAB_TRANSLATION = "lab.translation"
}

/** A full-screen page (with a back affordance) contributed by a plugin. */
data class PageContribution(
    val id: String,
    val labelRes: Int,
    val content: @Composable (argument: String?) -> Unit,
) {
    init {
        require(id.isNotBlank()) { "page id must not be blank" }
    }
}

/** Pages by id; the host composes the first page its navigator points at. */
class PageRegistry {
    private val pages = LinkedHashMap<String, PageContribution>()
    private val owners = HashMap<String, String>()

    fun add(pluginId: String, page: PageContribution) {
        check(!pages.containsKey(page.id)) {
            "Page '${page.id}' already contributed by ${owners[page.id]}"
        }
        pages[page.id] = page
        owners[page.id] = pluginId
    }

    fun find(id: String): PageContribution? = pages[id]

    fun all(): List<PageContribution> = pages.values.toList()

    fun clear() {
        pages.clear()
        owners.clear()
    }
}
