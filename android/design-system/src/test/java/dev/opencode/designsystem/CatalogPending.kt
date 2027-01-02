package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components =
        emptySet<String>()

    val options =
        emptySet<String>()

    val content =
        emptySet<String>()

    val settings =
        setOf(
            // The clear button of Android leaves the focus where it is, as `keep` says, in every style. `take` is the default, and would
            // move the styles that say nothing.
            "searchField.clearFocus",
        )

    /** New words of a setting that is read already. Whoever draws one moves it to `drawn-words.txt`. */
    val settingValues =
        setOf(
            "iconButton.secondaryFill: wash",
            "inlineNotice.actionOverflow: halves",
            "keyValueRow.inlineOverflow: halves",
        )

    /** Colour roles a theme may have that [dev.opencode.designsystem.spec.DSColors] does not name. */
    val colorRoles =
        setOf(
            "glyphMuted",
            "glyphFaint",
            "surfacePressed",
            "surfaceFloating",
            // Read by name, `colors["sliderMark"]`, once the dots of a Slider ask for them.
            "sliderMark",
            "sliderMarkPassed",
        )

    /** Fields of a style file that are not read. The platform's are those under `android`. */
    val styleFields =
        emptySet<String>()

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand =
        emptySet<String>()

    /** Sizes between two steps that no component asks for yet. */
    val between =
        emptySet<String>()

    /** What has looks and does not take one yet. */
    val looks =
        emptySet<String>()

    /** What has looks that only a style names, and does not take one yet. */
    val looksOfAStyle =
        emptySet<String>()

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
