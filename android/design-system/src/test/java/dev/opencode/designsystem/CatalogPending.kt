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
            "listItem.titleMaxLines",
            "listItem.subtitleMaxLines",
        )

    val settings =
        setOf(
            "button.labelAlign",
            "fab.shadowForm",
            "listItem.footerStroke",
            "fab.surfaceFill",
            "fab.surfaceLine",
            "fab.press",
            "fab.disabledLook",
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
    val styleFields = setOf("platforms.typography")

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand =
        setOf(
        setOf(
            "listItem.titleMaxLines",
            "listItem.subtitleMaxLines",
        )

    val settings =
        setOf(
            "button.labelAlign",
            "fab.shadowForm",
            "listItem.footerStroke",
            "moves: fab.press",
        )

    /** Sizes between two steps that no component asks for yet. */
    val between =
        setOf(
        setOf(
            "listItem.titleMaxLines",
            "listItem.subtitleMaxLines",
        )

    val settings =
        setOf(
            "button.labelAlign",
            "fab.shadowForm",
            "listItem.footerStroke",
            "fab.glassGround",
            "fab.sizeSmall",
            "fab.padX",
            "fab.gap",
            "fab.glyph",
            "fab.shadow",
            "fab.shadowY",
            "fab.shadowStrength",
            "fab.disabled",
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
