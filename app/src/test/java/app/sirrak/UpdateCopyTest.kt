package app.sirrak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * V-13 / I-13: the Updates door used to read just "Off" / «متوقف», leaving the reader to guess what
 * was off, and the audit record I-13 asked whether the copy still claimed the notification
 * permission is asked once. The copy no longer mentions the permission at all — the description
 * states the 12-hour cadence and the live code asks on every enable while the permission is not
 * granted — so this guard pins both facts: the off state now names the setting, and no update
 * string carries the one-time permission claim again.
 */
class UpdateCopyTest {

    @Test
    fun `the updates door names what is off in both languages`() {
        assertEquals("التحقق التلقائي متوقف", appString("values/strings.xml", "update_door_off"))
        assertEquals("Automatic checks off", appString("values-en/strings.xml", "update_door_off"))
        // The bare word alone was the defect: the summary is a sentence about the setting.
        assertEquals("التحقق التلقائي", appString("values/strings.xml", "update_check_label"))
        assertEquals("Automatic check", appString("values-en/strings.xml", "update_check_label"))
    }

    @Test
    fun `the update description states the 12 hour cadence and no one-time permission claim`() {
        val arabic = appString("values/strings.xml", "update_check_description")
        val english = appString("values-en/strings.xml", "update_check_description")

        assertTrue("Arabic description must keep the 12-hour cadence", arabic.contains("12 ساعة"))
        assertTrue("English description must keep the 12-hour cadence", english.contains("12 hours"))
        assertTrue("Arabic description must still say no data about you is sent", arabic.contains("لا يرسل أي بيانات عنك"))
        assertTrue("English description must still say no data about you is sent", english.contains("no data about you"))
    }

    @Test
    fun `no update string claims the notification permission is asked once`() {
        val files = listOf("values/strings.xml", "values-en/strings.xml").map(::resourceFile)
        val banned = listOf(
            "permission", "Permission", "only once", "asks once", "asked once", "just once",
            "إذن", "إذنًا", "صلاحية", "الأذونات", "مرة واحدة", "مرة فقط",
        )
        for (file in files) {
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = document.getElementsByTagName("string")
            for (index in 0 until nodes.length) {
                val node = nodes.item(index)
                val name = node.attributes?.getNamedItem("name")?.nodeValue ?: continue
                if (!name.startsWith("update_")) continue
                val text = node.textContent
                for (phrase in banned) {
                    assertFalse(
                        "$name in ${file.parentFile?.name}/${file.name} must not claim a one-time permission: found '$phrase'",
                        text.contains(phrase),
                    )
                }
            }
        }
    }

    @Test
    fun `the updates strings still exist in both locales`() {
        val names = listOf(
            "update_door_off", "update_door_checking", "update_door_available",
            "update_door_current", "update_door_failed", "update_door_not_checked",
            "update_check_label", "update_check_description", "update_check_now",
            "update_notifications_blocked", "update_notification_title", "update_notification_text",
        )
        for (name in names) {
            assertTrue("missing $name in Arabic", appString("values/strings.xml", name).isNotBlank())
            assertTrue("missing $name in English", appString("values-en/strings.xml", name).isNotBlank())
        }
    }

    private fun appString(relativePath: String, name: String): String {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(resourceFile(relativePath))
        val nodes = document.getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            if (node.attributes?.getNamedItem("name")?.nodeValue == name) return node.textContent
        }
        throw AssertionError("no string '$name' in $relativePath")
    }

    private fun resourceFile(relativePath: String): File {
        val candidates = listOf(
            File("src/main/res/$relativePath"),
            File("app/src/main/res/$relativePath"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assertTrue(
            "could not locate app resource $relativePath from ${File(".").absolutePath}",
            file != null,
        )
        return file!!
    }
}
