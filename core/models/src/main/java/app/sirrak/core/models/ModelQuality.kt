package app.sirrak.core.models

/**
 * P0-8: an honest quality expectation for a catalogue entry, independent of the device.
 *
 * The 1.1.0 audit found the app recommending by RAM alone: the smallest entry that fits became
 * "recommended" even when its Arabic answers were incoherent (0.5B) or it switched to English
 * (1.5B). Quality is a property of the model, not of the phone, so it lives beside the catalogue
 * and the surfaces that recommend or list a model can label it consistently.
 *
 * The rule is deliberately blunt and stated here once: an entry whose declared parameter count is
 * below one billion is [LIMITED] — a tutorial-grade model that is fast but whose Arabic is weak.
 * When the catalogue does not declare a parameter count, the file size is used as a conservative
 * proxy (under 800 MB is sub-1B in every Q4-ish quantisation in the shipped catalogue). This is a
 * label for the user, never a gate: every entry stays downloadable.
 */
enum class ModelQuality {
    /** Sub-1B parameters: usable for a first try, not for careful Arabic answers. */
    LIMITED,

    /** A model large enough to be the default choice for Arabic. */
    STANDARD;

    companion object {
        /** File-size fallback for entries without a declared parameter label (Q4 K_M proxies). */
        const val LIMITED_SIZE_CEILING_BYTES: Long = 800_000_000L

        fun of(entry: CatalogueEntry): ModelQuality {
            val billions = parameterBillions(entry.parameterLabel)
            return when {
                billions != null && billions < 1.0 -> LIMITED
                billions == null && entry.sizeBytes in 1..LIMITED_SIZE_CEILING_BYTES -> LIMITED
                else -> STANDARD
            }
        }

        /** "0.5B" -> 0.5, "1.5B" -> 1.5; null when the label is absent or not a plain count. */
        private fun parameterBillions(label: String): Double? =
            label.trim()
                .removeSuffix("B")
                .removeSuffix("b")
                .toDoubleOrNull()
    }
}
