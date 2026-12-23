package app.sirrak.feature.chat

import app.sirrak.core.runtime.AppLanguage
import app.sirrak.core.runtime.AttemptStats
import app.sirrak.core.runtime.ChatTurn
import app.sirrak.core.runtime.ContentRepository
import app.sirrak.core.runtime.Conversation
import app.sirrak.core.runtime.ConversationLibrary
import app.sirrak.core.runtime.ConversationSummary
import app.sirrak.core.runtime.DemoReply
import app.sirrak.core.runtime.EngineChunk
import app.sirrak.core.runtime.EngineStats
import app.sirrak.core.runtime.EngineStatus
import app.sirrak.core.runtime.InferenceEngine
import app.sirrak.core.runtime.LocalisedText
import app.sirrak.core.runtime.ModelInfo
import app.sirrak.core.runtime.PromptPreset
import app.sirrak.core.runtime.Role
import app.sirrak.core.runtime.Suggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Multi-conversation behaviour of the chat store: a conversation library replaces the single M3
 * transcript, the newest or last-opened conversation is restored, and switching never loses turns.
 */
class ChatStoreConversationsTest {

    private class FakeEngine(
        initial: EngineStatus = EngineStatus.Ready("Qwen"),
        private val chunks: List<EngineChunk> = listOf(
            EngineChunk.Delta("مرحباً"),
            EngineChunk.Completed(emptyList()),
        ),
    ) : InferenceEngine {
        override val id = "fake"
        override val displayName = "Fake"
        override val status = MutableStateFlow(initial)

        override fun stream(prompt: String, history: List<ChatTurn>): Flow<EngineChunk> = flow {
            chunks.forEach { emit(it) }
        }
    }

    private class FakeContent : ContentRepository {
        override fun suggestions(): List<Suggestion> = emptyList()
        override fun models(): List<ModelInfo> = emptyList()
        override fun demoReply(prompt: String): DemoReply = DemoReply(emptyList(), emptyList())
    }

    private class FakeLibrary : ConversationLibrary {
        val conversations = LinkedHashMap<String, Conversation>()
        var active: String? = null
        var createCalls = 0
        var saveCalls = 0
        private var next = 0
        private var clock = 1_000L

        override fun list(): List<ConversationSummary> = conversations.values
            .sortedByDescending { it.updatedAt }
            .map {
                ConversationSummary(
                    id = it.id,
                    title = it.title,
                    preview = "",
                    messageCount = it.turns.size,
                    updatedAt = it.updatedAt,
                    derivedTitle = app.sirrak.core.runtime.ConversationTitles.derive(it.turns),
                )
            }

        override fun search(query: String): List<ConversationSummary> {
            val needle = query.trim()
            if (needle.isEmpty()) return list()
            return list().filter { summary ->
                val conversation = conversations.getValue(summary.id)
                app.sirrak.core.runtime.ConversationSearch.matches(conversation, needle)
            }
        }

        override fun find(id: String): Conversation? = conversations[id]

        override fun create(title: String?): Conversation {
            createCalls++
            val conversation = Conversation(
                id = "id-" + next++,
                title = title,
                createdAt = clock++,
                updatedAt = clock++,
            )
            conversations[conversation.id] = conversation
            return conversation
        }

        var forgetConversations = false

        override fun save(conversation: Conversation): Boolean {
            saveCalls++
            // false is the library's "this id is unknown" answer, never a write error.
            if (forgetConversations) return false
            if (!conversations.containsKey(conversation.id)) return false
            conversations[conversation.id] = conversation.copy(updatedAt = clock++)
            return true
        }

        override fun rename(id: String, title: String?): Boolean {
            val conversation = conversations[id] ?: return false
            conversations[id] = conversation.copy(title = title?.trim()?.ifBlank { null })
            return true
        }

        override fun delete(id: String): Boolean {
            if (conversations.remove(id) == null) return false
            if (active == id) active = list().firstOrNull()?.id
            return true
        }

        override fun activeId(): String? = active

        override fun setActiveId(id: String?): Boolean {
            if (id != null && !conversations.containsKey(id)) return false
            active = id
            return true
        }

        fun seed(id: String, turns: List<ChatTurn>, updatedAt: Long): Conversation {
            val conversation = Conversation(id, null, createdAt = updatedAt, updatedAt = updatedAt, turns = turns)
            conversations[id] = conversation
            return conversation
        }

        /** An empty conversation with content in its per-conversation layers (C3-O1 pruning guard). */
        fun seedConfigured(id: String, systemPrompt: String, updatedAt: Long = 500L): Conversation {
            val conversation = Conversation(
                id = id,
                title = null,
                createdAt = updatedAt,
                updatedAt = updatedAt,
                systemPrompt = systemPrompt,
            )
            conversations[id] = conversation
            return conversation
        }
    }

    private suspend fun ChatStore.awaitIdle() {
        while (streaming) kotlinx.coroutines.yield()
    }

    @Test
    fun `first launch creates and activates exactly one conversation`() {
        val library = FakeLibrary()

        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        assertEquals(1, library.createCalls)
        assertEquals("id-0", store.conversationId)
        assertEquals("id-0", library.active)
        assertTrue(store.items.isEmpty())
        // C3-O1: the fresh chat is a hidden draft - an id exists so editing/attachments work, but an
        // empty chat is not a library row the user can see.
        assertTrue(store.conversations().isEmpty())
    }

    @Test
    fun `the last active conversation is restored with its transcript`() {
        val library = FakeLibrary()
        library.seed("older", listOf(ChatTurn(Role.USER, "قديم")), updatedAt = 1_000L)
        library.seed("newer", listOf(ChatTurn(Role.USER, "نشط")), updatedAt = 2_000L)
        library.active = "older"

        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        assertEquals("older", store.conversationId)
        assertEquals(1, store.items.size)
        assertEquals("قديم", (store.items.first() as ChatStore.Item.User).text)
        // Restoring an existing conversation must not create a second one.
        assertEquals(0, library.createCalls)
    }

    @Test
    fun `a new conversation starts empty and keeps the old transcript`() {
        val library = FakeLibrary()
        val seeded = library.seed("one", listOf(ChatTurn(Role.USER, "سؤال"), ChatTurn(Role.ASSISTANT, "جواب")), updatedAt = 1_000L)
        library.active = "one"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        assertEquals(2, store.items.size)

        store.newConversation()

        assertTrue(store.items.isEmpty())
        assertEquals(2, library.conversations.size)
        assertEquals(2, library.conversations.getValue(seeded.id).turns.size)
        assertEquals(store.conversationId, library.active)
        assertNotEquals("one", store.conversationId)
    }

    @Test
    fun `opening another conversation shows its transcript and marks it active`() {
        val library = FakeLibrary()
        library.seed("a", listOf(ChatTurn(Role.USER, "أ")), updatedAt = 1_000L)
        library.seed("b", listOf(ChatTurn(Role.USER, "ب")), updatedAt = 2_000L)
        library.active = "b"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        assertTrue(store.openConversation("a"))

        assertEquals("a", store.conversationId)
        assertEquals("a", library.active)
        assertEquals("أ", (store.items.first() as ChatStore.Item.User).text)
        assertFalse(store.openConversation("missing"))
        assertEquals("a", store.conversationId)
    }

    @Test
    fun `a completed exchange is saved into the active conversation only`() = runBlocking {
        val library = FakeLibrary()
        library.seed("other", listOf(ChatTurn(Role.USER, "آخر")), updatedAt = 500L)
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        // Restore may open the newest seeded conversation; start a clean one for this exchange.
        store.newConversation()
        val activeId = store.conversationId!!

        store.send("سؤال", this)
        store.awaitIdle()

        val current = library.conversations.getValue(activeId)
        assertEquals(listOf(ChatTurn(Role.USER, "سؤال"), ChatTurn(Role.ASSISTANT, "مرحباً")), current.turns)
        assertEquals(1, library.conversations.getValue("other").turns.size)
    }

    @Test
    fun `deleting the active conversation opens the newest remaining one`() {
        val library = FakeLibrary()
        library.seed("a", listOf(ChatTurn(Role.USER, "أ")), updatedAt = 1_000L)
        library.seed("b", listOf(ChatTurn(Role.USER, "ب")), updatedAt = 2_000L)
        library.active = "b"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        assertTrue(store.deleteConversation("b"))

        assertNull(library.find("b"))
        assertEquals("a", store.conversationId)
        assertEquals("a", library.active)
        assertEquals("أ", (store.items.first() as ChatStore.Item.User).text)
    }

    @Test
    fun `deleting the last conversation starts a fresh one`() {
        val library = FakeLibrary()
        library.seed("only", listOf(ChatTurn(Role.USER, "وحيد")), updatedAt = 1_000L)
        library.active = "only"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        assertTrue(store.deleteConversation("only"))

        // The replacement is a hidden draft: deleting the last row must not create an empty one.
        assertTrue(store.conversations().isEmpty())
        assertEquals(store.conversationId, library.active)
        assertTrue(store.items.isEmpty())
    }

    @Test
    fun `deleting a non-active conversation leaves the current transcript alone`() {
        val library = FakeLibrary()
        library.seed("a", listOf(ChatTurn(Role.USER, "أ")), updatedAt = 1_000L)
        library.seed("b", listOf(ChatTurn(Role.USER, "ب")), updatedAt = 2_000L)
        library.active = "b"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        assertTrue(store.deleteConversation("a"))

        assertEquals("b", store.conversationId)
        assertEquals("ب", (store.items.first() as ChatStore.Item.User).text)
    }

    @Test
    fun `a saved conversation can be loaded without switching to it`() {
        val library = FakeLibrary()
        library.seed("a", listOf(ChatTurn(Role.USER, "أ")), updatedAt = 1_000L)
        library.seed("b", listOf(ChatTurn(Role.USER, "ب")), updatedAt = 2_000L)
        library.active = "b"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        val loaded = store.loadConversation("a")

        assertEquals("أ", loaded!!.turns.first().text)
        assertEquals("b", store.conversationId)
        assertNull(store.loadConversation("missing"))
    }

    @Test
    fun `any conversation can be renamed without opening it`() = runBlocking {
        val library = FakeLibrary()
        library.seed("a", listOf(ChatTurn(Role.USER, "أ")), updatedAt = 1_000L)
        library.seed("b", listOf(ChatTurn(Role.USER, "ب")), updatedAt = 2_000L)
        library.active = "b"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        assertEquals(SaveResult.Saved, store.renameConversation("a", "عنوان أ"))

        assertEquals("عنوان أ", library.find("a")!!.title)
        assertNull(store.conversationTitle)
    }

    @Test
    fun `conversations can be searched through the store`() {
        val library = FakeLibrary()
        library.seed("coffee", listOf(ChatTurn(Role.USER, "سؤال عن القهوة")), updatedAt = 1_000L)
        library.seed("weather", listOf(ChatTurn(Role.USER, "كيف الطقس؟")), updatedAt = 2_000L)
        library.active = "weather"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        assertEquals(listOf("coffee"), store.searchConversations("القهوة").map { it.id })
        assertEquals(2, store.searchConversations("  ").size)
    }

    @Test
    fun `renaming the current conversation is stored without changing the transcript`() = runBlocking {
        val library = FakeLibrary()
        library.seed("one", listOf(ChatTurn(Role.USER, "سؤال")), updatedAt = 1_000L)
        library.active = "one"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        store.renameCurrentConversation("خطة الأسبوع")

        assertEquals("خطة الأسبوع", library.find("one")!!.title)
        assertEquals(1, store.items.size)
    }

    // ---- C3-O1: lazy "+", draft per conversation ---------------------------------------------

    @Test
    fun `a new chat becomes a library row on its first question`() = runBlocking {
        val library = FakeLibrary()
        library.seed("old", listOf(ChatTurn(Role.USER, "قديم")), updatedAt = 1_000L)
        library.active = "old"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        assertEquals(listOf("old"), store.conversations().map { it.id })

        store.newConversation()
        val draftId = store.conversationId!!
        // Lazy "+": the transcript exists so the composer and attachments work, but an empty chat is
        // not offered as a library row.
        assertTrue(store.conversations().none { it.id == draftId })

        store.send("سؤال جديد", this)
        store.awaitIdle()

        assertTrue("the first question must add the row", store.conversations().any { it.id == draftId })
        assertEquals(
            listOf("سؤال جديد", "مرحباً"),
            library.conversations.getValue(draftId).turns.map { it.text },
        )
    }

    @Test
    fun `moving on from an unused new chat deletes it`() {
        val library = FakeLibrary()
        val seeded = library.seed("one", listOf(ChatTurn(Role.USER, "سؤال")), updatedAt = 1_000L)
        library.active = "one"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)

        store.newConversation()
        val abandoned = store.conversationId!!
        store.newConversation()
        val current = store.conversationId!!

        assertNotEquals(abandoned, current)
        assertNull("an abandoned draft must not be left behind", library.find(abandoned))
        assertEquals(listOf(seeded.id), store.conversations().map { it.id })
    }

    @Test
    fun `opening a saved conversation deletes the unused draft it replaces`() {
        val library = FakeLibrary()
        library.seed("one", listOf(ChatTurn(Role.USER, "سؤال")), updatedAt = 1_000L)
        library.active = "one"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        store.newConversation()
        val draftId = store.conversationId!!

        assertTrue(store.openConversation("one"))

        assertNull(library.find(draftId))
        assertEquals("one", store.conversationId)
        assertEquals("one", library.active)
    }

    @Test
    fun `launch prunes leftover empty conversations but keeps a configured one`() {
        val library = FakeLibrary()
        // An empty conversation an older build wrote for a tap of "+", and an empty one the user
        // configured (a prompt) - only the first is a leftover.
        val leftover = library.create()
        library.active = leftover.id
        val configured = library.seedConfigured("configured", "تعليمات المحادثة")

        val store = ChatStore(
            FakeEngine(),
            FakeContent(),
            conversations = library,
            // ChatPlugin.install opts into the launch pass; a plain test store does not.
            pruneLeftovers = true,
        )

        assertNull("an unusable empty conversation must be pruned", library.find(leftover.id))
        assertTrue("a configured conversation is content, not a leftover", library.find(configured.id) != null)
        assertEquals("configured", store.conversationId)
        assertEquals(listOf("configured"), store.conversations().map { it.id })
    }

    @Test
    fun `drafts follow their conversation and come back`() {
        val library = FakeLibrary()
        library.seed("a", listOf(ChatTurn(Role.USER, "أ")), updatedAt = 1_000L)
        library.seed("b", listOf(ChatTurn(Role.USER, "ب")), updatedAt = 2_000L)
        library.active = "b"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        assertEquals("b", store.conversationId)

        store.updateDraft("مسودة ب")
        assertTrue(store.openConversation("a"))
        assertEquals("a fresh conversation must not inherit another draft", "", store.draft)

        store.updateDraft("مسودة أ")
        assertTrue(store.openConversation("b"))
        assertEquals("مسودة ب", store.draft)
        assertTrue(store.openConversation("a"))
        assertEquals("مسودة أ", store.draft)
    }

    @Test
    fun `a new chat starts empty and the previous draft is still there`() {
        val library = FakeLibrary()
        library.seed("one", listOf(ChatTurn(Role.USER, "سؤال")), updatedAt = 1_000L)
        library.active = "one"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        store.updateDraft("غير مرسل")

        store.newConversation()

        assertEquals("", store.draft)
        assertTrue(store.openConversation("one"))
        assertEquals("غير مرسل", store.draft)
    }

    @Test
    fun `a save refused for a replaced draft does not raise the failure banner`() {
        val library = FakeLibrary()
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        // A refused save for an id the library no longer knows (a replaced draft) is not a lost
        // transcript; only a thrown write error is. This pinned the banner that appeared after a
        // share-sheet launch in the 1.9 device pass.
        library.forgetConversations = true

        store.newConversation()

        assertFalse(store.saveFailure)
    }

    @Test
    fun `a shared text opens a fresh draft and is never sent`() {
        val library = FakeLibrary()
        library.seed("one", listOf(ChatTurn(Role.USER, "سؤال")), updatedAt = 1_000L)
        library.active = "one"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        store.updateDraft("نصف سؤال")

        store.startSharedDraft("  نصّ من تطبيق آخر  ")

        assertEquals("نصّ من تطبيق آخر", store.draft)
        assertEquals(1, library.conversations.getValue("one").turns.size)
        assertNotEquals("one", store.conversationId)
        // A blank hand-off is a no-op, not an empty conversation.
        val current = store.conversationId
        store.startSharedDraft("   ")
        assertEquals(current, store.conversationId)
        assertEquals("نصّ من تطبيق آخر", store.draft)
    }

    @Test
    fun `sending spends the draft`() = runBlocking {
        val library = FakeLibrary()
        library.seed("one", listOf(ChatTurn(Role.USER, "سؤال")), updatedAt = 1_000L)
        library.active = "one"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        store.updateDraft("سؤالي المعلّق")

        store.send(store.draft, this)
        store.awaitIdle()

        assertEquals("", store.draft)
        assertTrue(library.conversations.getValue("one").turns.any { it.text == "سؤالي المعلّق" })
    }

    @Test
    fun `a suggestion send keeps an unrelated half-written draft`() = runBlocking {
        val library = FakeLibrary()
        library.seed("one", listOf(ChatTurn(Role.USER, "سؤال")), updatedAt = 1_000L)
        library.active = "one"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        store.updateDraft("نصف سؤال")

        store.send("سؤال مقترح", this)
        store.awaitIdle()

        assertEquals("نصف سؤال", store.draft)
    }

    // ---- 1.8 personas -------------------------------------------------------------------------

    private fun personaRecords(): List<PromptPreset> = listOf(
        PromptPreset(
            id = "teacher",
            name = LocalisedText("معلّم", "Tutor"),
            description = LocalisedText("شرح متدرج", "Step by step"),
            systemPrompt = LocalisedText("أنت معلّم.", "You are a tutor."),
            greeting = LocalisedText("أهلًا، ما الموضوع؟", "Hello, what topic?"),
            suggestedPrompts = listOf(
                LocalisedText("اشرح لي", "Explain to me"),
                LocalisedText("مثال من البيت", "A home example"),
            ),
            recommendedModel = "qwen2.5-1.5b-instruct-q4km",
        ),
        PromptPreset(
            id = "plain",
            name = LocalisedText("مختصر", "Concise"),
            description = LocalisedText("قصير", "Short"),
            systemPrompt = LocalisedText("اختصر.", "Be brief."),
        ),
    )

    private fun personaStore(
        library: FakeLibrary,
        language: AppLanguage = AppLanguage.ARABIC,
    ) = ChatStore(
        FakeEngine(),
        FakeContent(),
        conversations = library,
        promptPresets = personaRecords(),
        language = MutableStateFlow(language),
    )

    @Test
    fun `applying a persona sets the conversation prompt and persists the seat`() {
        val library = FakeLibrary()
        val store = personaStore(library)

        assertTrue(store.applyPersona("teacher"))

        assertEquals("teacher", store.activePersona?.id)
        assertEquals("أنت معلّم.", library.find(store.conversationId!!)!!.systemPrompt)
        assertEquals("teacher", library.find(store.conversationId!!)!!.personaId)
        assertEquals("أهلًا، ما الموضوع؟", store.activePersonaGreeting)
        assertEquals(listOf("اشرح لي", "مثال من البيت"), store.activePersonaSuggestions)
        // A seat is content: the otherwise empty draft becomes a real library row.
        assertTrue(store.conversations().any { it.id == store.conversationId })
    }

    @Test
    fun `a persona prompt and greeting follow the app language`() {
        val english = personaStore(FakeLibrary(), AppLanguage.ENGLISH)
        assertTrue(english.applyPersona("teacher"))
        assertEquals("You are a tutor.", english.conversations().single().let { summary ->
            // The conversation record is the source of truth for what the next request sends.
            english.loadConversation(summary.id)!!.systemPrompt
        })
        assertEquals("Hello, what topic?", english.activePersonaGreeting)
        assertEquals(listOf("Explain to me", "A home example"), english.activePersonaSuggestions)
    }

    @Test
    fun `only records with a persona seat can be applied`() {
        val store = personaStore(FakeLibrary())

        assertFalse(store.applyPersona("plain"))
        assertFalse(store.applyPersona("missing"))
        assertNull(store.activePersona)
        assertTrue(store.personas.map { it.id } == listOf("teacher"))
    }

    @Test
    fun `clearing a persona removes both the seat and the prompt it set`() {
        val library = FakeLibrary()
        val store = personaStore(library)
        assertTrue(store.applyPersona("teacher"))

        assertTrue(store.applyPersona(null))

        assertNull(store.activePersona)
        assertNull(store.activePersonaGreeting)
        val saved = library.find(store.conversationId!!)!!
        assertNull(saved.personaId)
        assertNull(saved.systemPrompt)
    }

    @Test
    fun `a hand-edited prompt drops the persona seat while an unchanged save keeps it`() = runBlocking {
        val library = FakeLibrary()
        val store = personaStore(library)
        assertTrue(store.applyPersona("teacher"))
        val seatPrompt = library.find(store.conversationId!!)!!.systemPrompt

        // Saving the same prompt (only the stop list changed) keeps the seat.
        assertEquals(SaveResult.Saved, store.updateConversationConfig(store.conversationId!!, seatPrompt, null))
        assertEquals("teacher", library.find(store.conversationId!!)!!.personaId)

        // Editing the prompt by hand is no longer the seat's prompt.
        assertEquals(SaveResult.Saved, store.updateConversationConfig(store.conversationId!!, "تعليماتي", null))
        assertNull(library.find(store.conversationId!!)!!.personaId)
        assertNull(store.activePersona)
    }

    @Test
    fun `ten mixed-script persona names resolve exactly in both languages`() {
        val names = listOf(
            "المعلّم 2.0" to "Tutor 2.0",
            "باحث/مصادر" to "Researcher/Sources",
            "محرّر — Writer" to "Editor — Writer",
            "مترجم AR→EN" to "Translator AR→EN",
            "ملخّص PDF" to "PDF Summariser",
            "خبير SQL" to "SQL Expert",
            "مستشار محلي (Offline)" to "Local Advisor (Offline)",
            "Nour AI مساعد" to "Nour AI Assistant",
            "مدرّب رقم ٣" to "Coach No. 3",
            "مُخطِّط 2027" to "Planner 2027",
        )
        val presets = names.mapIndexed { index, (ar, en) ->
            PromptPreset(
                id = "mixed-" + index,
                name = LocalisedText(ar, en),
                description = LocalisedText("وصف " + index, "Description " + index),
                systemPrompt = LocalisedText("تعليمات " + index, "Instructions " + index),
                greeting = LocalisedText("مرحبًا " + index, "Hello " + index),
            )
        }
        val arabic = ChatStore(
            FakeEngine(),
            FakeContent(),
            conversations = FakeLibrary(),
            promptPresets = presets,
            language = MutableStateFlow(AppLanguage.ARABIC),
        )
        val english = ChatStore(
            FakeEngine(),
            FakeContent(),
            conversations = FakeLibrary(),
            promptPresets = presets,
            language = MutableStateFlow(AppLanguage.ENGLISH),
        )

        assertEquals(10, arabic.personas.size)
        names.forEachIndexed { index, (ar, en) ->
            assertEquals(ar, arabic.personaName(presets[index]))
            assertEquals(en, english.personaName(presets[index]))
            // The description must localise with the same rule; longest names are the render risk,
            // and the UI ellipsises single-line chips instead of clipping mid-layout.
            assertEquals("وصف " + index, arabic.personaDescription(presets[index]))
            assertEquals("Description " + index, english.personaDescription(presets[index]))
        }
    }

    @Test
    fun `deleting a conversation drops its draft`() {
        val library = FakeLibrary()
        library.seed("a", listOf(ChatTurn(Role.USER, "أ")), updatedAt = 1_000L)
        library.seed("b", listOf(ChatTurn(Role.USER, "ب")), updatedAt = 2_000L)
        library.active = "b"
        val store = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        store.updateDraft("مسودة ب")

        assertTrue(store.deleteConversation("b"))

        assertEquals("a", store.conversationId)
        assertEquals("", store.draft)
    }

    @Test
    fun `measured stats are saved with the turn and restored on reopen`() = runBlocking {
        // docs/59 A-2: the comparison must not depend on a live engine reading; the numbers of each
        // attempt are part of the saved turn, like the answer text and its model name.
        val measured = EngineStats(
            promptTokens = 10,
            generatedTokens = 20,
            prefillMs = 500.0,
            ttftMs = 520.0,
            generationMs = 4_000.0,
            tokensPerSecond = 5.0,
        )
        val library = FakeLibrary()
        val engine = FakeEngine(
            chunks = listOf(
                EngineChunk.Delta("مرحباً"),
                EngineChunk.Completed(emptyList(), measured),
            ),
        )
        val store = ChatStore(engine, FakeContent(), conversations = library)

        store.send("سؤال", this)
        store.awaitIdle()

        val expected = AttemptStats(
            promptTokens = 10,
            generatedTokens = 20,
            prefillMs = 500.0,
            ttftMs = 520.0,
            generationMs = 4_000.0,
            tokensPerSecond = 5.0,
        )
        val conversationId = store.conversationId!!
        assertEquals(expected, library.conversations.getValue(conversationId).turns.last().stats)

        val reopened = ChatStore(FakeEngine(), FakeContent(), conversations = library)
        val restored = reopened.items.last() as ChatStore.Item.Assistant
        assertEquals(expected, restored.stats)
        assertEquals("مرحباً", restored.text)
    }
}
