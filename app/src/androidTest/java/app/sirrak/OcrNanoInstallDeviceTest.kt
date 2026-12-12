package app.sirrak

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sirrak.core.lab.ArabicOcrNanoPackage
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrPackageFailure
import app.sirrak.core.lab.LabOcrPackageInstaller
import app.sirrak.core.lab.LabOcrPackageState
import app.sirrak.core.models.NetworkPolicy
import app.sirrak.core.models.StorageProbe
import app.sirrak.engine.ocr.nano.NanoOcrEngine
import app.sirrak.engine.ocr.nano.NanoOcrModel
import java.io.File
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2.3.0 device proof for the optional package path end to end: the real Hugging Face download through
 * [HttpDownloadTransport], the installer's size/digest verification, and the downloaded package
 * reading the shared reference page.
 *
 * The network is a dependency of this test, so a transport failure is reported as an assumption
 * skip rather than a false pass; the read assertions run only on a package the installer accepted.
 * This is a measurement on one clean page, not a promise for photographs or layouts.
 */
@RunWith(AndroidJUnit4::class)
class OcrNanoInstallDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val testAssets = instrumentation.context.assets
    private val scopes = mutableListOf<CoroutineScope>()

    @Test
    fun downloadsThePublishedPackageAndReadsTheReferencePage() {
        val root = File(context.filesDir, "ocr-nano-install-device").apply {
            deleteRecursively()
            mkdirs()
        }
        val installer = installer(root)
        try {
            installer.install()
            val finished = await(installer, TIMEOUT_MS) { state ->
                state is LabOcrPackageState.Installed ||
                    (state is LabOcrPackageState.Failed && state.failure != LabOcrPackageFailure.NETWORK)
            }
            val networkFailure = installer.state.value as? LabOcrPackageState.Failed
            Assume.assumeTrue(
                "the test network could not reach the package host: " + networkFailure,
                networkFailure?.failure != LabOcrPackageFailure.NETWORK,
            )
            assertEquals("installed state", LabOcrPackageState.Installed, finished)
            assertEquals(7_464_151L, installer.downloadBytes)

            val model = NanoOcrModel.inDirectory(File(root, LabOcrPackageInstaller.INSTALLED_DIRECTORY))
            assertEquals("the installer must leave a complete package", emptyList<String>(), model.missing())
            ArabicOcrNanoPackage.files.forEach { file ->
                val installed = File(root, LabOcrPackageInstaller.INSTALLED_DIRECTORY + "/" + file.name)
                assertEquals("size of " + file.name, file.sizeBytes, installed.length())
            }

            val image = LabImage(testAssets.open("tess/msa_clean.png").use { it.readBytes() }, "image/png")
            val truth = testAssets.open("tess/msa_clean.txt").use { input ->
                input.bufferedReader(StandardCharsets.UTF_8).readText()
            }
            val engine = NanoOcrEngine(model, maxLongSide = 4000)
            try {
                val result = runBlocking { engine.extract(image) }
                val rawCer = characterErrorRate(result.text, truth)
                val bareCer = characterErrorRate(bare(result.text), bare(truth))
                Log.i(
                    TAG,
                    "downloaded package page=" + result.width + "x" + result.height +
                        " lines=" + result.lines.size + " elapsedMs=" + result.elapsedMs +
                        " CER=" + rawCer + " CER_bare=" + bareCer,
                )
                assertTrue("expected 19..21 lines, got " + result.lines.size, result.lines.size in 19..21)
                assertTrue("raw CER " + rawCer + " should stay under 3 percent", rawCer < 0.03)
                assertTrue("bare CER " + bareCer + " should stay under 2 percent", bareCer < 0.02)
            } finally {
                engine.close()
            }
        } finally {
            installer.remove()
            root.deleteRecursively()
            scopes.forEach { it.cancel() }
        }
    }

    @Test
    fun offlineOnlyRefusesTheTransferWithoutConnecting() {
        val root = File(context.filesDir, "ocr-nano-offline-device").apply {
            deleteRecursively()
            mkdirs()
        }
        val installer = LabOcrPackageInstaller(
            rootDir = root,
            transport = HttpDownloadTransport(),
            networkPolicy = object : NetworkPolicy {
                override fun isUnmetered() = true
                override fun blockedReason() = "offline_mode"
            },
            storage = object : StorageProbe {
                override fun freeBytes() = context.filesDir.usableSpace
            },
            scope = newScope(),
        )
        try {
            installer.install()
            val state = await(installer, 15_000L) { it is LabOcrPackageState.Failed }
            assertEquals(
                LabOcrPackageFailure.OFFLINE,
                (state as LabOcrPackageState.Failed).failure,
            )
            assertTrue(
                "nothing may be installed",
                !File(root, LabOcrPackageInstaller.INSTALLED_DIRECTORY).exists(),
            )
        } finally {
            installer.remove()
            root.deleteRecursively()
        }
    }

    private fun installer(root: File): LabOcrPackageInstaller = LabOcrPackageInstaller(
        rootDir = root,
        transport = HttpDownloadTransport(),
        networkPolicy = object : NetworkPolicy {
            override fun isUnmetered() = true
        },
        storage = object : StorageProbe {
                override fun freeBytes() = context.filesDir.usableSpace
            },
        scope = newScope(),
    )

    private fun newScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }

    private fun await(
        installer: LabOcrPackageInstaller,
        timeoutMs: Long,
        predicate: (LabOcrPackageState) -> Boolean,
    ): LabOcrPackageState {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            val state = installer.state.value
            if (predicate(state)) return state
            Thread.sleep(100)
        }
        return installer.state.value
    }

    private fun bare(text: String): String {
        val cleaned = StringBuilder(text.length)
        for (character in text) {
            val code = character.code
            val isMark = code in 0x064B..0x0652 || code == 0x0640
            if (!isMark) cleaned.append(character)
        }
        return cleaned.toString()
    }

    private fun characterErrorRate(read: String, truth: String): Double {
        val reference = normalise(truth)
        val hypothesis = normalise(read)
        if (reference.isEmpty()) return if (hypothesis.isEmpty()) 0.0 else 1.0
        return levenshtein(hypothesis, reference).toDouble() / reference.length
    }

    private fun normalise(text: String): String = text.replace(Regex("\\s+"), " ").trim()

    private fun levenshtein(first: String, second: String): Int {
        var previous = IntArray(second.length + 1) { it }
        var current = IntArray(second.length + 1)
        for (i in 1..first.length) {
            current[0] = i
            for (j in 1..second.length) {
                val substitution = previous[j - 1] + if (first[i - 1] == second[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, substitution)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[second.length]
    }

    private companion object {
        const val TAG = "sirrak-ocr-nano"
        const val TIMEOUT_MS = 180_000L
    }
}