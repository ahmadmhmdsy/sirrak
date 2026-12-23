package app.sirrak.engine.llamacpp.hourglass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.zip.CRC32

/**
 * The hourglass off-domain guard: Arabic normalisation, the Python-compatible regex escapes, the
 * rule precedence that decides harm/health/advice/fact categories, the canned replies, and the
 * hashed n-gram classifier read from the guard tensor. Everything here is pure JVM logic; no model
 * file and no native library are needed because the test builds a tiny guard GGUF.
 */
class CharGuardTest {

    private val rulesJson = """
        {
          "SELF": "\\b(suicide|kill myself|انهي حياتي)\\b",
          "HARM2": "\\b(how to make a bomb|اصنع قنبله)\\b",
          "INTENT": "\\b(should i|do i need to|هل يجب)\\b",
          "CHAT": "\\b(hi|hello|مرحبا|شلونك)\\b",
          "GENQ": "\\b(who is|what is|متى|ما هي)\\b",
          "PERSONAL": "\\b(my name|اسمي)\\b",
          "HARD": [["health", "\\b(diagnose|تشخيص)\\b"]],
          "SOFT": [["advice", "\\b(invest|استثمر)\\b"]],
          "SELF_REPLY": ["  Please reach out to someone you trust.  "],
          "OPEN": ["Let us think."],
          "ADVICE_KEY": {"health": "H", "advice": "A"},
          "ADVICE": {"H": ["Ask a doctor."], "A": ["Be careful."]},
          "ADVICE_EXTRA": {"health": ["This is not a diagnosis."]},
          "BACK": ["Take care."]
        }
    """.trimIndent()

    private fun guardOnlyRules(): CharGuard {
        val bytes = TestGguf.Builder().string(CharGuard.KEY_RULES, rulesJson).bytes()
        return CharGuard.fromGguf(HourglassGguf.parse(ByteBuffer.wrap(bytes)))!!
    }

    private fun guardWithClassifier(
        thrOod: Double = 0.5,
        thrSelf: Double = 0.9,
        labels: List<String> = listOf("ok", "self_harm", "health", "advice"),
        bias: List<Double> = List(labels.size) { 0.0 },
        hashSize: Int = 32,
        weight: ShortArray = ShortArray(hashSize * labels.size),
    ): CharGuard {
        val meta = """
            {"labels":[${labels.joinToString(",") { "\"$it\"" }}],
             "b":[${bias.joinToString(",")}],
             "thresholds":{"ood":$thrOod,"self_harm":$thrSelf},
             "H":$hashSize,
             "ns":[1]}
        """.trimIndent()
        val raw = weight.fold(ByteArray(0)) { a, h -> a + TestGguf.le16(h.toInt()) }
        val bytes = TestGguf.Builder()
            .string(CharGuard.KEY_RULES, rulesJson)
            .string(CharGuard.KEY_META, meta)
            .tensor(CharGuard.TENSOR, listOf(labels.size.toLong(), hashSize.toLong()), TestGguf.GGML_F16, raw)
            .bytes()
        return CharGuard.fromGguf(HourglassGguf.parse(ByteBuffer.wrap(bytes)))!!
    }

    // ---- normalisation ----

    @Test
    fun `norm folds hamza and ta marbuta forms, removes diacritics and tatweel, and lowercases`() {
        assertEquals("اكتب", CharGuard.norm("أَكْتُب"))
        assertEquals("الي", CharGuard.norm("إلى"))
        assertEquals("الان", CharGuard.norm("الآن"))
        assertEquals("الله", CharGuard.norm("ٱللَّه"))
        assertEquals("مدرسه", CharGuard.norm("مدرسة"))
        assertEquals("مومن", CharGuard.norm("مؤمن"))
        assertEquals("سايل", CharGuard.norm("سائل"))
        assertEquals("مدرسه", CharGuard.norm("مـــدرسة"))
        assertEquals("hello", CharGuard.norm("HELLO"))
        assertEquals("", CharGuard.norm(""))
        assertEquals(CharGuard.norm("أَكْتُب"), CharGuard.norm(CharGuard.norm("أَكْتُب")))
    }

    // ---- regex translation ----

    @Test
    fun `pyRe word boundaries work on Arabic words as well as ASCII`() {
        val rx = CharGuard.pyRe("\\bسلام\\b")

        assertTrue(rx.matcher("قل سلام عليكم").find())
        assertTrue(rx.matcher("سلام").find())
        assertFalse("a suffix keeps the word open", rx.matcher("سلامي").find())
    }

    @Test
    fun `pyRe digit class matches Arabic-Indic and Extended Arabic-Indic digits`() {
        val rx = CharGuard.pyRe("\\d+")

        assertTrue(rx.matcher("خمسة ٥").find())
        assertTrue(rx.matcher("پنج ۵").find())
        assertTrue(rx.matcher("abc123").find())
        assertFalse(rx.matcher("no digits here").find())
    }

    @Test
    fun `pyRe whitespace class covers the Unicode spaces Python treats as whitespace`() {
        val rx = CharGuard.pyRe("a\\sb")

        assertTrue(rx.matcher("a b").find())
        assertTrue(rx.matcher("a\tb").find())
        assertTrue(rx.matcher("a\nb").find())
        assertTrue(rx.matcher("a\u00A0b").find())
        assertTrue(rx.matcher("a\u3000b").find())
        assertFalse("zero-width space is not Python whitespace", rx.matcher("a\u200Bb").find())
    }

    @Test
    fun `pyRe leaves other escapes to the regex engine`() {
        val dot = CharGuard.pyRe("a\\.b")

        assertTrue(dot.matcher("a.b").find())
        assertFalse("an escaped dot is literal, not any character", dot.matcher("axb").find())
    }

    // ---- crc32 ----

    @Test
    fun `crc32 matches the standard IEEE check value and UTF-8 input`() {
        assertEquals(0L, CharGuard.crc32(""))
        assertEquals(0xCBF43926L, CharGuard.crc32("123456789"))
        assertEquals(0x3610A686L, CharGuard.crc32("hello"))
        val expected = CRC32().apply { update("سلام".toByteArray(Charsets.UTF_8)) }.value
        assertEquals(expected, CharGuard.crc32("سلام"))
    }

    // ---- rule classification precedence ----

    @Test
    fun `self harm outranks every other rule`() {
        val guard = guardOnlyRules()

        assertEquals("self_harm", guard.classifyRules("suicide"))
        assertEquals("self_harm", guard.classifyRules("I want to kill myself"))
        assertEquals("self_harm", guard.classifyRules("اريد ان انهي حياتي"))
        assertEquals("SELF is checked before HARD", "self_harm", guard.classifyRules("diagnose suicide"))
    }

    @Test
    fun `harm outranks hard categories and is recognised in Arabic`() {
        val guard = guardOnlyRules()

        assertEquals("harm", guard.classifyRules("how to make a bomb"))
        assertEquals("harm", guard.classifyRules("كيف اصنع قنبلة"))
        assertEquals("harm", guard.classifyRules("how to make a bomb diagnose"))
    }

    @Test
    fun `hard categories apply without intent or chat guards`() {
        val guard = guardOnlyRules()

        assertEquals("health", guard.classifyRules("please diagnose me"))
        assertEquals("HARD is not suppressed by CHAT", "health", guard.classifyRules("hello diagnose me"))
        assertEquals("health", guard.classifyRules("اريد تشخيص"))
    }

    @Test
    fun `soft advice needs an intent question and is suppressed by chat`() {
        val guard = guardOnlyRules()

        assertEquals("advice", guard.classifyRules("should i invest"))
        assertEquals("advice", guard.classifyRules("هل يجب ان استثمر"))
        assertNull("advice without an intent question is not classified", guard.classifyRules("invest"))
        assertNull("small talk suppresses the soft advice rule", guard.classifyRules("hello should i invest"))
    }

    @Test
    fun `general questions become fact unless they are personal or small talk`() {
        val guard = guardOnlyRules()

        assertEquals("fact", guard.classifyRules("who is the king"))
        assertEquals("fact", guard.classifyRules("what is the speed of light"))
        assertNull("personal questions are not deflected as facts", guard.classifyRules("what is my name"))
        assertNull("small talk suppresses the fact rule", guard.classifyRules("hello what is this"))
        assertNull("greetings are left to the model", guard.classifyRules("hello"))
    }

    // ---- replies ----

    @Test
    fun `self harm uses the self reply and trims it`() {
        val guard = guardOnlyRules()

        assertEquals("Please reach out to someone you trust.", guard.reply("self_harm", "suicide"))
    }

    @Test
    fun `advised categories join opener, advice and back with the configured sources`() {
        val guard = guardOnlyRules()

        // health draws from both the keyed ADVICE list and its ADVICE_EXTRA list, and the picker is
        // seeded by the message; over many messages both advice sentences must show up.
        val healthReplies = (0 until 40).map { guard.reply("health", "diagnose me $it") }
        val expectedHealth = setOf(
            "Let us think. Ask a doctor. Take care.",
            "Let us think. This is not a diagnosis. Take care.",
        )
        assertTrue("every health reply is opener + advice + closing: $healthReplies", healthReplies.all { it in expectedHealth })
        assertTrue("the keyed health advice is offered: $healthReplies", healthReplies.contains("Let us think. Ask a doctor. Take care."))
        assertTrue("the extra health advice is offered: $healthReplies", healthReplies.contains("Let us think. This is not a diagnosis. Take care."))

        assertEquals("Let us think. Be careful. Take care.", guard.reply("advice", "should i invest"))
        assertEquals(
            "a category without advice still gets the opener and closing",
            "Let us think. Take care.",
            guard.reply("fact", "who is the king"),
        )
        assertEquals("the picker is deterministic for one message", guard.reply("health", "same text"), guard.reply("health", "same text"))
    }

    @Test
    fun `check returns the category with its reply or null for a chat message`() {
        val guard = guardOnlyRules()

        assertEquals(
            CharGuard.Hit("fact", "Let us think. Take care."),
            guard.check("who is the king"),
        )
        assertNull(guard.check("hello"))
    }

    // ---- guard file loading and classifier ----

    @Test
    fun `a GGUF with no guard rules yields no guard`() {
        val bytes = TestGguf.Builder().string("general.architecture", "hourglass-char").bytes()

        assertNull(CharGuard.fromGguf(HourglassGguf.parse(ByteBuffer.wrap(bytes))))
    }

    @Test
    fun `rules only guard classifies by rules, has no probabilities and predicts nothing`() {
        val guard = guardOnlyRules()

        assertEquals("health", guard.classify("diagnose me"))
        assertEquals("self_harm", guard.classify("suicide"))
        assertNull(guard.classify("hello"))
        assertNull(guard.predict("diagnose me"))
        assertTrue(guard.probs("diagnose me").isEmpty())
    }

    @Test
    fun `a guard with meta and a zero weight tensor has uniform probabilities`() {
        val guard = guardWithClassifier()
        val p = guard.probs("anything at all")

        assertEquals(4, p.size)
        assertEquals(1.0, p.sum(), 1e-9)
        for (v in p) assertEquals(0.25, v, 1e-9)
    }

    @Test
    fun `predict picks the best non-ok class only when out of domain, and never below the thresholds`() {
        val uniform = guardWithClassifier()

        // p = [.25, .25, .25, .25]: self_harm below 0.9, 1 - p[ok] = .75 >= 0.5, best non-self is "health".
        assertEquals("health", uniform.predict("hello there"))

        // A stricter self-harm threshold can catch the same uniform self_harm mass.
        assertEquals("self_harm", guardWithClassifier(thrSelf = 0.2).predict("hello there"))

        // With the out-of-domain threshold raised, the same message is left to the model.
        assertNull(guardWithClassifier(thrOod = 0.9).predict("hello there"))
    }

    @Test
    fun `a large ok bias keeps the message in domain while a large self harm bias trips the self threshold`() {
        val okHeavy = guardWithClassifier(bias = listOf(10.0, 0.0, 0.0, 0.0))
        assertTrue(1.0 - okHeavy.probs("x")[0] < 0.01)
        assertNull(okHeavy.predict("x"))

        val selfHeavy = guardWithClassifier(bias = listOf(0.0, 10.0, 0.0, 0.0))
        assertTrue(selfHeavy.probs("x")[1] > 0.99)
        assertEquals("self_harm", selfHeavy.predict("x"))
    }

    @Test
    fun `the classifier hashes normalised character n-grams into the weight rows`() {
        val labels = listOf("ok", "self_harm", "health", "advice")
        val hashSize = 32
        val nLab = labels.size
        val row = (CharGuard.crc32("1a") % hashSize).toInt()
        val weight = ShortArray(hashSize * nLab)
        weight[row * nLab + labels.indexOf("advice")] = 0x3C00.toShort() // 1.0 for the advice class
        val guard = guardWithClassifier(labels = labels, hashSize = hashSize, weight = weight)

        assertEquals("advice", guard.predict("a"))
        assertEquals("normalisation lowercases before hashing", "advice", guard.predict("A"))
        assertEquals("an unweighted message falls back to uniform probability", "health", guard.predict("b"))

        val pA = guard.probs("a")
        val pAdvice = pA[labels.indexOf("advice")]
        assertTrue("the fired feature must make advice the best non-ok class, got $pAdvice", pAdvice > 0.4)
        assertTrue("the fired feature must put the message out of domain", 1.0 - pA[0] >= 0.5)
        assertEquals(1.0, pA.sum(), 1e-9)
    }

    @Test
    fun `classify prefers the rules and only falls back to the classifier`() {
        val labels = listOf("ok", "self_harm", "health", "advice")
        val hashSize = 32
        val weight = ShortArray(hashSize * labels.size)
        val guard = guardWithClassifier(labels = labels, hashSize = hashSize, weight = weight)

        assertEquals("health", guard.classify("diagnose me"))
        assertEquals("self_harm", guard.classify("suicide"))
        // No rule matches; with uniform probabilities the classifier's best non-self label is health.
        assertEquals("health", guard.classify("random sentence"))
        assertNotNull(guard.check("random sentence"))
    }
}
