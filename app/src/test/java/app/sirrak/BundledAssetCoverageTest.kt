package app.sirrak

import app.sirrak.core.runtime.LicenceRegistry
import java.io.File
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T-002: every binary bundled into the APK has a registry row that names its licence, and every path
 * the registry claims is really there. The AARs arrive through flatDir with no POM, so this test is
 * the only automatic proof that a prebuilt native payload is covered.
 */
class BundledAssetCoverageTest {

    private val repoRoot = File("..").canonicalFile
    private val registryFile = File("src/main/assets/config/licences.json")
    private val json = Json { ignoreUnknownKeys = false }

    private companion object {
        val SCANNED_ROOTS = listOf(
            "engine/whisper/libs",
            "engine/ocr/libs",
            "app/src/main/assets/tessdata",
            "core/design/src/main/res/font",
        )
    }

    private fun registry(): LicenceRegistry {
        assertTrue("missing asset ${registryFile.absolutePath}", registryFile.isFile)
        return json.decodeFromString<LicenceRegistry>(registryFile.readText())
    }

    @Test
    fun everyBundledBinaryFileHasABundledRowWithLicenceEvidence() {
        val registry = registry()
        SCANNED_ROOTS.forEach { rootPath ->
            val root = File(repoRoot, rootPath)
            assertTrue("scanned root $rootPath must exist", root.isDirectory)
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                val relative = file.relativeTo(repoRoot).invariantSeparatorsPath
                val owners = registry.entries.filter { entry ->
                    entry.bundled && relative in entry.bundledPaths
                }
                assertTrue(
                    "bundled file $relative has no bundled registry row that claims it",
                    owners.isNotEmpty(),
                )
                owners.forEach { owner ->
                    assertTrue(
                        "bundled file $relative is owned by ${owner.id}, which has no licence URL or text",
                        owner.licenceUrl.isNotBlank() || owner.textAsset.isNotBlank(),
                    )
                }
            }
        }
    }

    @Test
    fun everyDeclaredBundledPathExists() {
        val registry = registry()
        registry.entries.filter { it.bundled }.forEach { entry ->
            entry.bundledPaths.forEach { declared ->
                val file = File(repoRoot, declared)
                assertTrue(
                    "registry row ${entry.id} declares a missing bundled path '$declared'",
                    file.exists(),
                )
            }
        }
    }

    @Test
    fun everyShippedLicenceTextIsReferencedAndEveryReferenceResolves() {
        val registry = registry()
        val textDir = File(repoRoot, "app/src/main/assets/licenses")
        val shipped = textDir.listFiles { file -> file.isFile && file.extension == "txt" }
            ?.map { "licenses/" + it.name }
            ?.sorted()
            .orEmpty()
        assertTrue("expected shipped licence texts", shipped.isNotEmpty())
        shipped.forEach { asset ->
            assertTrue(
                "shipped licence text $asset is not referenced by any registry row",
                registry.entries.any { it.textAsset == asset },
            )
        }
        registry.entries.filter { it.textAsset.isNotBlank() }.forEach { entry ->
            assertTrue(
                "registry row ${entry.id} references missing licence text ${entry.textAsset}",
                File(repoRoot, "app/src/main/assets/" + entry.textAsset).isFile,
            )
        }
    }

    @Test
    fun theFlatDirAarsAndArabicTessdataAreExplicitlyCovered() {
        val registry = registry()
        val coveredPaths = registry.entries.filter { it.bundled }.flatMap { it.bundledPaths }.toSet()
        assertTrue(
            "the sherpa-onnx AAR must be declared by a bundled row",
            coveredPaths.any { it.startsWith("engine/whisper/libs/") && it.endsWith(".aar") },
        )
        assertTrue(
            "the Tesseract4Android AAR must be declared by a bundled row",
            coveredPaths.any { it.startsWith("engine/ocr/libs/") && it.endsWith(".aar") },
        )
        val tessdata = registry.entries.singleOrNull { "app/src/main/assets/tessdata/ara.traineddata" in it.bundledPaths }
        assertTrue("the Arabic tessdata must have exactly one bundled owner", tessdata != null)
        assertEquals("tessdata-ara", tessdata!!.id)
        assertTrue("the tessdata row needs licence evidence", tessdata.textAsset.isNotBlank())
    }
}
