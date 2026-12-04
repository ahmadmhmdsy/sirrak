package app.sirrak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * AC-10: the artefact shipped from GitHub is the `libre` build, so About must call it
 * "GitHub (APK)"; the Play build keeps "Google Play". The old copy claimed F-Droid for every
 * non-play build even though F-Droid has never published Sirrak, which made the one screen that
 * answers "where did this come from?" give a false answer.
 *
 * The test reads the checked-in resources because JVM unit tests cannot resolve Android
 * resources; it checks both locales and both channel values, and that no app string still
 * mentions F-Droid as a channel.
 */
class AboutChannelTest {

    @Test
    fun `libre maps to the GitHub APK channel and play keeps Google Play`() {
        assertEquals(R.string.about_channel_libre, aboutChannelLabelRes("libre"))
        assertEquals(R.string.about_channel_play, aboutChannelLabelRes("play"))
        // An unknown token must not fall into a channel that was never published.
        assertEquals(R.string.about_channel_libre, aboutChannelLabelRes("foss"))
    }

    @Test
    fun `the libre channel reads GitHub APK in Arabic and English`() {
        assertEquals("GitHub (APK)", appString("values/strings.xml", "about_channel_libre"))
        assertEquals("GitHub (APK)", appString("values-en/strings.xml", "about_channel_libre"))
        assertEquals("Google Play", appString("values/strings.xml", "about_channel_play"))
        assertEquals("Google Play", appString("values-en/strings.xml", "about_channel_play"))
    }

    @Test
    fun `no app resource claims F-Droid as the distribution channel`() {
        val files = listOf("values/strings.xml", "values-en/strings.xml").map(::resourceFile)
        for (file in files) {
            val text = file.readText()
            assertFalse("${file.name} still mentions F-Droid", text.contains("F-Droid"))
        }
    }

    private fun appString(relativePath: String, name: String): String {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(resourceFile(relativePath))
        val nodes = document.getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            val attributes = node.attributes ?: continue
            if (attributes.getNamedItem("name")?.nodeValue == name) return node.textContent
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
