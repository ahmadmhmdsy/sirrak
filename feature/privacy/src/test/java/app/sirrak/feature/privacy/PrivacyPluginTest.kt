package app.sirrak.feature.privacy

import app.sirrak.core.privacy.AiReport
import app.sirrak.core.privacy.AiReportQueue
import app.sirrak.core.privacy.AiReportStore
import app.sirrak.core.privacy.InMemoryOfflineModeStore
import app.sirrak.core.privacy.NetworkAudit
import app.sirrak.core.privacy.NetworkAuditStore
import app.sirrak.core.privacy.NetworkCall
import app.sirrak.core.privacy.OfflineModeStore
import app.sirrak.core.runtime.AppConfig
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.PageIds
import app.sirrak.core.runtime.PrivacyConfig
import app.sirrak.core.runtime.Slots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The privacy plugin's composition contract: the host services it requires, the Settings door and
 * page it contributes, and the per-answer report action it provides into the chat slot. The door
 * summary and the screens are Compose content, so this test pins the registrations and the door's
 * navigation instead of rendering them.
 */
class PrivacyPluginTest {

    private class MemoryReports : AiReportStore {
        var saved: List<AiReport> = emptyList()
        override fun reports(): List<AiReport> = saved
        override fun save(reports: List<AiReport>) {
            saved = reports
        }
    }

    private class MemoryAudit : NetworkAuditStore {
        var saved: List<NetworkCall> = emptyList()
        override fun events(): List<NetworkCall> = saved
        override fun save(events: List<NetworkCall>) {
            saved = events
        }
    }

    private class Fixture(
        val config: PrivacyConfig = PrivacyConfig(
            policyUrl = "https://example.org/privacy",
            securityUrl = "https://example.org/security",
        ),
    ) {
        val offline = InMemoryOfflineModeStore()
        val auditStore = MemoryAudit()
        val reportStore = MemoryReports()
        val audit = NetworkAudit(auditStore)
        val reports = AiReportQueue(reportStore)
        val navigator = AppNavigator(initial = "settings")
        val context = AppContext(AppConfig()).apply {
            provideService(OfflineModeStore::class.java, offline)
            provideService(NetworkAudit::class.java, audit)
            provideService(AiReportQueue::class.java, reports)
            provideService(PrivacyConfig::class.java, this@Fixture.config)
            provideService(AppNavigator::class.java, navigator)
        }
    }

    @Test
    fun `the plugin requires exactly the stores and services its section reads`() {
        val plugin = PrivacyPlugin()

        assertEquals("privacy", plugin.id)
        assertEquals(
            listOf(
                OfflineModeStore::class.java,
                NetworkAudit::class.java,
                AiReportQueue::class.java,
                PrivacyConfig::class.java,
                AppNavigator::class.java,
            ),
            plugin.requires,
        )
    }

    @Test
    fun `install contributes the privacy door, its page and the answer report slot`() {
        val fixture = Fixture()

        val order = fixture.context.install(listOf(PrivacyPlugin()))

        assertEquals(listOf("privacy"), order)
        val doors = fixture.context.settingsDoors.all()
        assertEquals(1, doors.size)
        val door = doors.single()
        assertEquals("privacy", door.id)
        assertEquals(R.string.privacy_section_title, door.labelRes)
        assertEquals(10, door.order)
        assertNull("the privacy door pushes a page instead of expanding in place", door.expandedContent)
        val page = fixture.context.pages.find(PageIds.SETTINGS_PRIVACY)
        assertTrue("the privacy page must be contributed", page != null)
        assertEquals(R.string.privacy_section_title, page!!.labelRes)
        assertEquals(1, fixture.context.slots.listContent(Slots.ChatAnswerActions).size)
        assertTrue("privacy contributes no bottom destination", fixture.context.destinations.all().isEmpty())
    }

    @Test
    fun `tapping the privacy door pushes its page and back returns to the settings root`() {
        val fixture = Fixture()
        fixture.context.install(listOf(PrivacyPlugin()))

        fixture.context.settingsDoors.all().single().onClick()

        assertEquals(PageIds.SETTINGS_PRIVACY, fixture.navigator.currentPage?.id)
        assertTrue(fixture.navigator.back())
        assertNull(fixture.navigator.currentPage)
    }

    @Test
    fun `install composes with the default config that has no policy links and no endpoints`() {
        val fixture = Fixture(PrivacyConfig())
        fixture.context.install(listOf(PrivacyPlugin(appLabel = "Sirrak Test", modelLabel = { "test-model" })))

        // Whether a blank link renders as "not published" is a screen concern; the plugin must still
        // contribute its door, page and answer action with the shipped defaults.
        assertEquals(1, fixture.context.settingsDoors.all().size)
        assertEquals(PageIds.SETTINGS_PRIVACY, fixture.context.pages.all().single().id)
        assertEquals(1, fixture.context.slots.listContent(Slots.ChatAnswerActions).size)
    }

    @Test
    fun `closing the context removes the page, door and slot registration`() {
        val fixture = Fixture()
        fixture.context.install(listOf(PrivacyPlugin()))

        fixture.context.close()

        assertTrue(fixture.context.settingsDoors.all().isEmpty())
        assertNull(fixture.context.pages.find(PageIds.SETTINGS_PRIVACY))
        assertTrue(fixture.context.slots.listContent(Slots.ChatAnswerActions).isEmpty())
    }

    @Test
    fun `the plugin never provides a service of its own`() {
        val fixture = Fixture()
        val before = listOf(OfflineModeStore::class.java, NetworkAudit::class.java, AiReportQueue::class.java, PrivacyConfig::class.java, AppNavigator::class.java)

        fixture.context.install(listOf(PrivacyPlugin()))

        assertTrue(before.all { fixture.context.hasService(it) })
        assertTrue(!fixture.context.hasService(PrivacyPlugin::class.java))
    }
}
