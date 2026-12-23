package app.sirrak.core.runtime

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * One saved chat: a stable id, an optional explicit title, timestamps, the transcript and the
 * optional per-conversation system prompt (M6, CHT-12). A null title means "derive it from the first
 * question"; the stored data never hardcodes a human-readable fallback (the UI supplies that).
 */
data class Conversation(
    val id: String,
    /** Explicit user title; null/blank means the first question is the display title. */
    val title: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val turns: List<ChatTurn> = emptyList(),
    /** Per-conversation prompt override; null/blank inherits the model/global layers. */
    val systemPrompt: String? = null,
    /**
     * Per-conversation generation override (M6): only the fields set here win over the model/global
     * layers. Stop sequences are the common case, but the whole sparse layer is persisted so a
     * future conversation-settings surface only has to edit data it already has.
     */
    val overrides: GenerationOverrides? = null,
    /**
     * Documents that ground this conversation (M8). Ids only: the library owns text, chunks and
     * vectors, so a deleted document simply drops out of scope. Empty means "the whole library" for
     * explicit asks; the composer also offers a one-tap library-wide scope.
     */
    val documentIds: List<String> = emptyList(),
    /**
     * The curated persona this chat was started with (1.8): an id into the shipped persona records.
     * The persona's prompt lives in [systemPrompt], so the transcript stays self-contained and a
     * later preset edit cannot rewrite what this chat was told. Null means no persona seat.
     */
    val personaId: String? = null,
)

/** What the history list needs without loading a whole transcript. */
data class ConversationSummary(
    val id: String,
    val title: String?,
    /** First line of the last non-blank turn, single-line and bounded. */
    val preview: String,
    val messageCount: Int,
    val updatedAt: Long,
    /** Live title fallback derived from the first question; null until the user asks something. */
    val derivedTitle: String? = null,
    /**
     * A-3: the excerpt around the matched text when this summary came from a search, so the row can
     * show where the hit is; null for a plain list or a blank query.
     */
    val matchSnippet: String? = null,
)

/**
 * Durable, searchable history: a list of conversations instead of the M3 single transcript. The chat
 * feature depends on this seam only, so storage (a directory of JSON files today, a database later)
 * can change without touching conversation logic. The M3 ConversationStore seam stays for previews
 * and tests, but the app composes this library.
 *
 * A write has three outcomes and they must stay apart: true is on disk, false means the id is unknown
 * (nothing was lost), and an IOException means the content is not on disk and the list is unchanged.
 */
interface ConversationLibrary {
    /** Newest first. */
    fun list(): List<ConversationSummary>

    fun find(id: String): Conversation?

    /** Creates an empty conversation with a fresh stable id; never fails, since it holds nothing yet. */
    fun create(title: String? = null): Conversation

    /** Replaces the stored transcript; false when the id is unknown, IOException when it failed. */
    fun save(conversation: Conversation): Boolean

    /** Sets or clears the explicit title; false when the id is unknown, IOException when it failed. */
    fun rename(id: String, title: String?): Boolean

    /** Removes the conversation and falls back to the newest remaining active id. */
    fun delete(id: String): Boolean

    /** The last opened conversation, restored on launch; null when none was opened yet. */
    fun activeId(): String?

    /** Persists the last opened conversation; false for an unknown non-null id. */
    fun setActiveId(id: String?): Boolean

    /**
     * Searches titles and previews. Implementations that can read whole transcripts (the file
     * library does) override this to search every turn; the default keeps in-memory fakes honest
     * without forcing them to load conversations.
     */
    fun search(query: String): List<ConversationSummary> {
        val needle = query.trim()
        if (needle.isEmpty()) return list()
        return list().filter { summary ->
            summary.title?.contains(needle, ignoreCase = true) == true ||
                summary.derivedTitle?.contains(needle, ignoreCase = true) == true ||
                summary.preview.contains(needle, ignoreCase = true)
        }
    }
}

/** Chats an earlier process was still writing when it stopped, as counts for the history notice. */
data class UnfinishedChats(val recoverable: Int = 0, val unreadable: Int = 0) {
    val isEmpty: Boolean get() = recoverable == 0 && unreadable == 0
}

/**
 * Finds what a stopped process left half saved. A leftover may belong to a chat the user deleted, so
 * nothing is brought back without asking. Every call reads files: keep it off the main thread.
 */
interface ConversationRecovery {
    fun unfinished(): UnfinishedChats

    /**
     * Brings the readable leftovers back and returns what is still left (a full disk can keep some).
     * Where a chat has two different versions the newer keeps its place and the older becomes a copy
     * named by [copyTitle]; the chat [openId] is on screen, so there the leftover becomes the copy.
     */
    fun restoreUnfinished(openId: String?, copyTitle: (String) -> String): UnfinishedChats

    /** Deletes the readable leftovers for good. */
    fun discardUnfinished()

    /** Keeps the unreadable files but stops reporting them. */
    fun keepUnreadable()
}

/**
 * Title rules shared by the list and the chat header. The derived title is stored nowhere, so a
 * rename to blank returns to the live first question instead of a frozen copy. Whitespace is
 * collapsed so a multi-line question cannot break a one-line list row.
 */
object ConversationTitles {
    /** Longest derived title; the list and header ellipsise beyond it anyway. */
    const val MAX_LENGTH = 48

    private val WHITESPACE = Regex("\\s+")

    /** First non-blank user question, single-spaced and capped; null when the user has not asked yet. */
    fun derive(turns: List<ChatTurn>): String? {
        val first = turns.firstOrNull { it.role == Role.USER && it.text.isNotBlank() } ?: return null
        return first.text.trim().replace(WHITESPACE, " ").take(MAX_LENGTH).trimEnd()
    }

    /** Explicit title, else the derived one, else the caller's localised fallback. */
    fun display(title: String?, turns: List<ChatTurn>, fallback: String): String =
        title?.trim()?.takeIf { it.isNotEmpty() } ?: derive(turns) ?: fallback
}

/** Local search over saved conversations: title and every turn, case-insensitive. */
object ConversationSearch {
    /** Longest excerpt a row shows around a hit; two lines at the default text size. */
    const val SNIPPET_MAX_LENGTH = 120

    /** How much text before the hit the excerpt keeps, so the match is not at the very edge. */
    private const val SNIPPET_LEAD = 32

    private val WHITESPACE = Regex("\\s+")

    fun matches(conversation: Conversation, query: String): Boolean =
        matches(conversation.title, conversation.turns.map { it.text }, query)

    /**
     * A-3: the case-insensitive test over the fields the library caches (title and turn texts), so a
     * search over a cached corpus answers the same question as a search over a decoded conversation.
     */
    fun matches(title: String?, turns: List<String>, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        if (title?.contains(needle, ignoreCase = true) == true) return true
        return turns.any { it.contains(needle, ignoreCase = true) }
    }

    /** The excerpt around the first hit (title first, then turns in order); null when there is none. */
    fun snippet(title: String?, turns: List<String>, query: String): String? {
        val needle = query.trim()
        if (needle.isEmpty()) return null
        title?.let { field -> return excerpt(field, field.indexOf(needle, ignoreCase = true), needle.length) ?: return@let }
        for (turn in turns) {
            val excerpt = excerpt(turn, turn.indexOf(needle, ignoreCase = true), needle.length)
            if (excerpt != null) return excerpt
        }
        return null
    }

    fun filter(conversations: List<Conversation>, query: String): List<Conversation> =
        conversations.filter { matches(it, query) }

    private fun excerpt(text: String, at: Int, length: Int): String? {
        if (at < 0 || length <= 0) return null
        val start = (at - SNIPPET_LEAD).coerceAtLeast(0)
        val end = (at + length + SNIPPET_MAX_LENGTH - SNIPPET_LEAD).coerceAtMost(text.length)
        val body = text.substring(start, end).replace(WHITESPACE, " ").trim()
        if (body.isEmpty()) return null
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < text.length) "…" else ""
        return prefix + body + suffix
    }
}

/**
 * Plain-text exit door for a conversation: GitHub-flavoured Markdown for sharing/reading and a
 * stable JSON document for backup. Labels are parameters, never literals: the feature owns the
 * localised role names.
 */
object ConversationExport {
    const val SCHEMA_VERSION = 1

    fun markdown(
        conversation: Conversation,
        title: String,
        userLabel: String,
        assistantLabel: String,
        /**
         * Localised marker rendered under a [ChatTurn.stopped] partial, so a reader can tell an
         * interrupted answer from a finished one. Null keeps the old label-only transcript for
         * callers that have no localised copy yet.
         */
        stoppedLabel: String? = null,
        /** docs/58 W3: localised label above a previous attempt; null keeps older callers' text. */
        previousAttemptLabel: String? = null,
    ): String {
        val blocks = mutableListOf("# " + title.trim())
        conversation.turns.filter { it.text.isNotBlank() }.forEach { turn ->
            val label = if (turn.role == Role.USER) userLabel else assistantLabel
            blocks += "**" + label + "**"
            blocks += turn.text.trim()
            if (turn.stopped && !stoppedLabel.isNullOrBlank()) {
                blocks += "*" + stoppedLabel.trim() + "*"
            }
            turn.previousAttempt?.let { attempt ->
                if (!previousAttemptLabel.isNullOrBlank()) {
                    val model = attempt.modelName.takeIf { it.isNotBlank() }
                    blocks += "*" + previousAttemptLabel.trim() +
                        (model?.let { " (" + it + ")" } ?: "") + "*"
                }
                blocks += attempt.text.trim()
            }
        }
        return blocks.joinToString("\n\n") + "\n"
    }

    /** Compact, versioned backup document; timestamps stay machine-readable. */
    fun json(conversation: Conversation): String {
        val root: JsonObject = buildJsonObject {
            put("schemaVersion", SCHEMA_VERSION)
            put("id", conversation.id)
            put("title", conversation.title)
            put("createdAt", conversation.createdAt)
            put("updatedAt", conversation.updatedAt)
            put("systemPrompt", conversation.systemPrompt)
            put("personaId", conversation.personaId)
            conversation.overrides?.let { overrides ->
                put("overrides", Json.encodeToJsonElement(GenerationOverrides.serializer(), overrides))
            }
            if (conversation.documentIds.isNotEmpty()) {
                putJsonArray("documentIds") {
                    conversation.documentIds.forEach { add(it) }
                }
            }
            putJsonArray("turns") {
                conversation.turns.forEach { turn ->
                    addJsonObject {
                        put("role", turn.role.name)
                        put("text", turn.text)
                        if (turn.citations.isNotEmpty()) {
                            putJsonArray("citations") {
                                turn.citations.forEach { citation ->
                                    addJsonObject {
                                        put("documentId", citation.documentId)
                                        put("chunkId", citation.chunkId)
                                        put("documentName", citation.documentName)
                                        put("page", citation.page)
                                        put("snippet", citation.snippet)
                                    }
                                }
                            }
                        }
                        if (turn.attachments.isNotEmpty()) {
                            putJsonArray("attachments") {
                                turn.attachments.forEach { attachment ->
                                    addJsonObject {
                                        put("id", attachment.id)
                                        put("kind", attachment.kind.name)
                                        put("displayName", attachment.displayName)
                                        put("mimeType", attachment.mimeType)
                                        put("sizeBytes", attachment.sizeBytes)
                                        attachment.localPath?.let { put("localPath", it) }
                                        attachment.extractedText?.let { put("extractedText", it) }
                                        if (attachment.meta.isNotEmpty()) {
                                            val meta = buildJsonObject {
                                                attachment.meta.forEach { (key, value) -> put(key, value) }
                                            }
                                            put("meta", meta)
                                        }
                                    }
                                }
                            }
                        }
                        // P1-09/P1-11/P1-10: the answer's own state rides in the backup, so a
                        // restored transcript shows the same partial/truncated/cited answer it
                        // showed before export instead of silently claiming a clean finish.
                        if (turn.stopped) put("stopped", true)
                        if (turn.truncated) put("truncated", true)
                        if (turn.citationsRetrieved) put("citationsRetrieved", true)
                        if (turn.citationNumbers.isNotEmpty()) {
                            putJsonArray("citationNumbers") {
                                turn.citationNumbers.forEach { add(it) }
                            }
                        }
                        // docs/58 W3: both attempts survive a backup. Older readers ignore these
                        // keys; an older backup simply has neither, so the format stays additive.
                        turn.modelName?.takeIf { it.isNotBlank() }?.let { put("model", it) }
                        // docs/59 A-2: the measured stats of each attempt ride along, so a backup
                        // reopens with both sides of a comparison intact.
                        turn.stats?.let { putStats("stats", it) }
                        turn.previousAttempt?.let { attempt ->
                            putJsonObject("previousAttempt") {
                                put("text", attempt.text)
                                put("model", attempt.modelName)
                                if (attempt.stopped) put("stopped", true)
                                if (attempt.truncated) put("truncated", true)
                                attempt.stats?.let { putStats("stats", it) }
                            }
                        }
                    }
                }
            }
        }
        return Json.encodeToString(JsonObject.serializer(), root)
    }

    /**
     * docs/59 A-2: one measured attempt. Only the fields the engine measured are written; a null
     * [AttemptStats] stays absent so a pre-1.9 reader and an unmeasured attempt look the same.
     */
    private fun JsonObjectBuilder.putStats(key: String, stats: AttemptStats) {
        putJsonObject(key) {
            put("promptTokens", stats.promptTokens)
            put("generatedTokens", stats.generatedTokens)
            put("prefillMs", stats.prefillMs)
            put("ttftMs", stats.ttftMs)
            put("generationMs", stats.generationMs)
            put("tokensPerSecond", stats.tokensPerSecond)
        }
    }

    /** A stored stats block, or null when it is absent, partial or not a measurement. */
    private fun readStats(element: JsonElement?): AttemptStats? {
        val stored = runCatching { element?.jsonObject }.getOrNull() ?: return null
        val stats = AttemptStats(
            promptTokens = stored["promptTokens"]?.jsonPrimitive?.intOrNull ?: 0,
            generatedTokens = stored["generatedTokens"]?.jsonPrimitive?.intOrNull ?: 0,
            prefillMs = stored["prefillMs"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            ttftMs = stored["ttftMs"]?.jsonPrimitive?.doubleOrNull ?: -1.0,
            generationMs = stored["generationMs"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            tokensPerSecond = stored["tokensPerSecond"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        )
        return stats.takeIf { it.measured }
    }

    /**
     * Reads a backup document written by [json] (or the M3-era transcript shape, which shares the
     * turn format). Unreadable input returns null instead of throwing: import is a user action on
     * arbitrary files. Unknown roles are dropped; timestamps default to 0 when absent.
     */
    fun fromJson(raw: String): Conversation? {
        val root = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val id = root["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val turnsElement = root["turns"] ?: return null
        val turnsArray = runCatching { turnsElement.jsonArray }.getOrNull() ?: return null
        val turns = turnsArray.mapNotNull { element ->
            val turn = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val role = turn["role"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val text = turn["text"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val attachments = turn["attachments"]?.let { element ->
                runCatching { element.jsonArray }.getOrNull()?.mapNotNull { item ->
                    val stored = runCatching { item.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val kindName = stored["kind"]?.jsonPrimitive?.contentOrNull
                        ?: return@mapNotNull null
                    val kind = AttachmentKind.entries.firstOrNull { it.name == kindName }
                        ?: return@mapNotNull null
                    Attachment(
                        id = stored["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        kind = kind,
                        displayName = stored["displayName"]?.jsonPrimitive?.contentOrNull
                            ?: kind.name.lowercase(),
                        mimeType = stored["mimeType"]?.jsonPrimitive?.contentOrNull
                            ?: "application/octet-stream",
                        sizeBytes = stored["sizeBytes"]?.jsonPrimitive?.contentOrNull
                            ?.toLongOrNull() ?: 0L,
                        localPath = stored["localPath"]?.jsonPrimitive?.contentOrNull,
                        extractedText = stored["extractedText"]?.jsonPrimitive?.contentOrNull,
                        meta = runCatching {
                            stored["meta"]?.jsonObject?.mapValues { (_, value) ->
                                value.jsonPrimitive.content
                            }
                        }.getOrNull() ?: emptyMap(),
                    )
                } ?: emptyList()
            } ?: emptyList()
            val citations = turn["citations"]?.let { element ->
                runCatching { element.jsonArray }.getOrNull()?.mapNotNull { item ->
                    val stored = runCatching { item.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val documentId = stored["documentId"]?.jsonPrimitive?.contentOrNull
                        ?: return@mapNotNull null
                    val chunkId = stored["chunkId"]?.jsonPrimitive?.contentOrNull
                        ?: return@mapNotNull null
                    Citation(
                        documentId = documentId,
                        chunkId = chunkId,
                        documentName = stored["documentName"]?.jsonPrimitive?.contentOrNull
                            ?: documentId,
                        page = stored["page"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                        snippet = stored["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                } ?: emptyList()
            } ?: emptyList()
            // Absent flags mean false: a backup written before the flags were exported is a
            // clean transcript, and the defaults keep the old files readable.
            val stopped = turn["stopped"]?.jsonPrimitive?.booleanOrNull == true
            val truncated = turn["truncated"]?.jsonPrimitive?.booleanOrNull == true
            val citationsRetrieved = turn["citationsRetrieved"]?.jsonPrimitive?.booleanOrNull == true
            val citationNumbers = turn["citationNumbers"]?.let { element ->
                runCatching { element.jsonArray }.getOrNull()?.mapNotNull { number ->
                    number.jsonPrimitive.contentOrNull?.toIntOrNull()
                }
            } ?: emptyList()
            val modelName = turn["model"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
            // docs/58 W3: a missing block is a 1.5.0/1.6 backup, not a corrupt one; a block without
            // text is ignored rather than shown as an empty previous attempt.
            val previousAttempt = turn["previousAttempt"]?.let { element ->
                runCatching { element.jsonObject }.getOrNull()?.let { stored ->
                    val attemptText = stored["text"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() } ?: return@let null
                    PreviousAttempt(
                        text = attemptText,
                        modelName = stored["model"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        stopped = stored["stopped"]?.jsonPrimitive?.booleanOrNull == true,
                        truncated = stored["truncated"]?.jsonPrimitive?.booleanOrNull == true,
                        // docs/59 A-2: absent for every pre-1.9 backup, which stays valid.
                        stats = readStats(stored["stats"]),
                    )
                }
            }
            when (role) {
                Role.USER.name -> ChatTurn(
                    role = Role.USER,
                    text = text,
                    attachments = attachments,
                    citations = citations,
                    stopped = stopped,
                    truncated = truncated,
                    citationsRetrieved = citationsRetrieved,
                    citationNumbers = citationNumbers,
                )
                Role.ASSISTANT.name -> ChatTurn(
                    role = Role.ASSISTANT,
                    text = text,
                    attachments = attachments,
                    citations = citations,
                    stopped = stopped,
                    truncated = truncated,
                    citationsRetrieved = citationsRetrieved,
                    citationNumbers = citationNumbers,
                    modelName = modelName,
                    previousAttempt = previousAttempt,
                    stats = readStats(turn["stats"]),
                )
                else -> null
            }
        }
        return Conversation(
            id = id,
            title = root["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = root["createdAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
            updatedAt = root["updatedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
            turns = turns,
            systemPrompt = root["systemPrompt"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
            overrides = root["overrides"]?.let { element ->
                runCatching { Json.decodeFromJsonElement(GenerationOverrides.serializer(), element) }
                    .getOrNull()
                    ?.takeIf { !it.isEmpty() }
            },
            personaId = root["personaId"]?.jsonPrimitive?.contentOrNull
                ?.trim()?.takeIf { it.isNotEmpty() },
            documentIds = root["documentIds"]?.let { element ->
                runCatching { element.jsonArray }.getOrNull()?.mapNotNull { item ->
                    item.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }
                } ?: emptyList()
            } ?: emptyList(),
        )
    }
}

/**
 * Honest, tokenizer-free context meter: the engine can drop the oldest pairs silently once the
 * prompt stops fitting, so the UI must warn before that happens. The estimate is deliberately
 * conservative (characters per token) and says so in the UI; it is not presented as exact usage.
 */
object TokenEstimate {
    /** Average characters per token used by the heuristic. */
    private const val CHARS_PER_TOKEN = 4

    /** Chat-format overhead (role markers, delimiters) per message. */
    const val MESSAGE_OVERHEAD = 4

    /** Warning threshold: 85% of the context window. */
    const val NEAR_LIMIT_FRACTION = 0.85f

    fun tokens(text: String): Int {
        val length = text.trim().length
        return if (length == 0) 0 else (length + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN
    }

    fun estimate(turns: List<ChatTurn>): Int = turns.sumOf { tokens(it.text) + MESSAGE_OVERHEAD }

    /** True when the estimated prompt is close enough to [limit] that the oldest turns may drop. */
    fun nearLimit(estimated: Int, limit: Int, threshold: Float = NEAR_LIMIT_FRACTION): Boolean =
        limit > 0 && estimated.toFloat() >= limit * threshold
}
