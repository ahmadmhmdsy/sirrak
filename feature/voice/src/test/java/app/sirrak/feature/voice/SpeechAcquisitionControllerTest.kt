package app.sirrak.feature.voice

import app.sirrak.core.speech.SpeechArchiveInspection
import app.sirrak.core.speech.SpeechDownloadPlan
import app.sirrak.core.speech.SpeechInstallOutcome
import app.sirrak.core.speech.SpeechInstallState
import app.sirrak.core.speech.SpeechModel
import app.sirrak.core.speech.SpeechModelInstaller
import app.sirrak.core.speech.SpeechModelSourceHost
import app.sirrak.core.speech.SpeechModelVariant
import app.sirrak.core.speech.SpeechReasons
import app.sirrak.core.speech.SpeechRemoteFile
import app.sirrak.core.speech.SpeechRepo
import app.sirrak.core.speech.SpeechRepoListing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechAcquisitionControllerTest {

    private fun model() = SpeechModel(
        id = "tiny.en-int8",
        displayName = "Tiny.en int8",
        engineId = "sherpa-whisper",
        encoderPath = "/models/tiny.en-int8/encoder.onnx",
        decoderPath = "/models/tiny.en-int8/decoder.onnx",
        tokensPath = "/models/tiny.en-int8/tokens.txt",
        sizeBytes = 1_000,
    )

    private fun variant(
        id: String = "tiny.en-int8",
        precision: String? = "int8",
        rejection: String? = null,
    ): SpeechModelVariant = SpeechModelVariant(
        id = id,
        baseName = "tiny.en",
        precision = precision,
        files = listOf(
            SpeechRemoteFile("tiny.en-encoder.int8.onnx", 1),
            SpeechRemoteFile("tiny.en-decoder.int8.onnx", 2),
            SpeechRemoteFile("tiny.en-tokens.txt", 3),
        ),
        totalBytes = 6,
        rejection = rejection,
    )

    private fun repoFiles(precisions: List<String?>): List<SpeechRemoteFile> = buildList {
        precisions.forEach { precision ->
            val suffix = precision?.let { "." + it } ?: ""
            add(SpeechRemoteFile("tiny.en-encoder$suffix.onnx", 10))
            add(SpeechRemoteFile("tiny.en-decoder$suffix.onnx", 20))
        }
        add(SpeechRemoteFile("tiny.en-tokens.txt", 30))
    }

    private class FakeHost(
        var listing: SpeechRepoListing = SpeechRepoListing.Rejected(SpeechReasons.SOURCE_NETWORK_FAILED),
        var inspection: SpeechArchiveInspection = SpeechArchiveInspection.Rejected(
            SpeechReasons.SOURCE_ARCHIVE_INVALID,
        ),
    ) : SpeechModelSourceHost {
        val repoCalls = mutableListOf<SpeechRepo>()
        val archiveCalls = mutableListOf<Pair<String, String>>()

        override suspend fun listRepository(repo: SpeechRepo): SpeechRepoListing {
            repoCalls += repo
            return listing
        }

        override suspend fun inspectArchive(url: String, fileName: String): SpeechArchiveInspection {
            archiveCalls += url to fileName
            return inspection
        }
    }

    private class FakeInstaller(
        var outcome: SpeechInstallOutcome = SpeechInstallOutcome.Installed(
            SpeechModel("m", "M", "e", "/e", "/d", "/t", 1),
        ),
    ) : SpeechModelInstaller {
        private val mutableState = MutableStateFlow<SpeechInstallState>(SpeechInstallState.Idle)
        override val state: StateFlow<SpeechInstallState> = mutableState

        var installedPlan: SpeechDownloadPlan? = null
        var cancels = 0

        fun publish(progress: SpeechInstallState) {
            mutableState.value = progress
        }

        override suspend fun install(plan: SpeechDownloadPlan): SpeechInstallOutcome {
            installedPlan = plan
            return outcome
        }

        override fun cancel() {
            cancels++
        }
    }

    private fun controller(
        host: SpeechModelSourceHost? = FakeHost(),
        installer: SpeechModelInstaller? = FakeInstaller(),
    ): SpeechAcquisitionController = SpeechAcquisitionController(
        sources = host,
        installer = installer,
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    private fun SpeechAcquisitionController.openHuggingFace(text: String) {
        open()
        choose(SpeechSourceOption.HUGGING_FACE)
        setRepoText(text)
    }

    @Test
    fun `a repository check exposes every detected variant`() {
        val host = FakeHost(
            listing = SpeechRepoListing.Ready(
                SpeechRepo("owner/tiny"),
                repoFiles(listOf("int8", null)),
            ),
        )
        val controller = controller(host = host, installer = FakeInstaller())

        controller.openHuggingFace("owner/tiny")
        controller.check()

        val state = controller.state.value
        assertNull(state.error)
        assertEquals(2, state.variants.size)
        assertEquals("owner/tiny", state.sourceLabel)
        assertEquals(listOf("owner/tiny"), host.repoCalls.map { it.id })
    }

    @Test
    fun `an invalid repo is refused before any network call`() {
        val host = FakeHost()
        val controller = controller(host = host)

        controller.openHuggingFace("not-a-repo")
        controller.check()

        assertEquals(SpeechReasons.SOURCE_INVALID_REPO, controller.state.value.error)
        assertTrue(host.repoCalls.isEmpty())
        assertTrue(controller.state.value.variants.isEmpty())
    }

    @Test
    fun `a listing with a missing role reports the named reason`() {
        val listing = listOf(
            SpeechRemoteFile("tiny.en-encoder.int8.onnx", 1),
            SpeechRemoteFile("tiny.en-decoder.int8.onnx", 2),
        )
        val controller = controller(
            host = FakeHost(listing = SpeechRepoListing.Ready(SpeechRepo("owner/tiny"), listing)),
        )

        controller.openHuggingFace("owner/tiny")
        controller.check()

        assertEquals(SpeechReasons.SOURCE_MISSING_TOKENS, controller.state.value.error)
    }

    @Test
    fun `without the host seams a network source reports unavailable`() {
        val withoutHost = controller(host = null, installer = FakeInstaller())
        withoutHost.openHuggingFace("owner/tiny")
        withoutHost.check()
        assertEquals(SpeechReasons.SOURCE_UNAVAILABLE, withoutHost.state.value.error)

        val withoutInstaller = controller(host = FakeHost(), installer = null)
        withoutInstaller.openHuggingFace("owner/tiny")
        withoutInstaller.check()
        assertEquals(SpeechReasons.SOURCE_UNAVAILABLE, withoutInstaller.state.value.error)
    }

    @Test
    fun `a tar bz2 link is refused before any network call`() {
        val host = FakeHost()
        val controller = controller(host = host)
        controller.open()
        controller.choose(SpeechSourceOption.LINK)
        controller.setLinkText("https://example.org/whisper.tar.bz2")
        controller.check()

        assertEquals(SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE, controller.state.value.error)
        assertTrue(host.archiveCalls.isEmpty())
    }

    @Test
    fun `a zip link is inspected and its variants are offered`() {
        val host = FakeHost(
            inspection = SpeechArchiveInspection.Ready("whisper.zip", listOf(variant())),
        )
        val controller = controller(host = host)
        controller.open()
        controller.choose(SpeechSourceOption.LINK)
        controller.setLinkText("https://example.org/whisper.zip")
        controller.check()

        val state = controller.state.value
        assertNull(state.error)
        assertEquals(1, state.variants.size)
        assertEquals("whisper.zip", state.sourceLabel)
        assertEquals(
            listOf("https://example.org/whisper.zip" to "whisper.zip"),
            host.archiveCalls,
        )
    }

    @Test
    fun `installing a repo variant builds a resolver plan and closes on success`() {
        val host = FakeHost(
            listing = SpeechRepoListing.Ready(SpeechRepo("owner/tiny"), repoFiles(listOf("int8"))),
        )
        val installer = FakeInstaller(outcome = SpeechInstallOutcome.Installed(model()))
        val controller = controller(host = host, installer = installer)
        controller.openHuggingFace("owner/tiny")
        controller.check()
        val chosen = controller.state.value.variants.single()

        controller.install(chosen)

        val plan = installer.installedPlan
        assertNotNull(plan)
        assertEquals(3, plan!!.files.size)
        assertEquals(
            "https://huggingface.co/owner/tiny/resolve/main/tiny.en-encoder.int8.onnx",
            plan.files[0].url,
        )
        assertNull(plan.archive)
        assertEquals(false, controller.state.value.open)
    }

    @Test
    fun `an install failure keeps the sheet open with the reason`() {
        val host = FakeHost(
            listing = SpeechRepoListing.Ready(SpeechRepo("owner/tiny"), repoFiles(listOf("int8"))),
        )
        val installer = FakeInstaller(outcome = SpeechInstallOutcome.Failed(SpeechReasons.INSTALL_FAILED))
        val controller = controller(host = host, installer = installer)
        controller.openHuggingFace("owner/tiny")
        controller.check()

        controller.install(controller.state.value.variants.single())

        val state = controller.state.value
        assertTrue(state.open)
        assertEquals(false, state.installing)
        assertEquals(SpeechReasons.INSTALL_FAILED, state.error)
    }

    @Test
    fun `an oversized variant is refused without asking the installer`() {
        val host = FakeHost(
            inspection = SpeechArchiveInspection.Ready(
                "whisper.zip",
                listOf(variant(rejection = SpeechReasons.SOURCE_TOO_LARGE)),
            ),
        )
        val installer = FakeInstaller()
        val controller = controller(host = host, installer = installer)
        controller.open()
        controller.choose(SpeechSourceOption.LINK)
        controller.setLinkText("https://example.org/whisper.zip")
        controller.check()

        controller.install(controller.state.value.variants.single())

        assertEquals(SpeechReasons.SOURCE_TOO_LARGE, controller.state.value.error)
        assertNull(installer.installedPlan)
    }

    @Test
    fun `the installer progress reaches the sheet state`() {
        val installer = FakeInstaller()
        val controller = controller(installer = installer)

        installer.publish(SpeechInstallState.Downloading("tiny.en-encoder.int8.onnx", 4, 10))

        assertEquals(
            SpeechInstallState.Downloading("tiny.en-encoder.int8.onnx", 4, 10),
            controller.state.value.progress,
        )
    }

    @Test
    fun `the file option stays with the caller`() {
        val controller = controller()
        controller.open()
        controller.choose(SpeechSourceOption.FILE)

        assertNull(controller.state.value.option)
        assertTrue(controller.state.value.open)
    }
}
