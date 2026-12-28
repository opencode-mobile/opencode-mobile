package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components =
        setOf(
            "mediaHeader",
        )

    val options =
        setOf(
            "bottomSheet.edge: attached",
            "bottomSheet.edge: floating",
            "bottomSheet.edge: aboveBar",
        )

    val content =
        setOf(
            "bottomSheet.headStart",
            "bottomSheet.headEnd",
            "bottomSheet.foot",
            "modal.headEnd",
            "modal.foot",
        )

    val settings =
        setOf(
            "bottomSheet.padX",
            "bottomSheet.inset",
            "modal.padX",
        )

    /** New words of a setting that is read already. No test here sees them: whoever draws one takes it off by hand. */
    val settingValues = emptySet<String>()

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand = emptySet<String>()

    /** What has looks and does not take one yet. */
    val looks = setOf("tabs", "bottomSheet", "modal")

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
