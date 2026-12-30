/// What the catalogue has and this package does not draw yet. The coverage tests let these pass, and fail on a name here
/// that is there after all, so the lists can only get shorter. A round that adds to the catalogue first names here what iOS
/// still owes. The web and Android have lists of their own.
enum CatalogPending {
    static let components: Set<String> = []
    static let options: Set<String> = []
    static let content: Set<String> = []
    static let settings: Set<String> = [
        "dialog.fill", "inputChips.fieldFill", "listGroup.fill", "listGroup.separatorColor", "picker.fill", "picker.separatorColor",
        "searchField.lineColor", "searchField.placeholderColor", "segmentedControl.thumbFill", "textInput.lineColor",
        "textInput.placeholderColor", "topBar.ruleColor",
    ]
    /// New words of a setting that is read already.
    static let settingValues: Set<String> = []
    /// What has looks and does not take one yet. No test sees it: whoever draws one takes it off by hand.
    static let looks: Set<String> = []
    /// Owed too, but no test can see it. Whoever draws it takes it off by hand.
    static let byHand: Set<String> = [
        "card.fill: quiet", "modal.fill: quiet", "searchField.fieldFill", "divider.color: borderSoft",
        "actionTile.radius between", "codeSnippet.radius between", "dialog.radius between", "floatingDock.radius between",
        "segmentedControl.radius between", "segmentedControl.height between",
    ]

    /// The options of a variant, or the words of a setting, that are drawn: `drawn(values, of: "badge.kind")`.
    static func drawn(_ values: [String], of name: String) -> [String] {
        values.filter { !options.contains("\(name): \($0)") && !settingValues.contains("\(name): \($0)") }
    }
}
