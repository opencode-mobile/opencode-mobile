/// What the catalogue has and this package does not draw yet. The coverage tests let these pass, and fail on a name here
/// that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what iOS
/// still owes. The web and Android have lists of their own.
enum CatalogPending {
    static let components: Set<String> = [
    ]
    static let options: Set<String> = [
        "text.tone: soft",
        "screenScaffold.washReach: regular",
        "screenScaffold.washReach: short",
        "screenScaffold.washReach: page",
        "button.words: shown",
        "button.words: hidden",
    ]
    static let content: Set<String> = [
        "miniPlayer.tint",
        "mediaHeader.tint",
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
    ]
    /// New words of a setting that is read already.
    static let settingValues: Set<String> = [
        "tabs.indicator: none",
        "button.primaryColor: selection",
    ]
    /// What has looks and does not take one yet. No test sees it: whoever draws one takes it off by hand.
    static let looks: Set<String> = [
        "buttonGroup",
        "textInput",
        "card",
    ]
    /// Owed too, but no test can see it. Whoever draws it takes it off by hand.
    static let byHand: Set<String> = [
        "screenScaffold.pageRadius",
    ]

    /// The options of a variant, or the words of a setting, that are drawn: `drawn(values, of: "badge.kind")`.
    static func drawn(_ values: [String], of name: String) -> [String] {
        values.filter { !options.contains("\(name): \($0)") && !settingValues.contains("\(name): \($0)") }
    }
}
