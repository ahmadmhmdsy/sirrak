package app.sirrak.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * V-09 and V-10 in the chat surface.
 *
 * V-09: a stopped answer used to offer «متابعة» and «إعادة المحاولة» at the same weight with nothing
 * saying what differed; the labels now state the choice — keep the partial answer, or start the
 * turn again — while the truncated-answer block keeps the plain «متابعة»/Continue for resuming.
 * V-10: generation speed used to be printed twice, in the stats line and again beside the context
 * meter. The meter now carries the budget only; the stats line (or the wait line while writing) is
 * the one place speed appears.
 *
 * JVM tests cannot render Compose, so the copy is read from the checked-in resources and the
 * wiring from ChatScreen.kt/ChatMeter.kt.
 */
class ChatV09V10CopyTest {

    @Test
    fun `v09 the stopped answer names continue-answer and start-over in both languages`() {
        assertEquals("أكمل الإجابة", chatString("values/strings.xml", "action_continue_answer"))
        assertEquals("Continue answer", chatString("values-en/strings.xml", "action_continue_answer"))
        assertEquals("ابدأ من جديد", chatString("values/strings.xml", "action_start_over"))
        assertEquals("Start over", chatString("values-en/strings.xml", "action_start_over"))
        // The shared Continue label is still the truncated-answer action and is not reworded.
        assertEquals("متابعة", chatString("values/strings.xml", "action_continue"))
        assertEquals("Continue", chatString("values-en/strings.xml", "action_continue"))
        assertEquals("إعادة المحاولة", chatString("values/strings.xml", "action_retry"))
        assertEquals("Try again", chatString("values-en/strings.xml", "action_retry"))
    }

    @Test
    fun `v09 the stopped block uses the new pair and the truncated block keeps plain continue`() {
        val screen = chatSource("ChatScreen.kt")
        val stopped = screen.indexOf("if (item.stopped)")
        val failed = screen.indexOf("if (item.failed)")
        assertTrue("the stopped block must exist", stopped >= 0 && failed > stopped)
        val stoppedBlock = screen.substring(stopped, failed)
        assertTrue(stoppedBlock.contains("R.string.action_continue_answer"))
        assertTrue(stoppedBlock.contains("R.string.action_start_over"))
        assertFalse(stoppedBlock.contains("R.string.action_continue)"))
        assertFalse(stoppedBlock.contains("R.string.action_retry"))

        // The truncated block above it keeps the original Continue action (one occurrence left).
        val truncated = screen.indexOf("item.truncated")
        assertTrue(truncated >= 0 && truncated < stopped)
        val truncatedBlock = screen.substring(truncated, stopped)
        assertTrue(truncatedBlock.contains("R.string.action_continue)"))
        assertFalse(truncatedBlock.contains("R.string.action_start_over"))
        val plainContinueUses = Regex("R\\.string\\.action_continue(?!_)").findAll(screen).count()
        assertEquals("plain Continue is only the truncated-answer action now", 1, plainContinueUses)
    }

    @Test
    fun `v10 the chat resources have no meter speed string and keep one speed source`() {
        val ar = chatResourceFile("values/strings.xml").readText()
        val en = chatResourceFile("values-en/strings.xml").readText()
        assertFalse("Arabic still carries meter_speed", ar.contains("name=\"meter_speed\""))
        assertFalse("English still carries meter_speed", en.contains("name=\"meter_speed\""))
        // The one remaining speed copy is the stats line's own resources.
        for (name in listOf("wait_speed", "attempt_measured", "attempt_measured_prefill")) {
            assertTrue("missing Arabic " + name, chatString("values/strings.xml", name).isNotBlank())
            assertTrue("missing English " + name, chatString("values-en/strings.xml", name).isNotBlank())
        }
    }

    @Test
    fun `v10 the meter takes no speed and the screen passes none`() {
        val meter = chatSource("ChatMeter.kt")
        assertFalse("the meter must not format speed", meter.contains("meter_speed"))
        assertFalse("PromptMeter must not accept a speed parameter", Regex("fun PromptMeter\\([^)]*speed").containsMatchIn(meter))
        assertTrue("the meter still renders the budget", meter.contains("R.string.meter_tokens"))

        val screen = chatSource("ChatScreen.kt")
        assertFalse("the chat surface must not reference the removed meter_speed", screen.contains("meter_speed"))
        val call = screen.indexOf("PromptMeter(")
        assertTrue("PromptMeter must be called from the chat screen", call >= 0)
        val callEnd = screen.indexOf(")", screen.indexOf("modifier = Modifier.padding(bottom = 6.dp)", call))
        assertTrue(callEnd > call)
        assertFalse("the meter call must not pass speed", screen.substring(call, callEnd).contains("speed"))
        assertTrue("speed stays in the wait line", screen.contains("R.string.wait_speed"))
        assertTrue("speed stays in the stats line", screen.contains("AttemptStatsLine("))
    }

    private fun chatSource(name: String): String {
        val candidates = listOf(
            File("src/main/java/app/sirrak/feature/chat/$name"),
            File("feature/chat/src/main/java/app/sirrak/feature/chat/$name"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assertTrue("could not locate chat source $name from ${File(".").absolutePath}", file != null)
        return file!!.readText()
    }

    private fun chatString(relativePath: String, name: String): String {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(chatResourceFile(relativePath))
        val nodes = document.getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            if (node.attributes?.getNamedItem("name")?.nodeValue == name) {
                return node.textContent.replace("\\'", "'")
            }
        }
        throw AssertionError("no string '$name' in $relativePath")
    }

    private fun chatResourceFile(relativePath: String): File {
        val candidates = listOf(
            File("src/main/res/$relativePath"),
            File("feature/chat/src/main/res/$relativePath"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assertTrue("could not locate chat resource $relativePath from ${File(".").absolutePath}", file != null)
        return file!!
    }
}
