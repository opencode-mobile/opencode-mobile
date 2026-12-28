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
            "text.tone: soft",
            "screenScaffold.washReach: regular",
            "screenScaffold.washReach: short",
            "screenScaffold.washReach: page",
            "button.words: shown",
            "button.words: hidden",
            "text.tone: faint",
            "text.tone: strong",
            "text.tone: link",
            "icon.tone: faint",
            "listItem.tone: faint",
            "listItem.tone: link",
            "mediaTile.badgePlace: topStart",
            "carousel.heights: own",
            "carousel.heights: equal",
            "screenScaffold.startPlace: corner",
            "screenScaffold.startPlace: side",
            "icon.tone: link",
            "listItem.toneOf: whole",
        )

    val content =
        setOf(
            "miniPlayer.tint",
            "mediaHeader.tint",
            "button.leadingDot",
            "chips.leadingDot",
            "select.leading",
            "carousel.itemHeight",
            "bottomSheet.accessibilityLabel",
            "listItem.meta",
        )

    val settings =
        setOf(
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
            "tabs.indicatorWidth",
            "tabs.edge",
            "tabs.itemHeight",
            "button.outlineColor",
            "iconButton.outlineColor",
            "avatar.sizeTiny",
            "divider.thickness",
            "textInput.fieldFill",
            "searchField.align",
            "screenScaffold.pageRadius",
            "card.fill",
            "listItem.leadingGap",
            "surface.outset",
            "card.outset",
            "tabs.pillFill",
            "tabs.pillRadius",
            "tabBar.restText",
            "modal.titleText",
            "avatar.outlineColor",
            "featureItem.outlineColor",
            "featureItem.titleText",
            "featureItem.bodyText",
            "featureItem.lone",
            "card.line",
            "floatingDock.labels",
            "floatingDock.width",
            "mediaTile.pictureHeight",
            "codeInput.dotColor",
            "tabBar.selectedGlyphColor",
            "textInput.focusColor",
            "select.indicatorColor",
            "screenScaffold.statusFill",
            "chips.selectedStroke",
            "avatarGroup.overlap",
            "topBar.topGap",
            "topBar.belowFoot",
            "tabBar.itemPlace",
            "bottomSheet.foot",
        )

    /** New words of a setting that is read already. No test here sees them: whoever draws one takes it off by hand. */
    val settingValues =
        setOf(
            "tabs.indicator: none",
            "button.primaryColor: selection",
            "listItem.leadingColor: textFaint",
            "listItem.chevronColor: textFaint",
            "iconButton.tertiaryColor: textFaint",
            "iconButton.secondaryFill: subtle",
            "floatingDock.fill: primary",
            "codeInput.field: dots",
            "listItem.chevronSize: iconXl",
            "topBar.actionGlyph: iconXl",
            "chips.fill: soft",
            "iconButton.secondaryFill: soft",
            "iconButton.secondaryFill: inverse",
            "iconButton.tertiaryColor: link",
            "avatar.fill: muted",
            "avatar.fill: link",
            "button.outlineColor: control",
            "button.outlineColor: label",
            "iconButton.outlineColor: control",
            "iconButton.outlineColor: label",
        )

    /** Owed too, but no test can see it. Whoever draws it takes it off by hand. */
    val byHand = setOf("surface.fill", "miniPlayer.actions.tone")

    /** Sizes between two steps that no component asks for yet. */
    val between = setOf("fab.size", "mediaHeader.height")

    /** What has looks and does not take one yet. */
    val looks =
        setOf(
            "buttonGroup",
            "textInput",
            "card",
            "carousel",
            "avatar",
        )

    /** The options of a variant that are drawn: `drawn(options, "badge.kind")`. */
    fun drawn(
        values: List<String>?,
        name: String,
    ): List<String>? = values?.filter { "$name: $it" !in options }
}
