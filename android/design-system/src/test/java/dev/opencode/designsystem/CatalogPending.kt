package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components = emptySet<String>()

    val options =
        emptySet<String>()

    val content =
        setOf(
            "listItem.role",
            "splitButton.maxLines",
            "swipeActions.staysOpen",
        )

    val settings =
        setOf(
            "listItem.disabledPart",
            "listItem.pressPlace",
            "listItem.strokePlace",
            "listItem.measures",
            "button.disabledMix",
            "buttonGroup.pressPlace",
            "splitButton.corners",
            "chips.letterWeight",
            "chips.letterFace",
            "sectionHeader.trackingGrows",
            "swipeActions.letGo",
            "swipeActions.labelFit",
            "swipeActions.press",
        )

    /** New words of a setting that is read already. Whoever draws one moves it to `drawn-words.txt`. */
    val settingValues =
        setOf(
            "iconButton.secondaryFill: wash",
            "inlineNotice.actionOverflow: halves",
            "keyValueRow.inlineOverflow: halves",
        )

    /** Colour roles a theme may have that [dev.opencode.designsystem.spec.DSColors] does not name. */
    val colorRoles = setOf("glyphMuted", "glyphFaint", "surfacePressed", "surfaceFloating")

    /** Fields of a style file that are not read. The platform's are those under `android`. */
    val styleFields = emptySet<String>()

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand =
        setOf(
            "platforms.state: pointer",
            "moves: iconButton.enable",
            "moves: chips.press",
            "moves: sectionHeader.press",
        )

    /** Sizes between two steps that no component asks for yet. */
    val between =
        setOf(
            "sectionHeader.ringRadius",
            "listItem.highlightDisabled",
            "listItem.popStrength",
            "fab.glassGroundDisabled",
            "chips.emojiText",
            "swipeActions.resist",
            "swipeActions.flingAt",
            "swipeActions.dragStart",
            "swipeActions.dragSlope",
        )

    /** What has looks and does not take one yet. */
    val looks = emptySet<String>()

    /** What has looks that only a style names, and does not take one yet. */
    val looksOfAStyle = emptySet<String>()

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
