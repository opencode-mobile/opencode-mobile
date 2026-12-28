package dev.opencode.designsystem

/**
 * What the catalogue has and this module does not draw yet. The coverage tests let these pass, and fail on a name here
 * that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what
 * Android still owes. The web and iOS have lists of their own.
 */
internal object CatalogPending {
    val components =
        setOf(
            "chatMessage",
            "chatThread",
            "clampedContent",
            "pictureOverlay",
            "mediaHeader",
            "pageSection",
        )

    val options =
        setOf(
            "avatar.size: mini",
            "avatar.size: xl",
            "avatar.size: xxl",
            "avatar.badgePlace: top",
            "avatar.badgePlace: bottom",
            "button.size: medium",
            "button.size: mini",
            "iconButton.size: mini",
            "iconButton.size: match",
            "iconButton.size: large",
            "iconButton.badgePlace: top",
            "iconButton.badgePlace: bottom",
            "chips.size: regular",
            "chips.size: mini",
            "listItem.leadingSize: regular",
            "listItem.leadingSize: large",
            "listItem.leadingSize: wide",
            "listItem.tone: default",
            "listItem.tone: muted",
            "listItem.tone: accent",
            "listItem.tone: danger",
            "listItem.toneOf: title",
            "listItem.toneOf: row",
            "badge.kind: glyph",
            "mediaTile.badgePlace: top",
            "mediaTile.badgePlace: bottom",
            "carousel.indicator: below",
            "carousel.indicator: over",
            "bottomSheet.edge: attached",
            "bottomSheet.edge: floating",
            "bottomSheet.edge: aboveBar",
            "screenScaffold.floatingEdge: inset",
            "screenScaffold.floatingEdge: attached",
        )

    val content =
        setOf(
            "iconButton.badge",
            "actionTile.trailing",
            "textInput.trailing",
            "searchField.trailing",
            "badge.glyph",
            "mediaTile.badge",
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
            "surface.pad",
            "button.secondaryColor",
            "button.tertiaryColor",
            "button.heightMini",
            "button.heightMedium",
            "iconButton.sizeMini",
            "textInput.trailingRule",
            "searchField.trailingRule",
            "chips.heightMini",
            "listItem.iconRadius",
            "listItem.leadingColumn",
            "listItem.leadingGlyph",
            "listItem.leadingColor",
            "listItem.trailingAlign",
            "listItem.trailingPicture",
            "listItem.chevronSize",
            "listItem.chevronColor",
            "sectionHeader.band",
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
            "iconButton.tertiaryColor: accent",
            "tag.fill: neutral",
            "tag.fill: ghost",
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
