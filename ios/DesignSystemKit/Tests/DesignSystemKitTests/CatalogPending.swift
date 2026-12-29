/// What the catalogue has and this package does not draw yet. The coverage tests let these pass, and fail on a name here
/// that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what iOS
/// still owes. The web and Android have lists of their own.
enum CatalogPending {
    static let components: Set<String> = [
        "fieldGroup",
    ]
    static let options: Set<String> = [
        "listItem.tone: faint",
        "listItem.tone: link",
        "mediaTile.badgePlace: topStart",
        "carousel.heights: own",
        "carousel.heights: equal",
        "listItem.toneOf: whole",
    ]
    static let content: Set<String> = [
        "carousel.itemHeight",
        "listItem.meta",
    ]
    static let settings: Set<String> = [
        "listItem.textGap",
        "textInput.fieldFill",
        "searchField.align",
        "card.fill",
        "listItem.leadingGap",
        "surface.outset",
        "card.outset",
        "card.line",
        "mediaTile.pictureHeight",
        "codeInput.dotColor",
        "textInput.focusColor",
    ]
    /// New words of a setting that is read already.
    static let settingValues: Set<String> = [
        "listItem.leadingColor: textFaint",
        "listItem.chevronColor: textFaint",
        "codeInput.field: dots",
        "listItem.chevronSize: iconXl",
    ]
    /// What has looks and does not take one yet. No test sees it: whoever draws one takes it off by hand.
    static let looks: Set<String> = [
        "textInput",
        "card",
        "carousel",
    ]
    /// Owed too, but no test can see it. Whoever draws it takes it off by hand.
    static let byHand: Set<String> = [
        "surface.fill",
    ]

    /// The options of a variant, or the words of a setting, that are drawn: `drawn(values, of: "badge.kind")`.
    static func drawn(_ values: [String], of name: String) -> [String] {
        values.filter { !options.contains("\(name): \($0)") && !settingValues.contains("\(name): \($0)") }
    }
}
