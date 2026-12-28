/// What the catalogue has and this package does not draw yet. The coverage tests let these pass, and fail on a name here
/// that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what iOS
/// still owes. The web and Android have lists of their own.
enum CatalogPending {
    static let components: Set<String> = [
        "chatMessage",
        "chatThread",
        "clampedContent",
        "pictureOverlay",
        "mediaHeader",
        "pageSection",
    ]
    static let options: Set<String> = [
        "listItem.leadingSize: regular",
        "listItem.leadingSize: large",
        "listItem.leadingSize: wide",
        "listItem.tone: default",
        "listItem.tone: muted",
        "listItem.tone: accent",
        "listItem.tone: danger",
        "listItem.toneOf: title",
        "listItem.toneOf: row",
        "carousel.indicator: below",
        "carousel.indicator: over",
        "bottomSheet.edge: attached",
        "bottomSheet.edge: floating",
        "bottomSheet.edge: aboveBar",
        "screenScaffold.floatingEdge: inset",
        "screenScaffold.floatingEdge: attached",
    ]
    static let content: Set<String> = [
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
    ]
    static let settings: Set<String> = [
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
        "sectionHeader.band",
        "topBar.subtitlePlace",
        "topBar.subtitleText",
        "topBar.ruleAbove",
        "bottomSheet.padX",
        "bottomSheet.inset",
        "modal.padX",
    ]
    /// New words of a setting that is read already.
    static let settingValues: Set<String> = [
        "listItem.iconContainer: solid",
    ]
    /// Owed too, but no test can see it. Whoever draws it takes it off by hand.
    static let byHand: Set<String> = [
    ]

    /// The options of a variant, or the words of a setting, that are drawn: `drawn(values, of: "badge.kind")`.
    static func drawn(_ values: [String], of name: String) -> [String] {
        values.filter { !options.contains("\(name): \($0)") && !settingValues.contains("\(name): \($0)") }
    }
}
