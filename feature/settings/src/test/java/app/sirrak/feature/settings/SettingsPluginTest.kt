package app.sirrak.feature.settings

import app.sirrak.core.design.FontScales
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.AppLanguage
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.NavIcon
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.SettingsService
import app.sirrak.core.runtime.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The settings plugin's composition contract: it owns the Settings destination, contributes the
 * appearance door and page, and requires only the settings service and the navigator. The root
 * screen, door summaries and appearance body are Compose content; this pins the registrations and
 * the appearance door's navigation so a wiring regression fails here, not on a phone.
 */
class SettingsPluginTest {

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
        }
    }

    @Test
    fun `the plugin needs only the settings service and the navigator`() {
        val plugin = SettingsPlugin()

        assertEquals("settings", plugin.id)
        assertEquals(
            listOf(SettingsService::class.java, AppNavigator::class.java),
            plugin.requires,
        )
    }

    @Test
    fun `install contributes the settings destination as the twentieth slot`() {
        val fixture = Fixture()

        val order = fixture.context.install(listOf(SettingsPlugin()))

        assertEquals(listOf("settings"), order)
        val destinations = fixture.context.destinations.all()
        assertEquals(1, destinations.size)
        val destination = destinations.single()
        assertEquals("settings", destination.id)
        assertEquals(R.string.nav_settings, destination.labelRes)
        assertEquals(NavIcon.SETTINGS, destination.icon)
        assertEquals(20, destination.order)
        assertNotNull("the destination must render the settings screen", destination.content)
    }

    @Test
    fun `doors are ordered appearance then language and the appearance page is contributed`() {
        val fixture = Fixture()
        fixture.context.install(listOf(SettingsPlugin()))

        val doors = fixture.context.settingsDoors.all()
        assertEquals(listOf("appearance", "language"), doors.map { it.id })
        val appearance = doors.first()
        assertEquals(R.string.settings_appearance, appearance.labelRes)
        assertEquals(0, appearance.order)
        assertNull("the appearance door pushes a page", appearance.expandedContent)
        val language = doors.last()
        assertEquals(R.string.settings_language, language.labelRes)
        assertEquals(5, language.order)
        assertNull("the language door pushes a page (V-11), it no longer expands in place", language.expandedContent)
        val appearancePage = fixture.context.pages.find(PageIds.SETTINGS_APPEARANCE)
        assertNotNull("the appearance page must be contributed", appearancePage)
        assertEquals(R.string.settings_appearance, appearancePage!!.labelRes)
        val languagePage = fixture.context.pages.find(PageIds.SETTINGS_LANGUAGE)
        assertNotNull("the language page must be contributed (V-11)", languagePage)
        assertEquals(R.string.settings_language, languagePage!!.labelRes)
        assertEquals(
            listOf(PageIds.SETTINGS_APPEARANCE, PageIds.SETTINGS_LANGUAGE),
            fixture.context.pages.all().map { it.id },
        )
    }

    @Test
    fun `tapping the appearance door pushes its page and back returns to the root`() {
        val fixture = Fixture()
        fixture.context.install(listOf(SettingsPlugin()))

        fixture.context.settingsDoors.all().first { it.id == "appearance" }.onClick()

        assertEquals(PageIds.SETTINGS_APPEARANCE, fixture.navigator.currentPage?.id)
        assertTrue(fixture.navigator.back())
        assertNull(fixture.navigator.currentPage)
    }

    @Test
    fun `tapping the language door opens its page and back returns to the root`() {
        val fixture = Fixture()
        fixture.context.install(listOf(SettingsPlugin()))

        fixture.context.settingsDoors.all().first { it.id == "language" }.onClick()

        assertEquals(PageIds.SETTINGS_LANGUAGE, fixture.navigator.currentPage?.id)
        assertTrue(fixture.navigator.back())
        assertNull(fixture.navigator.currentPage)
    }

    @Test
    fun `closing the context removes the destination, both pages and the doors`() {
        val fixture = Fixture()
        fixture.context.install(listOf(SettingsPlugin()))

        fixture.context.close()

        assertTrue(fixture.context.destinations.all().isEmpty())
        assertNull(fixture.context.pages.find(PageIds.SETTINGS_APPEARANCE))
        assertNull(fixture.context.pages.find(PageIds.SETTINGS_LANGUAGE))
        assertTrue(fixture.context.settingsDoors.all().isEmpty())
    }

    @Test
    fun `the plugin provides no service of its own`() {
        val fixture = Fixture()
        fixture.context.install(listOf(SettingsPlugin()))

        assertTrue(fixture.context.hasService(SettingsService::class.java))
        assertTrue(fixture.context.hasService(AppNavigator::class.java))
        assertTrue(!fixture.context.hasService(SettingsPlugin::class.java))
    }
}
