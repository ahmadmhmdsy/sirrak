package app.sirrak.core.runtime

import kotlinx.serialization.Serializable

/**
 * P3.2 licence/SBOM registry. One data source (`assets/config/licences.json`) drives the About
 * screen, the NOTICE file and (later) the store listing, so adding or removing a component is a
 * JSON edit - never a code edit. The registry is pure data; the host loads it from assets.
 */
enum class LicenceKind(val id: String) {
    APP("app"),
    FRAMEWORK("framework"),
    LIBRARY("library"),
    ENGINE("engine"),
    FONT("font"),
    MODEL("model"),
    TOOL("tool"),
    ;

    companion object {
        fun fromId(id: String): LicenceKind? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The four-question licence outcome (docs/59 §8.2). The class is declared in the registry, not
 * inferred from the licence string, so a new component cannot pass by naming a permissive licence
 * while carrying a banned one. [bannedInRelease] is the release gate's ban list; [allowedBundled]
 * is the narrower rule for files that ship inside the APK.
 */
enum class LicenceClass(
    val id: String,
    val allowedBundled: Boolean,
    val bannedInRelease: Boolean,
) {
    /** Yes/yes/yes/attribution-only: MIT, Apache-2.0, BSD, ISC, IJG, libpng. */
    PERMISSIVE("permissive", allowedBundled = true, bannedInRelease = false),

    /** Yes/yes/yes/attribution-only with a notice obligation: OFL fonts, CC-BY. */
    ATTRIBUTION("attribution", allowedBundled = true, bannedInRelease = false),

    /** Yes/yes/yes, but modified copies must stay under the same licence: CC BY-SA. */
    SHARE_ALIKE("share-alike", allowedBundled = true, bannedInRelease = false),

    /** GPL/AGPL/LGPL/SSPL/EPL: not allowed in a release configuration. */
    CODE_COPYLEFT("code-copyleft", allowedBundled = false, bannedInRelease = true),

    /** CC-BY-NC and equivalents: commercial use is not granted. */
    NONCOMMERCIAL("noncommercial", allowedBundled = false, bannedInRelease = true),

    /** CC-BY-ND and equivalents: modification is not granted. */
    NO_DERIVATIVES("no-derivatives", allowedBundled = false, bannedInRelease = true),

    /** OpenRAIL and equivalents: use-based restrictions. */
    OPENRAIL("openrail", allowedBundled = false, bannedInRelease = true),

    /** Research-only weights: no commercial grant. */
    RESEARCH_ONLY("research-only", allowedBundled = false, bannedInRelease = true),

    /** A custom licence that needs the case-by-case review recorded in its note; external only. */
    CUSTOM("custom", allowedBundled = false, bannedInRelease = false),
    ;

    companion object {
        fun fromId(id: String): LicenceClass? = entries.firstOrNull { it.id == id }
    }
}

@Serializable
data class LicenceEntry(
    val id: String,
    val name: String,
    val version: String = "",
    /** SPDX identifier, e.g. "Apache-2.0", "MIT", "OFL-1.1". */
    val licence: String = "",
    /** One of [LicenceKind] ids; unknown values fall back to "library" with a validation error. */
    val kind: String = "library",
    /** One of [LicenceClass] ids; required for every entry. */
    val licenceClass: String = "",
    val copyright: String = "",
    /** Project home page (https). */
    val url: String = "",
    /** Canonical licence text (https). */
    val licenceUrl: String = "",
    /** True when the component ships inside the APK; false when the user fetches it later. */
    val bundled: Boolean = true,
    /** Honest extra context (e.g. why a model is not bundled). */
    val note: String = "",
    /**
     * Asset path of the full licence text, when the text ships inside the app (offline reading).
     * Blank means the UI offers [licenceUrl] instead.
     */
    val textAsset: String = "",
    /**
     * Repository-relative paths of the files this row covers inside the APK. A directory ending in
     * "/" covers everything under it. The coverage test scans the bundled binary roots and requires
     * every file to be claimed by a bundled row, so a new AAR or .traineddata cannot arrive uncovered.
     */
    val bundledPaths: List<String> = emptyList(),
) {
    val kindOrLibrary: LicenceKind get() = LicenceKind.fromId(kind) ?: LicenceKind.LIBRARY
    val licenceClassOrNull: LicenceClass? get() = LicenceClass.fromId(licenceClass)
}

@Serializable
data class LicenceRegistry(
    val schemaVersion: Int = 1,
    val entries: List<LicenceEntry> = emptyList(),
)

object LicenceRules {

    const val MAX_ENTRIES = 200
    const val MAX_NAME = 120
    const val MAX_VERSION = 40
    const val MAX_LICENCE = 40
    const val MAX_COPYRIGHT = 200
    const val MAX_NOTE = 300
    const val MAX_URL = 300

    /** Structural validation shared by the asset loader, the tests and any future tooling. */
    fun validate(registry: LicenceRegistry): List<String> = buildList {
        if (registry.schemaVersion != 1) add("unsupported schemaVersion ${registry.schemaVersion}")
        if (registry.entries.isEmpty()) add("licences.entries is empty")
        if (registry.entries.size > MAX_ENTRIES) add("licences.entries has more than $MAX_ENTRIES entries")
        val duplicated = registry.entries.groupingBy { it.id }.eachCount().filterValues { it > 1 }
        if (duplicated.isNotEmpty()) add("licences.entries duplicate ids: ${duplicated.keys}")
        registry.entries.forEachIndexed { index, entry ->
            val where = "licences.entries[$index]"
            if (entry.id.isBlank()) add("$where.id is blank")
            if (entry.name.isBlank() || entry.name.length > MAX_NAME) add("$where.name is blank or too long")
            if (entry.licence.isBlank() || entry.licence.length > MAX_LICENCE) add("$where.licence is blank or too long")
            if (LicenceKind.fromId(entry.kind) == null) add("$where.kind '${entry.kind}' is not a known kind")
            if (entry.licenceClass.isBlank()) {
                add("$where.licenceClass is blank")
            } else if (LicenceClass.fromId(entry.licenceClass) == null) {
                add("$where.licenceClass '${entry.licenceClass}' is not a known licence class")
            }
            if (entry.version.length > MAX_VERSION) add("$where.version is too long")
            if (entry.copyright.length > MAX_COPYRIGHT) add("$where.copyright is too long")
            if (entry.note.length > MAX_NOTE) add("$where.note is too long")
            if (entry.url.isNotBlank() && (!entry.url.startsWith("https://") || entry.url.length > MAX_URL)) {
                add("$where.url must be an https URL")
            }
            if (entry.licenceUrl.isNotBlank() &&
                (!entry.licenceUrl.startsWith("https://") || entry.licenceUrl.length > MAX_URL)
            ) {
                add("$where.licenceUrl must be an https URL")
            }
            if (entry.textAsset.isNotBlank()) {
                val asset = entry.textAsset
                if (asset.startsWith("/") || asset.contains("..") || asset.length > MAX_URL) {
                    add("$where.textAsset must be a relative asset path")
                }
            }
            entry.bundledPaths.forEachIndexed { pathIndex, path ->
                if (path.isBlank() || path.startsWith("/") || path.contains("..") || path.length > MAX_URL) {
                    add("$where.bundledPaths[$pathIndex] for '${entry.id}' must be a relative path without '..'")
                }
            }
        }
    }

    /**
     * The release licence gate (T-002). It is separate from [validate] because the registry is also
     * parsed at runtime: a policy failure must fail the release, not blank the About screen.
     *
     * [catalogueLicenceIds] are the licence ids the shipped model catalogue selects; those rows are
     * part of the licence surface even when the weights are downloaded by the user.
     */
    fun releaseProblems(
        registry: LicenceRegistry,
        catalogueLicenceIds: Set<String> = emptySet(),
    ): List<String> = buildList {
        registry.entries.forEach { entry ->
            val licenceClass = entry.licenceClassOrNull
            if (licenceClass == null) return@forEach
            if ((entry.bundled || entry.id in catalogueLicenceIds) && licenceClass.bannedInRelease) {
                add("${entry.id}: ${entry.licenceClass} is not allowed in a release")
            }
            if (entry.bundled && !licenceClass.allowedBundled) {
                add("${entry.id}: ${entry.licenceClass} may not be bundled in the APK")
            }
        }
    }

    /** Every licence id the catalogue selects must have a registry row (T-002). */
    fun catalogueProblems(registry: LicenceRegistry, catalogueLicenceIds: List<String>): List<String> {
        val known = registry.entries.map { it.id }.toSet()
        return catalogueLicenceIds.filterNot { it in known }.distinct()
            .map { "catalogue licence id '$it' has no registry row" }
    }

    /** Entries that ship inside the APK, grouped by kind, in registry order. */
    fun bundledByKind(registry: LicenceRegistry): List<Pair<LicenceKind, List<LicenceEntry>>> =
        LicenceKind.entries.mapNotNull { kind ->
            val entries = registry.entries.filter { it.bundled && it.kindOrLibrary == kind }
            if (entries.isEmpty()) null else kind to entries
        }

    fun externalEntries(registry: LicenceRegistry): List<LicenceEntry> = registry.entries.filterNot { it.bundled }

    /**
     * The NOTICE text. Deterministic so the root NOTICE file and the About screen can never drift:
     * the test in :app compares this output with the checked-in NOTICE file.
     */
    fun noticeText(registry: LicenceRegistry, appLabel: String, appVersion: String, appCopyright: String): String =
        buildString {
            appendLine(appLabel + " " + appVersion)
            appendLine(appCopyright)
            appendLine("Licensed under the Apache License, Version 2.0 (https://www.apache.org/licenses/LICENSE-2.0).")
            appendLine()
            appendLine("This product includes the following third-party components:")
            appendLine()
            registry.entries.forEach { entry ->
                append(entry.name)
                if (entry.version.isNotBlank()) append(" " + entry.version)
                appendLine(" - " + entry.licence)
                if (entry.copyright.isNotBlank()) appendLine("  " + entry.copyright)
                if (entry.url.isNotBlank()) appendLine("  " + entry.url)
                if (entry.licenceUrl.isNotBlank()) appendLine("  Licence: " + entry.licenceUrl)
                if (entry.note.isNotBlank()) appendLine("  " + entry.note)
                appendLine()
            }
            appendLine("Except for the Tesseract Arabic language data listed above, model weights are not bundled")
            appendLine("with the app. Those models are downloaded by the user under their own licence, shown in the")
            appendLine("model catalogue before download.")
        }
}
