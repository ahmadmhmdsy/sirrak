package app.sirrak.core.lab

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 2.2.5 (J-P0-2): one Lab job's durable record. A job used to live only in the page that started it —
 * leaving the page cancelled the run and process death erased both the result and the edited text.
 * The record keeps the kind, the source the run started from, its status and the editable text, so the
 * Lab list can show the job after the page is gone and after the process is gone.
 */
@Serializable
data class LabDraft(
    val id: String,
    val kind: LabDraftKind,
    val status: LabDraftStatus,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long = createdAtEpochMs,
    /**
     * The source the run started from: an audio URI, or the input text of a 2.5.0 text task. Null for
     * an image, which is never kept.
     */
    val source: String? = null,
    /** The editable result; empty while [LabDraftStatus.RUNNING] and for a failure. */
    val text: String = "",
    /** Stable [LabOcrFailure]/[LabAudioFailure] id when [status] is FAILED; never shown raw. */
    val failureId: String? = null,
)

@Serializable
enum class LabDraftKind { OCR, AUDIO, TASHKEEL, TRANSLATION }

@Serializable
enum class LabDraftStatus {
    /** A run is in this process now; a record found in this state after a restart is INTERRUPTED. */
    RUNNING,
    DONE,
    FAILED,

    /** The process died (or the run could not finish); the source and any text are kept for a retry. */
    INTERRUPTED,

    /** The reader cancelled the run; the source is kept so a retry starts from the same file. */
    CANCELLED,
}

@Serializable
private data class LabDraftFile(
    val schemaVersion: Int = LabDraftRules.SCHEMA_VERSION,
    val drafts: List<LabDraft> = emptyList(),
)

/** The one owner of the draft file's shape and its limits. */
object LabDraftRules {
    const val SCHEMA_VERSION: Int = 1

    /**
     * Newest first; history past this is dropped so the file the Lab list reads stays small.
     * UI-9: a RUNNING draft is the live job, not history, so [cap] never drops it.
     */
    const val MAX_DRAFTS: Int = 20

    /** A run found RUNNING in a freshly loaded file cannot still be alive: the old process is gone. */
    fun interruptStale(drafts: List<LabDraft>, nowEpochMs: Long): List<LabDraft> =
        drafts.map { draft ->
            if (draft.status == LabDraftStatus.RUNNING) {
                draft.copy(status = LabDraftStatus.INTERRUPTED, updatedAtEpochMs = nowEpochMs)
            } else {
                draft
            }
        }

    /**
     * Replaces [draft] by id, newest first, capped. The oldest finished record goes when the list is
     * full; a RUNNING draft is never removed (UI-9). Only if more than [MAX_DRAFTS] records were all
     * RUNNING — a state a single-process Lab cannot reach — does the list exceed the cap, because
     * losing the live job would be worse than a long file.
     */
    fun upsert(drafts: List<LabDraft>, draft: LabDraft): List<LabDraft> =
        cap(listOf(draft) + drafts.filterNot { it.id == draft.id })

    /**
     * Newest first, at most [MAX_DRAFTS], keeping every RUNNING draft and evicting the oldest
     * non-running records first. This is the one cap used by upsert, the file codec and startup trim.
     */
    fun cap(drafts: List<LabDraft>): List<LabDraft> {
        val sorted = drafts.sortedByDescending { it.createdAtEpochMs }
        if (sorted.size <= MAX_DRAFTS) return sorted
        val running = sorted.filter { it.status == LabDraftStatus.RUNNING }.mapTo(HashSet()) { it.id }
        val keep = HashSet<String>(running)
        for (draft in sorted) {
            if (keep.size >= MAX_DRAFTS) break
            keep.add(draft.id)
        }
        return sorted.filter { it.id in keep }
    }

    /**
     * UI-9: the list states its limit once it holds [MAX_DRAFTS] records, so the reader knows the
     * next start removes the oldest finished one before it happens.
     */
    fun showsLimitNotice(drafts: List<LabDraft>): Boolean = drafts.size >= MAX_DRAFTS

    fun remove(drafts: List<LabDraft>, id: String): List<LabDraft> = drafts.filterNot { it.id == id }
}

/**
 * The draft file codec. Decoding is deliberately tolerant: a missing, foreign, older or corrupted file
 * yields an empty list instead of failing the Lab, and one unreadable entry is dropped instead of
 * discarding the other nineteen.
 */
object LabDraftCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(drafts: List<LabDraft>): String = json.encodeToString(
        LabDraftFile(drafts = LabDraftRules.cap(drafts)),
    )

    fun decode(raw: String?): List<LabDraft> {
        if (raw.isNullOrBlank()) return emptyList()
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
            ?: return emptyList()
        val version = root["schemaVersion"]?.jsonPrimitive?.intOrNull
        if (version != LabDraftRules.SCHEMA_VERSION) return emptyList()
        val entries = root["drafts"] as? JsonArray ?: return emptyList()
        val seen = HashSet<String>()
        return entries.asSequence()
            .mapNotNull { element ->
                runCatching { json.decodeFromJsonElement(LabDraft.serializer(), element) }.getOrNull()
            }
            .filter { it.id.isNotBlank() && seen.add(it.id) }
            .toList()
            .let(LabDraftRules::cap)
    }
}

/**
 * The durable side of the Lab: the host binds a file, a test binds a map. Both calls are small and
 * synchronous because the file holds at most twenty short records.
 */
interface LabDraftStore {
    fun load(): List<LabDraft>
    fun save(drafts: List<LabDraft>)
}

/** What the Lab list and both task pages observe for a job that no longer belongs to a page. */
interface LabRunService {
    /** Newest first; a run started from a page keeps updating after the page is gone. */
    val drafts: StateFlow<List<LabDraft>>

    /** Starts an OCR job in the app scope and returns its draft id; the page may leave immediately. */
    fun startOcr(image: LabImage): String

    /** Starts an audio job in the app scope and returns its draft id; the source URI is kept. */
    fun startAudio(uri: String): String

    /** 2.5.0: starts an Arabic tashkeel job; the input text is kept as the draft's source. */
    fun startTashkeel(text: String): String

    /** 2.5.0: starts an English-to-Arabic translation job; the input text is kept as the source. */
    fun startTranslation(text: String): String

    /** Cancels a running job and records the cancellation; ignored for a job that is not running. */
    fun cancel(id: String)

    /** Persists an edited result under [id]; ignored for a job that is not [LabDraftStatus.DONE]. */
    fun updateText(id: String, text: String)

    fun discard(id: String)
}
