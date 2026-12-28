package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components = setOf("fieldGroup")

    val options =
        setOf(
            "screenScaffold.washReach: regular",
            "screenScaffold.washReach: short",
            "screenScaffold.washReach: page",
            "screenScaffold.startPlace: corner",
            "screenScaffold.startPlace: side",
        )

    val content =
        setOf(
            "miniPlayer.tint",
            "mediaHeader.tint",
            "bottomSheet.accessibilityLabel",
        )

    val settings =
        setOf(
            "screenScaffold.pageRadius",
            "floatingDock.labels",
            "floatingDock.width",
            "screenScaffold.statusFill",
            "bottomSheet.foot",
        )

    /** New words of a setting that is read already. No test here sees them: whoever draws one takes it off by hand. */
    val settingValues =
        setOf(
            "floatingDock.fill: primary",
        )

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand = setOf("miniPlayer.actions.tone")

    /** Sizes between two steps that no component asks for yet. */
    val between = setOf("fab.size", "mediaHeader.height")

    /** What has looks and does not take one yet. */
    val looks = emptySet<String>()

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
