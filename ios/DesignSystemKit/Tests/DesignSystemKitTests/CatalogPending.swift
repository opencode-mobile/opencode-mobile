/// What the catalogue has and this package does not draw yet. The coverage tests let these pass, and fail on a name here
/// that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what iOS
/// still owes. The web and Android have lists of their own.
enum CatalogPending {
    static let components: Set<String> = [
        "fieldGroup",
    ]
    static let options: Set<String> = [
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
        "avatarGroup.size: tiny",
        "icon.tone: link",
        "listItem.toneOf: whole",
    ]
    static let content: Set<String> = [
        "miniPlayer.tint",
        "mediaHeader.tint",
        "button.leadingDot",
        "chips.leadingDot",
        "select.leading",
        "carousel.itemHeight",
        "bottomSheet.accessibilityLabel",
        "listItem.meta",
    ]
    static let settings: Set<String> = [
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
    ]
    /// New words of a setting that is read already.
    static let settingValues: Set<String> = [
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
    ]
    /// What has looks and does not take one yet. No test sees it: whoever draws one takes it off by hand.
    static let looks: Set<String> = [
        "buttonGroup",
        "textInput",
        "card",
        "carousel",
        "avatar",
    ]
    /// Owed too, but no test can see it. Whoever draws it takes it off by hand.
    static let byHand: Set<String> = [
        "screenScaffold.pageRadius",
        "surface.fill",
        "miniPlayer.actions.tone",
    ]

    /// The options of a variant, or the words of a setting, that are drawn: `drawn(values, of: "badge.kind")`.
    static func drawn(_ values: [String], of name: String) -> [String] {
        values.filter { !options.contains("\(name): \($0)") && !settingValues.contains("\(name): \($0)") }
    }
}
