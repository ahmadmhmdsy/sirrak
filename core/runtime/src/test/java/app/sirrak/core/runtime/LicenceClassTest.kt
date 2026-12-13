package app.sirrak.core.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T-002: the licence-class gate. Every entry declares one of the four-question outcomes in
 * `licenceClass`; a release may not carry a banned class, and a non-release-safe class may not be
 * bundled. These tests pin the class vocabulary, the release scan and the catalogue-id scan.
 */
class LicenceClassTest {

    private fun entry(
        id: String = "component",
        licence: String = "Apache-2.0",
        licenceClass: String = "permissive",
        kind: String = "library",
        bundled: Boolean = true,
        bundledPaths: List<String> = emptyList(),
        textAsset: String = "licenses/Apache-2.0.txt",
        licenceUrl: String = "https://example.org/licence",
    ) = LicenceEntry(
        id = id,
        name = id.replaceFirstChar { it.uppercase() },
        licence = licence,
        licenceClass = licenceClass,
        kind = kind,
        bundled = bundled,
        bundledPaths = bundledPaths,
        textAsset = textAsset,
        licenceUrl = licenceUrl,
    )

    @Test
    fun everyClassIdRoundTripsAndTheReleaseBansAreExplicit() {
        LicenceClass.entries.forEach { assertEquals(it, LicenceClass.fromId(it.id)) }
        assertNull(LicenceClass.fromId("not-a-class"))
        assertFalse(LicenceClass.PERMISSIVE.bannedInRelease)
        assertTrue(LicenceClass.CODE_COPYLEFT.bannedInRelease)
        assertTrue(LicenceClass.NONCOMMERCIAL.bannedInRelease)
        assertTrue(LicenceClass.NO_DERIVATIVES.bannedInRelease)
        assertTrue(LicenceClass.OPENRAIL.bannedInRelease)
        assertTrue(LicenceClass.RESEARCH_ONLY.bannedInRelease)
        assertFalse(LicenceClass.CUSTOM.bannedInRelease)
    }

    @Test
    fun aKnownClassIsRequiredByStructuralValidation() {
        val registry = LicenceRegistry(entries = listOf(entry(id = "missing", licenceClass = "")))
        assertTrue(LicenceRules.validate(registry).any { it.contains("licenceClass") })
        val unknown = LicenceRegistry(entries = listOf(entry(id = "unknown", licenceClass = "vibes")))
        assertTrue(LicenceRules.validate(unknown).any { it.contains("not a known licence class") })
    }

    @Test
    fun bundledPathsMustBeRelativeAndNonEscaping() {
        val registry = LicenceRegistry(
            entries = listOf(
                entry(id = "absolute", bundledPaths = listOf("/engine/whisper/libs/a.aar")),
                entry(id = "escape", bundledPaths = listOf("../outside.aar")),
                entry(id = "blank", bundledPaths = listOf(" ")),
            ),
        )
        val problems = LicenceRules.validate(registry)
        assertTrue(problems.toString(), problems.any { it.contains("absolute") && it.contains("bundledPaths") })
        assertTrue(problems.toString(), problems.any { it.contains("escape") && it.contains("bundledPaths") })
        assertTrue(problems.toString(), problems.any { it.contains("blank") && it.contains("bundledPaths") })
    }

    @Test
    fun releaseScanRejectsBannedBundledClassesAndBannedCatalogueSelections() {
        val registry = LicenceRegistry(
            entries = listOf(
                entry(id = "app", licence = "Apache-2.0", licenceClass = "permissive", kind = "app"),
                entry(id = "gpl-engine", licence = "GPL-3.0", licenceClass = "code-copyleft", kind = "engine"),
                entry(id = "nc-model", licence = "CC-BY-NC-4.0", licenceClass = "noncommercial", kind = "model", bundled = false),
                entry(id = "nd-model", licence = "CC-BY-ND-4.0", licenceClass = "no-derivatives", kind = "model", bundled = false),
                entry(id = "good-model", licence = "Apache-2.0", licenceClass = "permissive", kind = "model", bundled = false),
            ),
        )
        val problems = LicenceRules.releaseProblems(
            registry,
            catalogueLicenceIds = setOf("nc-model", "nd-model", "good-model"),
        )
        assertTrue(problems.toString(), problems.any { it.contains("gpl-engine") })
        assertTrue(problems.toString(), problems.any { it.contains("nc-model") })
        assertTrue(problems.toString(), problems.any { it.contains("nd-model") })
        assertFalse(problems.toString(), problems.any { it.contains("good-model") })
    }

    @Test
    fun customAndShareAlikeEntriesAreAllowedOnlyWhereTheReleaseCanCarryThem() {
        val customBundled = LicenceRegistry(
            entries = listOf(entry(id = "custom-bundled", licenceClass = "custom")),
        )
        assertTrue(
            LicenceRules.releaseProblems(customBundled).toString(),
            LicenceRules.releaseProblems(customBundled).any { it.contains("custom-bundled") },
        )
        val customExternal = LicenceRegistry(
            entries = listOf(entry(id = "custom-model", licenceClass = "custom", bundled = false, kind = "model")),
        )
        assertTrue(LicenceRules.releaseProblems(customExternal, setOf("custom-model")).isEmpty())
        val shareAlikeExternal = LicenceRegistry(
            entries = listOf(entry(id = "sa-model", licence = "CC-BY-SA-4.0", licenceClass = "share-alike", bundled = false, kind = "model")),
        )
        assertTrue(LicenceRules.releaseProblems(shareAlikeExternal, setOf("sa-model")).isEmpty())
    }

    @Test
    fun aCatalogueLicenceIdMustHaveARegistryRow() {
        val registry = LicenceRegistry(
            entries = listOf(
                entry(id = "qwen", licence = "Apache-2.0", kind = "model", bundled = false),
            ),
        )
        assertTrue(LicenceRules.catalogueProblems(registry, listOf("qwen")).isEmpty())
        val problems = LicenceRules.catalogueProblems(registry, listOf("qwen", "lfm"))
        assertTrue(problems.toString(), problems.single().contains("lfm"))
    }

    @Test
    fun bundledPathsAreStoredAndReadBackByTheSerializableEntry() {
        val entry = entry(id = "sherpa", bundledPaths = listOf("engine/whisper/libs/sherpa-onnx-2.0.1.aar"))
        assertEquals(listOf("engine/whisper/libs/sherpa-onnx-2.0.1.aar"), entry.bundledPaths)
        assertNotNull(entry.licenceClass)
    }
}
