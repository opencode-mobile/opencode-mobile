package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components = emptySet<String>()

    val options =
        setOf(
            "text.tone: soft",
            "screenScaffold.washReach: regular",
            "screenScaffold.washReach: short",
            "screenScaffold.washReach: page",
        )

    val content = setOf("miniPlayer.tint", "mediaHeader.tint")

    val settings =
        setOf(
            "mediaHeader.titleAlign",
            "mediaHeader.subtitlePlace",
            "mediaHeader.foot",
            "mediaHeader.actionGlyph",
            "chips.glyphSize",
            "chips.glyphGap",
            "listItem.textGap",
            "topBar.textGap",
            "topBar.subtitleColor",
            "topBar.actionGap",
            "topBar.leadingGap",
            "iconButton.secondaryStrength",
            "tabBar.height",
        )

    /** New words of a setting that is read already. No test here sees them: whoever draws one takes it off by hand. */
    val settingValues = emptySet<String>()

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand = emptySet<String>()

    /** What has looks and does not take one yet. */
    val looks = emptySet<String>()

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
