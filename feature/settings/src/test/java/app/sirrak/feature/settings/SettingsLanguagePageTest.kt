package app.sirrak.feature.settings

import app.sirrak.core.design.FontScales
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.AppLanguage
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.SettingsService
import app.sirrak.core.runtime.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * V-11: the language door used to unfold inside the doors card, under the other five doors, while
 * every other door pushed its own page. The door now pushes [PageIds.SETTINGS_LANGUAGE] and the
 * page body is [LanguageSection]. No Compose test host exists in this module, so the tests pin the
 * registration and navigation contract and read the checked-in copy for both locales.
 */
class SettingsLanguagePageTest {

    private class FakeSettings : SettingsService {
        override val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
        override val themePackId = MutableStateFlow("")
        override val fontScaleId = MutableStateFlow(FontScales.DEFAULT_ID)
        override val language = MutableStateFlow(AppLanguage.ARABIC)
        override val systemPrompt = MutableStateFlow<String?>(null)
        override val modelAdvanced = MutableStateFlow(false)
        override fun setThemeMode(mode: ThemeMode) {
            themeMode.value = mode
        }

        override fun setThemePack(packId: String) {
            themePackId.value = packId
        }

        override fun setFontScale(scaleId: String) {
            fontScaleId.value = scaleId
        }

        override fun setLanguage(language: AppLanguage) {
            this.language.value = language
        }

        override fun setSystemPrompt(prompt: String?) {
            systemPrompt.value = prompt
        }

        override fun setModelAdvanced(enabled: Boolean) {
            modelAdvanced.value = enabled
        }
    }

    private class Fixture {
        val settings = FakeSettings()
        val navigator = AppNavigator(initial = "chat")
        val context = AppContext(AppConfig()).apply {
            provideService(SettingsService::class.java, settings)
            provideService(AppNavigator::class.java, navigator)
            install(listOf(SettingsPlugin()))
        }
    }

    @Test
    fun `the language page id is a stable settings route of its own`() {
        assertEquals("settings.language", PageIds.SETTINGS_LANGUAGE)
        val all = listOf(
            PageIds.SETTINGS_APPEARANCE,
            PageIds.SETTINGS_PRIVACY,
            PageIds.SETTINGS_VOICE,
            PageIds.SETTINGS_TOOLS,
            PageIds.SETTINGS_ADVANCED,
            PageIds.SETTINGS_UPDATES,
            PageIds.SETTINGS_ABOUT,
            PageIds.SETTINGS_DIAGNOSTICS,
            PageIds.SETTINGS_BACKUP,
        )
        assertFalse("the language page id must not collide", PageIds.SETTINGS_LANGUAGE in all)
    }

    @Test
    fun `the language door pushes its page instead of expanding in place`() {
        val fixture = Fixture()
        val language = fixture.context.settingsDoors.all().first { it.id == "language" }

        assertNull("the language door no longer expands under the other doors", language.expandedContent)

        language.onClick()

        assertEquals(PageIds.SETTINGS_LANGUAGE, fixture.navigator.currentPage?.id)
        val page = fixture.context.pages.find(PageIds.SETTINGS_LANGUAGE)
        assertNotNull("the language page must be contributed", page)
        assertEquals(R.string.settings_language, page!!.labelRes)
    }

    @Test
    fun `the language page backs out to the settings root below the appearance page`() {
        val fixture = Fixture()
        val doors = fixture.context.settingsDoors.all()
        val appearance = doors.first { it.id == "appearance" }
        val language = doors.first { it.id == "language" }

        appearance.onClick()
        language.onClick()
        assertEquals(PageIds.SETTINGS_LANGUAGE, fixture.navigator.currentPage?.id)

        assertTrue(fixture.navigator.back())
        assertEquals(PageIds.SETTINGS_APPEARANCE, fixture.navigator.currentPage?.id)
        assertTrue(fixture.navigator.back())
        assertNull("the root is the empty stack", fixture.navigator.currentPage)
    }

    @Test
    fun `both settings pages are contributed`() {
        val fixture = Fixture()

        val ids = fixture.context.pages.all().map { it.id }
        assertEquals(
            listOf(PageIds.SETTINGS_APPEARANCE, PageIds.SETTINGS_LANGUAGE),
            ids,
        )
    }

    @Test
    fun `the language page labels its two choices in Arabic and English`() {
        assertEquals("لغة التطبيق", resString("values/strings.xml", "settings_app_language"))
        assertEquals("App language", resString("values-en/strings.xml", "settings_app_language"))
        assertEquals("اللغة", resString("values/strings.xml", "settings_language"))
        assertEquals("Language", resString("values-en/strings.xml", "settings_language"))
        assertEquals("لغة الرد", resString("values/strings.xml", "settings_response_language"))
        assertEquals("Answer language", resString("values-en/strings.xml", "settings_response_language"))
        assertEquals("تلقائي", resString("values/strings.xml", "response_language_auto"))
        assertEquals("Automatic", resString("values-en/strings.xml", "response_language_auto"))
    }

    private fun resString(relativePath: String, name: String): String {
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
            File("feature/settings/src/main/res/$relativePath"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assertTrue(
            "could not locate settings resource $relativePath from ${File(".").absolutePath}",
            file != null,
        )
        return file!!
    }
}
