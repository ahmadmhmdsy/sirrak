package app.sirrak

import android.util.Log
import app.sirrak.core.runtime.Attachment
import app.sirrak.core.runtime.AttachmentKind
import app.sirrak.core.runtime.AttachmentStore
import app.sirrak.core.runtime.AttemptStats
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.Citation
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationRecovery
import app.sirrak.core.runtime.ConversationSearch
import app.sirrak.core.runtime.ConversationSummary
import app.sirrak.core.runtime.ConversationTitles
import app.sirrak.core.runtime.GenerationOverrides
import app.sirrak.core.runtime.PreviousAttempt
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.UnfinishedChats
import app.sirrak.storage.AtomicFiles
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * The M6 conversation library: one directory, one JSON transcript per conversation and a small
 * index that remembers the last opened chat. Nothing here is a database yet; the point is that a
 * database can replace it without touching the chat feature.
 *
 * Durability rules:
 * - every write goes through [AtomicFiles]; whatever fails, the previous transcript is intact;
 * - a transcript that could not be written throws an IOException and changes nothing in memory, so
 *   the list never shows a state the disk does not have. The one exception is [create]: an empty
 *   chat holds nothing to lose, so it is registered anyway and its first save reports the failure;
 * - a temp file an earlier process left behind is offered to the user ([ConversationRecovery]), never
 *   dropped on the quiet, because it can be the only copy of a chat;
 * - the index is an optimisation and an active-id record, not the source of truth: on load the
 *   transcript files are scanned and the index is rebuilt from them, so a corrupt index loses no
 *   conversation;
 * - a corrupt transcript is skipped and logged, never fatal;
 * - the M3 single file "conversation.json" is imported once as the first conversation and kept as
 *   "conversation.json.migrated" so a rollback is a file rename, not a data loss.
 *
 * The constructor takes a directory (not a Context) and injectable clock/id suppliers so JVM tests
 * drive real files deterministically.
 */
class FileConversationLibrary(
    dir: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val nextId: () -> String = { "c-" + UUID.randomUUID().toString().replace("-", "").take(12) },
    /** Copies the files of a chat that recovery keeps as a second version; null copies text only. */
    private val attachments: AttachmentStore? = null,
    private val files: AtomicFiles = AtomicFiles(sweepLeftovers = false),
) : ConversationLibrary, ConversationRecovery {

    private val conversationsDir = File(dir, CONVERSATIONS_DIR)
    private val indexFile = File(conversationsDir, INDEX_FILE)
    private val legacyFile = File(dir, LEGACY_FILE)
    private val migratedFile = File(dir, MIGRATED_FILE)
    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val entries = LinkedHashMap<String, EntryDto>()
    private var active: String? = null
    private var initialized = false

    /** Temp files that were already there when this process started; a write in progress is not one. */
    private var leftovers: List<File> = emptyList()

    // A-3: search used to read and decode every transcript on every query. The corpus now caches the
    // two fields search can match (title and turn texts) per conversation, is invalidated by every
    // write that goes through this class, and is bounded so a long history cannot pin unbounded
    // memory. A miss falls back to one file read, exactly as before.
    private val searchCorpus = LinkedHashMap<String, SearchCorpus>(64, 0.75f, true)
    private var searchCorpusChars = 0L

    init {
        synchronized(lock) { ensureLoadedLocked() }
    }

    override fun list(): List<ConversationSummary> = synchronized(lock) {
        ensureLoadedLocked()
        sortedEntriesLocked().map { it.toSummary() }
    }

    override fun search(query: String): List<ConversationSummary> = synchronized(lock) {
        ensureLoadedLocked()
        val needle = query.trim()
        if (needle.isEmpty()) return@synchronized sortedEntriesLocked().map { it.toSummary() }
        sortedEntriesLocked().mapNotNull { entry ->
            val corpus = corpusLocked(entry.id) ?: return@mapNotNull null
            if (!ConversationSearch.matches(corpus.title, corpus.turns, needle)) return@mapNotNull null
            entry.toSummary().copy(matchSnippet = ConversationSearch.snippet(corpus.title, corpus.turns, needle))
        }
    }

    override fun find(id: String): Conversation? = synchronized(lock) {
        ensureLoadedLocked()
        readConversationLocked(id)
    }

    override fun create(title: String?): Conversation = synchronized(lock) {
        ensureLoadedLocked()
        val id = uniqueIdLocked()
        val now = clock()
        val conversation = Conversation(
            id = id,
            title = normaliseTitle(title),
            createdAt = now,
            updatedAt = now,
        )
        try {
            writeConversationLocked(conversation)
        } catch (error: IOException) {
            Log.w(TAG, "the empty chat " + id + " is not on disk yet", error)
        }
        entries[id] = entryOf(conversation)
        putCorpusLocked(id, SearchCorpus(conversation.title, emptyList()))
        persistIndexLocked()
        conversation
    }

    override fun save(conversation: Conversation): Boolean = synchronized(lock) {
        ensureLoadedLocked()
        if (!entries.containsKey(conversation.id)) return@synchronized false
        val cleaned = conversation.copy(
            title = normaliseTitle(conversation.title),
            updatedAt = clock(),
            // A message may carry only attachments (a pasted file with no question); keep it.
            turns = conversation.turns.filter { it.text.isNotBlank() || it.attachments.isNotEmpty() },
        )
        storeLocked(cleaned)
        persistIndexLocked()
        true
    }

    override fun rename(id: String, title: String?): Boolean = synchronized(lock) {
        ensureLoadedLocked()
        val conversation = readConversationLocked(id) ?: return@synchronized false
        storeLocked(conversation.copy(title = normaliseTitle(title), updatedAt = clock()))
        persistIndexLocked()
        true
    }

    override fun delete(id: String): Boolean = synchronized(lock) {
        ensureLoadedLocked()
        if (!entries.containsKey(id)) return@synchronized false
        val file = transcriptFile(id)
        // A chat whose file is still there would come back at the next start, so it stays listed.
        if (file.exists() && !file.delete()) return@synchronized false
        entries.remove(id)
        searchCorpus.remove(id)?.let { searchCorpusChars -= it.charCount }
        // Deleted means deleted: no unfinished copy may bring the chat back.
        conversationsDir.listFiles { temp -> AtomicFiles.isTempOf(temp.name, file.name) }
            ?.forEach { it.delete() }
        leftovers = leftovers.filter { it.exists() }
        if (active == id) active = sortedEntriesLocked().firstOrNull()?.id
        persistIndexLocked()
        true
    }

    override fun activeId(): String? = synchronized(lock) {
        ensureLoadedLocked()
        active
    }

    override fun setActiveId(id: String?): Boolean = synchronized(lock) {
        ensureLoadedLocked()
        if (id != null && !entries.containsKey(id)) return@synchronized false
        active = id
        persistIndexLocked()
        true
    }

    // ---- recovery ----------------------------------------------------------------------------

    /** One readable leftover, decoded when asked for so a start never pays for it. */
    private class Unfinished(val file: File, val conversation: Conversation)

    override fun unfinished(): UnfinishedChats = synchronized(lock) {
        ensureLoadedLocked()
        val (readable, unreadable) = scanLeftoversLocked()
        UnfinishedChats(readable.map { it.conversation.id }.distinct().size, unreadable.size)
    }

    override fun restoreUnfinished(openId: String?, copyTitle: (String) -> String): UnfinishedChats =
        synchronized(lock) {
            ensureLoadedLocked()
            // Oldest first, so with several leftovers of one chat the newest ends up under its id.
            scanLeftoversLocked().first.sortedBy { it.conversation.updatedAt }.forEach { item ->
                try {
                    restoreLocked(item.conversation, openId, copyTitle)
                    item.file.delete()
                } catch (error: IOException) {
                    Log.w(TAG, "could not restore " + item.file.name, error)
                }
            }
            persistIndexLocked()
            unfinished()
        }

    override fun discardUnfinished() = synchronized(lock) {
        ensureLoadedLocked()
        scanLeftoversLocked().first.forEach { it.file.delete() }
    }

    override fun keepUnreadable() = synchronized(lock) {
        ensureLoadedLocked()
        scanLeftoversLocked().second.forEach { file ->
            // Kept for the user under a name no later start asks about again.
            file.renameTo(File(conversationsDir, file.name.removeSuffix(AtomicFiles.TEMP_SUFFIX) + UNREADABLE_SUFFIX))
        }
    }

    /**
     * Splits the leftovers into readable and unreadable, and removes the ones that hold nothing the
     * saved chats do not have: an empty draft, an identical or older version, or a half-written file
     * of a chat whose saved version is fine.
     */
    private fun scanLeftoversLocked(): Pair<List<Unfinished>, List<File>> {
        val readable = ArrayList<Unfinished>()
        val unreadable = ArrayList<File>()
        leftovers = leftovers.filter { it.isFile }
        leftovers.forEach { file ->
            val id = file.name.substringBefore(".json")
            val saved = readConversationLocked(id)
            val found = runCatching { decodeConversationLocked(file.readText()).copy(id = id) }.getOrNull()
            when {
                found == null -> if (saved != null || file.length() == 0L) file.delete() else unreadable += file
                isEmpty(found) || (saved != null && saved.contains(found)) -> file.delete()
                else -> readable += Unfinished(file, found)
            }
        }
        return readable to unreadable
    }

    private fun isEmpty(conversation: Conversation): Boolean =
        conversation.turns.isEmpty() && conversation.title == null && conversation.systemPrompt == null &&
            conversation.overrides == null && conversation.documentIds.isEmpty()

    /** True when [other] is an earlier (or the same) state of this chat, so dropping it loses nothing. */
    private fun Conversation.contains(other: Conversation): Boolean =
        updatedAt >= other.updatedAt && turns.size >= other.turns.size &&
            turns.subList(0, other.turns.size) == other.turns

    private fun restoreLocked(found: Conversation, openId: String?, copyTitle: (String) -> String) {
        val saved = readConversationLocked(found.id)
        when {
            saved == null && found.id != openId -> storeLocked(found)
            saved != null && saved.contains(found) -> Unit
            // The chat on screen is never replaced under the user: the other version becomes a copy.
            saved == null || found.id == openId || saved.updatedAt > found.updatedAt ->
                storeLocked(copyOf(found, copyTitle))
            else -> {
                if (!found.contains(saved)) storeLocked(copyOf(saved, copyTitle))
                storeLocked(found)
            }
        }
    }

    /** A second version under its own id. An attachment is opened by chat id, so its file is copied. */
    private fun copyOf(source: Conversation, copyTitle: (String) -> String): Conversation {
        val id = uniqueIdLocked()
        return source.copy(
            id = id,
            title = copyTitle(source.title ?: ConversationTitles.derive(source.turns).orEmpty()),
            turns = source.turns.map { turn ->
                turn.copy(
                    attachments = turn.attachments.map { attachments?.copyTo(source.id, it, id) ?: it },
                )
            },
        )
    }

    // ---- loading -----------------------------------------------------------------------------

    private fun ensureLoadedLocked() {
        if (initialized) return
        initialized = true
        conversationsDir.mkdirs()
        collectLeftoversLocked()
        val index = readIndexLocked()
        // C1-O1: the index caches the list summaries; decoding every transcript on every cold start
        // is what made a long history slow. The cache is trusted only while its signature - the
        // transcript count and the newest transcript mtime - matches the files on disk. Any change,
        // or an index written before the signature existed, rebuilds from the transcripts, which
        // stay the source of truth.
        val signature = transcriptSignatureLocked()
        if (index != null && index.transcriptCount == signature.first && index.newestMtime == signature.second) {
            applyIndexLocked(index)
        } else {
            rebuildFromTranscriptsLocked()
        }
        migrateLegacyLocked()
        // An existing index is authoritative about the active id, including an explicit "none".
        // Only a missing/corrupt index falls back to opening the newest conversation.
        val fallbackActive = if (index == null) sortedEntriesLocked().firstOrNull()?.id else null
        active = index?.activeId?.takeIf { entries.containsKey(it) } ?: fallbackActive
        persistIndexLocked()
    }

    /** Only names are read here; the files are decoded when the recovery is asked for. */
    private fun collectLeftoversLocked() {
        val (indexTemps, transcriptTemps) = conversationsDir.listFiles { file ->
            file.isFile && file.name.endsWith(AtomicFiles.TEMP_SUFFIX) && file.name.contains(".json")
        }.orEmpty().partition { AtomicFiles.isTempOf(it.name, INDEX_FILE) }
        // The index is rebuilt from the transcripts, so an unfinished one is worth nothing.
        indexTemps.forEach { it.delete() }
        leftovers = transcriptTemps.filter { AtomicFiles.isTempOf(it.name, it.name.substringBefore(".json") + ".json") }
    }

    /** Loads the cached summaries after [ensureLoadedLocked] matched the index to the files. */
    private fun applyIndexLocked(index: IndexDto) {
        entries.clear()
        index.conversations.forEach { entries[it.id] = it }
    }

    /** Count and newest mtime of the transcript files; an index is valid only for this signature. */
    private fun transcriptSignatureLocked(): Pair<Int, Long> {
        val files = conversationsDir.listFiles { file ->
            file.isFile && file.extension == "json" && file.name != INDEX_FILE
        } ?: return 0 to 0L
        return files.size to (files.maxOfOrNull { it.lastModified() } ?: 0L)
    }

    /** Rebuilds the in-memory index from the transcript files; the files are the source of truth. */
    private fun rebuildFromTranscriptsLocked() {
        entries.clear()
        clearSearchCorpusLocked()
        val files = conversationsDir.listFiles { file ->
            file.isFile && file.extension == "json" && file.name != INDEX_FILE
        } ?: return
        files.sortedBy { it.name }.forEach { file ->
            val conversation = runCatching {
                decodeConversationLocked(file.readText())
            }.getOrElse { error ->
                Log.w(TAG, "skipping unreadable conversation file " + file.name, error)
                null
            }
            if (conversation != null) entries[conversation.id] = entryOf(conversation)
        }
    }

    /** The stored index, or null when it is missing or unreadable (a corrupt copy is kept). */
    private fun readIndexLocked(): IndexDto? {
        if (!indexFile.isFile) return null
        val raw = runCatching { indexFile.readText() }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { json.decodeFromString<IndexDto>(raw) }.getOrElse { error ->
            Log.w(TAG, "conversation index is unreadable; rebuilding from transcripts", error)
            backupCorruptIndexLocked()
            null
        }
    }

    private fun migrateLegacyLocked() {
        if (!legacyFile.isFile || migratedFile.isFile) return
        val raw = runCatching { legacyFile.readText() }.getOrNull()
        val turns = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<LegacyTurnDto>>(raw) }
                .getOrElse { error ->
                    Log.w(TAG, "the M3 conversation file is unreadable; keeping it as migrated", error)
                    emptyList()
                }
                .mapNotNull { it.toTurn() }
                .filter { it.text.isNotBlank() }
        }
        if (turns.isNotEmpty()) {
            val now = clock()
            val conversation = Conversation(
                id = uniqueIdLocked(),
                title = null,
                createdAt = legacyFile.lastModified().takeIf { it > 0L } ?: now,
                updatedAt = now,
                turns = turns,
            )
            try {
                storeLocked(conversation)
            } catch (error: IOException) {
                // The old file is still the only copy: leave it unmarked and try at the next start.
                Log.w(TAG, "could not import the M3 conversation yet", error)
                return
            }
            if (active == null) active = conversation.id
        }
        markLegacyMigratedLocked()
    }

    private fun markLegacyMigratedLocked() {
        runCatching {
            if (legacyFile.renameTo(migratedFile)) return@runCatching
            migratedFile.writeText(legacyFile.readText())
            legacyFile.delete()
        }.onFailure { error -> Log.w(TAG, "could not mark the M3 conversation as migrated", error) }
    }

    // ---- reading / writing -------------------------------------------------------------------

    private fun readConversationLocked(id: String): Conversation? {
        val file = transcriptFile(id)
        if (!file.isFile) return null
        val raw = runCatching { file.readText() }.getOrNull() ?: return null
        return runCatching { decodeConversationLocked(raw) }.getOrElse { error ->
            Log.w(TAG, "unreadable conversation " + id, error)
            null
        }
    }

    /**
     * A-3: the cached searchable fields of one conversation. A miss is one file read, a hit is none;
     * the cache is invalidated by every write in this class and bounded by characters.
     */
    private fun corpusLocked(id: String): SearchCorpus? {
        searchCorpus[id]?.let { return it }
        val conversation = readConversationLocked(id) ?: return null
        val corpus = SearchCorpus(
            title = conversation.title,
            turns = conversation.turns.map { it.text }.filter { it.isNotEmpty() },
        )
        putCorpusLocked(id, corpus)
        return corpus
    }

    private fun putCorpusLocked(id: String, corpus: SearchCorpus) {
        searchCorpus.remove(id)?.let { searchCorpusChars -= it.charCount }
        searchCorpus[id] = corpus
        searchCorpusChars += corpus.charCount
        val iterator = searchCorpus.entries.iterator()
        while (searchCorpusChars > SEARCH_CORPUS_MAX_CHARS && iterator.hasNext()) {
            val eldest = iterator.next()
            iterator.remove()
            searchCorpusChars -= eldest.value.charCount
        }
    }

    private fun clearSearchCorpusLocked() {
        searchCorpus.clear()
        searchCorpusChars = 0L
    }

    private fun decodeConversationLocked(raw: String): Conversation {
        val dto = json.decodeFromString<TranscriptDto>(raw)
        return Conversation(
            id = dto.id,
            title = normaliseTitle(dto.title),
            createdAt = dto.createdAt,
            updatedAt = dto.updatedAt,
            turns = dto.turns.mapNotNull { turn ->
                turn.toTurn(attachmentsFromJson(turn.attachments), citationsFromJson(turn.citations))
            },
            systemPrompt = dto.systemPrompt?.trim()?.takeIf { it.isNotEmpty() },
            overrides = dto.overrides?.takeIf { !it.isEmpty() },
            documentIds = documentIdsFromJson(dto.documentIds),
            // 1.8: additive optional field; transcripts written before personas decode to null.
            personaId = dto.personaId?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    /** Writes first, then updates the list and the search cache, so a failed write changes neither. */
    private fun storeLocked(conversation: Conversation) {
        writeConversationLocked(conversation)
        entries[conversation.id] = entryOf(conversation)
        putCorpusLocked(
            conversation.id,
            SearchCorpus(conversation.title, conversation.turns.map { it.text }.filter { it.isNotEmpty() }),
        )
    }

    private fun writeConversationLocked(conversation: Conversation) {
        val dto = TranscriptDto(
            id = conversation.id,
            title = normaliseTitle(conversation.title),
            createdAt = conversation.createdAt,
            updatedAt = conversation.updatedAt,
            systemPrompt = conversation.systemPrompt?.trim()?.takeIf { it.isNotEmpty() },
            overrides = conversation.overrides?.takeIf { !it.isEmpty() },
            // JsonArray needs elements, not strings: wrap the ids so decode is symmetric with
            // documentIdsFromJson (which accepts both a missing field and a list of primitives).
            documentIds = JsonArray(conversation.documentIds.map { JsonPrimitive(it) }),
            personaId = conversation.personaId,
            turns = conversation.turns.map { turn ->
                TurnDto(
                    role = turn.role.name,
                    text = turn.text,
                    attachments = JsonArray(attachmentsToJson(turn.attachments)),
                    citations = JsonArray(citationsToJson(turn.citations)),
                    stopped = turn.stopped,
                    truncated = turn.truncated,
                    citationsRetrieved = turn.citationsRetrieved,
                    citationNumbers = turn.citationNumbers,
                    modelName = turn.modelName,
                    previousAttempt = turn.previousAttempt?.let(::previousAttemptToJson),
                    // docs/59 A-2: both sides of a comparison survive a reopen; absent in every
                    // pre-1.9 transcript, which decodes to null and stays valid.
                    stats = turn.stats?.let(::attemptStatsToJson),
                )
            },
        )
        files.write(transcriptFile(conversation.id), json.encodeToString(dto))
    }

    /** A failure is logged only: the next start rebuilds the index from the transcripts. */
    private fun persistIndexLocked() {
        val signature = transcriptSignatureLocked()
        val dto = IndexDto(
            activeId = active,
            conversations = sortedEntriesLocked(),
            transcriptCount = signature.first,
            newestMtime = signature.second,
        )
        try {
            files.write(indexFile, json.encodeToString(dto))
        } catch (error: IOException) {
            Log.w(TAG, "could not write the conversation index", error)
        }
    }

    private fun backupCorruptIndexLocked() {
        runCatching {
            if (indexFile.isFile) {
                File(conversationsDir, INDEX_FILE + ".corrupt").writeText(indexFile.readText())
                indexFile.delete()
            }
        }.onFailure { error -> Log.w(TAG, "could not back up the corrupt conversation index", error) }
    }

    // ---- small helpers -----------------------------------------------------------------------

    private fun transcriptFile(id: String): File = File(conversationsDir, id + ".json")

    private fun uniqueIdLocked(): String {
        repeat(100) {
            val id = nextId()
            if (!entries.containsKey(id) && !transcriptFile(id).exists()) return id
        }
        return nextId()
    }

    private fun sortedEntriesLocked(): List<EntryDto> = entries.values.sortedWith(
        compareByDescending<EntryDto> { it.updatedAt }.thenByDescending { it.id },
    )

    private fun entryOf(conversation: Conversation): EntryDto = EntryDto(
        id = conversation.id,
        title = normaliseTitle(conversation.title),
        derivedTitle = ConversationTitles.derive(conversation.turns),
        preview = previewOf(conversation.turns),
        messageCount = conversation.turns.size,
        createdAt = conversation.createdAt,
        updatedAt = conversation.updatedAt,
    )

    private fun previewOf(turns: List<ChatTurn>): String {
        val last = turns.lastOrNull { it.text.isNotBlank() } ?: return ""
        val firstLine = last.text.trim().lineSequence().firstOrNull { it.isNotBlank() } ?: return ""
        // The preview is a sentence, not source: drop block markers so a markdown answer does not
        // surface as "## Title" in the library list.
        val readable = firstLine.trim().replace(PREVIEW_MARKER, "").trim()
        return readable.replace(WHITESPACE, " ").take(PREVIEW_LENGTH)
    }

    private fun normaliseTitle(title: String?): String? = title?.trim()?.takeIf { it.isNotEmpty() }

    // ---- attachment transcripts --------------------------------------------------------------

    /**
     * Attachment metadata for one turn. The bytes stay in the [AttachmentStore]; the transcript keeps
     * the durable description so a reopened conversation still shows what was sent.
     */
    private fun attachmentsToJson(attachments: List<Attachment>): List<JsonElement> =
        attachments.map { attachment ->
            buildJsonObject {
                put("id", attachment.id)
                put("kind", attachment.kind.name)
                put("displayName", attachment.displayName)
                put("mimeType", attachment.mimeType)
                put("sizeBytes", attachment.sizeBytes)
                attachment.localPath?.let { put("localPath", it) }
                attachment.extractedText?.let { put("extractedText", it) }
                if (attachment.meta.isNotEmpty()) {
                    put(
                        "meta",
                        buildJsonObject {
                            attachment.meta.forEach { (key, value) -> put(key, value) }
                        },
                    )
                }
            }
        }

    /**
     * Tolerant read: a missing list is empty, and one corrupt/unknown entry is skipped instead of
     * failing the whole transcript. M3-M6 transcripts simply have no attachments key.
     */
    private fun attachmentsFromJson(element: JsonElement?): List<Attachment> =
        runCatching { element?.jsonArray }.getOrNull()
            ?.mapNotNull { item ->
                runCatching { attachmentFromJson(item.jsonObject) }.getOrNull()
            }
            ?: emptyList()

    private fun attachmentFromJson(element: JsonObject): Attachment? {
        val id = element["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val kindName = element["kind"]?.jsonPrimitive?.contentOrNull ?: return null
        val kind = AttachmentKind.entries.firstOrNull { it.name == kindName } ?: return null
        return Attachment(
            id = id,
            kind = kind,
            displayName = element["displayName"]?.jsonPrimitive?.contentOrNull
                ?: kind.name.lowercase(),
            mimeType = element["mimeType"]?.jsonPrimitive?.contentOrNull
                ?: "application/octet-stream",
            sizeBytes = element["sizeBytes"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
            localPath = element["localPath"]?.jsonPrimitive?.contentOrNull,
            extractedText = element["extractedText"]?.jsonPrimitive?.contentOrNull,
            meta = runCatching {
                element["meta"]?.jsonObject?.mapValues { (_, value) ->
                    value.jsonPrimitive.content
                }
            }.getOrNull() ?: emptyMap(),
        )
    }

    // ---- citation transcripts ----------------------------------------------------------------

    /** A grounded answer keeps a snapshot of its cited sources; bytes and vectors stay in the library. */
    private fun citationsToJson(citations: List<Citation>): List<JsonElement> =
        citations.map { citation ->
            buildJsonObject {
                put("documentId", citation.documentId)
                put("chunkId", citation.chunkId)
                put("documentName", citation.documentName)
                put("page", citation.page)
                put("snippet", citation.snippet)
            }
        }

    /** Tolerant read: unknown or partial citation entries are skipped, never fatal. */
    private fun citationsFromJson(element: JsonElement?): List<Citation> =
        runCatching { element?.jsonArray }.getOrNull()
            ?.mapNotNull { item ->
                runCatching {
                    val stored = item.jsonObject
                    val documentId = stored["documentId"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() } ?: return@runCatching null
                    val chunkId = stored["chunkId"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() } ?: return@runCatching null
                    Citation(
                        documentId = documentId,
                        chunkId = chunkId,
                        documentName = stored["documentName"]?.jsonPrimitive?.contentOrNull
                            ?: documentId,
                        page = stored["page"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                        snippet = stored["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                }.getOrNull()
            }
            ?: emptyList()

    /** Conversation document scope: unknown/blank ids are dropped so stale metadata stays harmless. */
    private fun documentIdsFromJson(element: JsonElement?): List<String> =
        runCatching { element?.jsonArray }.getOrNull()
            ?.mapNotNull { item -> item.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() } }
            ?: emptyList()

    // ---- serialised shapes -------------------------------------------------------------------

    @Serializable
    private data class IndexDto(
        val schemaVersion: Int = SCHEMA_VERSION,
        val activeId: String? = null,
        val conversations: List<EntryDto> = emptyList(),
        /** C1-O1 cache signature: how many transcripts the index was built from, -1 when absent. */
        val transcriptCount: Int = -1,
        /** C1-O1 cache signature: newest transcript mtime the index was built from, -1 when absent. */
        val newestMtime: Long = -1L,
    )

    /** A-3: exactly the fields search can match, kept apart from the full decoded transcript. */
    private data class SearchCorpus(val title: String?, val turns: List<String>) {
        val charCount: Int = (title?.length ?: 0) + turns.sumOf { it.length }
    }

    @Serializable
    private data class EntryDto(
        val id: String,
        val title: String? = null,
        val derivedTitle: String? = null,
        val preview: String = "",
        val messageCount: Int = 0,
        val createdAt: Long = 0L,
        val updatedAt: Long = 0L,
    ) {
        fun toSummary(): ConversationSummary = ConversationSummary(
            id = id,
            title = title,
            preview = preview,
            messageCount = messageCount,
            updatedAt = updatedAt,
            derivedTitle = derivedTitle,
        )
    }

    @Serializable
    private data class TranscriptDto(
        val schemaVersion: Int = SCHEMA_VERSION,
        val id: String,
        val title: String? = null,
        val createdAt: Long,
        val updatedAt: Long,
        val systemPrompt: String? = null,
        val overrides: GenerationOverrides? = null,
        /** Raw JSON so M7-era transcripts without a scope stay readable. */
        val documentIds: JsonElement? = null,
        /** 1.8: the curated persona seat; absent in pre-1.8 transcripts and therefore optional. */
        val personaId: String? = null,
        val turns: List<TurnDto> = emptyList(),
    )

    @Serializable
    private data class TurnDto(
        val role: String,
        val text: String,
        /**
         * Raw JSON so a missing, unknown or partially corrupt list can never fail the transcript;
         * writers always pass a JSON array, empty for a turn without attachments.
         */
        val attachments: JsonElement? = null,
        /** Raw JSON citation list, same tolerant-read rule as attachments. */
        val citations: JsonElement? = null,
        /** B2: the answer is a partial the user stopped; kept so a reopen shows the same marker. */
        val stopped: Boolean = false,
        /** B3: the answer ended at the token ceiling rather than at an ending. */
        val truncated: Boolean = false,
        /** B3: the model cited nothing, so the citations are the retrieved set. */
        val citationsRetrieved: Boolean = false,
        /** P1-10: the source number each citation was written as, aligned with the citation list. */
        val citationNumbers: List<Int> = emptyList(),
        /** docs/58 W3: the model that wrote this answer, so its provenance survives a reopen. */
        val modelName: String? = null,
        /** docs/58 W3: the attempt a retry replaced, raw JSON with the same tolerant-read rule. */
        val previousAttempt: JsonElement? = null,
        /** docs/59 A-2: this answer's measured stats, raw JSON with the same tolerant-read rule. */
        val stats: JsonElement? = null,
    ) {
        fun toTurn(
            attachments: List<Attachment> = emptyList(),
            citations: List<Citation> = emptyList(),
        ): ChatTurn? = when (role) {
            Role.USER.name -> ChatTurn(Role.USER, text, attachments, citations)
            Role.ASSISTANT.name -> ChatTurn(
                role = Role.ASSISTANT,
                text = text,
                attachments = attachments,
                citations = citations,
                stopped = stopped,
                truncated = truncated,
                citationsRetrieved = citationsRetrieved,
                citationNumbers = citationNumbers,
                modelName = modelName?.trim()?.takeIf { it.isNotEmpty() },
                previousAttempt = previousAttemptFromJson(previousAttempt),
                stats = attemptStatsFromJson(stats),
            )
            else -> null
        }
    }

    @Serializable
    private data class LegacyTurnDto(val role: String, val text: String) {
        fun toTurn(): ChatTurn? = when (role) {
            Role.USER.name -> ChatTurn(Role.USER, text)
            Role.ASSISTANT.name -> ChatTurn(Role.ASSISTANT, text)
            else -> null
        }
    }

    companion object {
        internal const val CONVERSATIONS_DIR = "conversations"
        internal const val INDEX_FILE = "index.json"
        internal const val LEGACY_FILE = "conversation.json"
        internal const val MIGRATED_FILE = "conversation.json.migrated"
        internal const val UNREADABLE_SUFFIX = ".unreadable"
        private const val SCHEMA_VERSION = 2
        private const val PREVIEW_LENGTH = 96
        // A-3: about 8 MB of UTF-16 at the cap; a typical history stays far below it.
        private const val SEARCH_CORPUS_MAX_CHARS = 4_000_000
        private const val TAG = "SirrakConversations"
        private val WHITESPACE = Regex("\\s+")
        private val PREVIEW_MARKER = Regex("^(#{1,6}\\s+|>\\s?|[-*•]\\s+|\\d+[.)]\\s+)")
    }
}

// ---- previous attempt transcripts (file scope: nested DTOs read them) ------------------------

/**
 * docs/58 W3: the replaced attempt travels as data on the surviving answer. It is written as an
 * object so a future field can be added without turning an old transcript unreadable.
 */
private fun previousAttemptToJson(attempt: PreviousAttempt): JsonElement = buildJsonObject {
    put("text", attempt.text)
    put("modelName", attempt.modelName)
    put("stopped", attempt.stopped)
    put("truncated", attempt.truncated)
    attempt.stats?.let { put("stats", attemptStatsToJson(it)) }
}

/** docs/59 A-2: one measured attempt as a plain object; no field here is free text. */
private fun attemptStatsToJson(stats: AttemptStats): JsonElement = buildJsonObject {
    put("promptTokens", stats.promptTokens)
    put("generatedTokens", stats.generatedTokens)
    put("prefillMs", stats.prefillMs)
    put("ttftMs", stats.ttftMs)
    put("generationMs", stats.generationMs)
    put("tokensPerSecond", stats.tokensPerSecond)
}

/** Tolerant read: a missing, partial or zero block is "not measured", never a failed load. */
private fun attemptStatsFromJson(element: JsonElement?): AttemptStats? {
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

/** Tolerant read: a missing, malformed or blank attempt is no attempt, never a failed load. */
private fun previousAttemptFromJson(element: JsonElement?): PreviousAttempt? {
    val stored = runCatching { element?.jsonObject }.getOrNull() ?: return null
    val text = stored["text"]?.jsonPrimitive?.contentOrNull ?: return null
    if (text.isBlank()) return null
    return PreviousAttempt(
        text = text,
        modelName = stored["modelName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        stopped = stored["stopped"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
        truncated = stored["truncated"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
        stats = attemptStatsFromJson(stored["stats"]),
    )
}
