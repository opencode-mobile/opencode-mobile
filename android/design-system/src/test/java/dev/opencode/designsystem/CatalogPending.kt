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
            "listItem.leadingSize: regular",
            "listItem.leadingSize: large",
            "listItem.leadingSize: wide",
            "listItem.tone: default",
            "listItem.tone: muted",
            "listItem.tone: accent",
            "listItem.tone: danger",
            "listItem.toneOf: title",
            "listItem.toneOf: row",
            "bottomSheet.edge: attached",
            "bottomSheet.edge: floating",
            "bottomSheet.edge: aboveBar",
            "screenScaffold.floatingEdge: inset",
            "screenScaffold.floatingEdge: attached",
        )

    val content =
        setOf(
            "actionTile.trailing",
            "textInput.trailing",
            "searchField.trailing",
            "bottomSheet.headStart",
            "bottomSheet.headEnd",
            "bottomSheet.foot",
            "modal.headEnd",
            "modal.foot",
            "screenScaffold.floatingStart",
            "screenScaffold.floatingCenter",
            "screenScaffold.floatingBar",
            "screenScaffold.floatingTop",
        )

    val settings =
        setOf(
            "textInput.trailingRule",
            "searchField.trailingRule",
            "listItem.iconRadius",
            "listItem.leadingColumn",
            "listItem.leadingGlyph",
            "listItem.leadingColor",
            "listItem.trailingAlign",
            "listItem.trailingPicture",
            "listItem.chevronSize",
            "listItem.chevronColor",
            "topBar.subtitlePlace",
            "topBar.subtitleText",
            "topBar.ruleAbove",
            "bottomSheet.padX",
            "bottomSheet.inset",
            "modal.padX",
        )

    /** New words of a setting that is read already. No test here sees them: whoever draws one takes it off by hand. */
    val settingValues =
        setOf(
            "listItem.iconContainer: solid",
        )

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand = emptySet<String>()

    /** What has looks and does not take one yet. */
    val looks = setOf("topBar", "tabs", "bottomSheet", "modal", "screenScaffold")

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
