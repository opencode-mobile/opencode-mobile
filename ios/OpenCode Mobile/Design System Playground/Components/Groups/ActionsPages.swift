import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `actions` group, by catalogue id.
enum ActionsPages {
    static let pages: [String: SpecimenPage] = [
        "button": button,
        "iconButton": iconButton,
        "buttonGroup": buttonGroup,
        "splitButton": SpecimenPage { SampleSplitButton(emphasis: $0.variant("emphasis")) },
        "fab": SpecimenPage(isWide: { $0["width"] == "fill" }, extra: [
            ExtraBlock(
                "small, extended",
                ExtraItem { DSFloatingActionButton(.plus, labelContent: "New note", size: .small, label: .extended) {} },
                ExtraItem("no glyph") { DSFloatingActionButton("New note", size: .small) {} }
            ),
            ExtraBlock(
                "extended, fill",
                ExtraItem("regular", isWide: true) { DSFloatingActionButton(.plus, labelContent: "New note", label: .extended, width: .fill) {} },
                ExtraItem("small", isWide: true) {
                    DSFloatingActionButton(.plus, labelContent: "New note", size: .small, label: .extended, width: .fill) {}
                }
            ),
        ]) {
            DSFloatingActionButton(
                .plus, labelContent: "New note", size: $0.variant("size"), label: $0.variant("label"), width: $0.variant("width")
            ) {}
        },
        "link": link,
        "actionTile": SpecimenPage(extra: [
            ExtraBlock(
                "source, inline",
                ExtraItem { DSActionTile(source: .sample(.one), label: "Morning walk", layout: .inline) {}.specimenWidth(rows: 4) },
                ExtraItem("a long label") {
                    DSActionTile(source: .sample(.six), label: "Every ferry timetable for the islands this summer", layout: .inline) {}
                        .specimenWidth(rows: 4)
                },
                ExtraItem("selected") {
                    DSActionTile(source: .sample(.four), label: "Evening walk", layout: .inline, isSelected: true) {}.specimenWidth(rows: 4)
                }
            ),
            ExtraBlock("glyphFill: solid", ExtraItem {
                DSActionTile(.heart, glyphFill: .solid, label: "Favourites", layout: .inline) {}.specimenWidth(rows: 4)
            }),
        ]) { props in
            DSActionTile(
                .camera, label: "Scan a page", caption: "Uses the camera", layout: props.variant("layout"), isSelected: props.state == "selected"
            ) {}
                .specimenWidth(rows: props["layout"] == "stacked" ? 2.6 : 4)
        },
    ]

    private static let button = SpecimenPage(isWide: { $0["width"] == "fill" }, extra: [
        ExtraBlock(
            "icons",
            ExtraItem("leadingIcon") { DSButton("Continue", leadingIcon: .plus) {} },
            ExtraItem("trailingIcon") { DSButton("Continue", emphasis: .secondary, trailingIcon: .arrowRight) {} }
        ),
        ExtraBlock("secondaryFill: soft", ExtraItem {
            DSButton("Continue", emphasis: .secondary, leadingIcon: .plus) {}.specimenSettings("button", ["secondaryFill": "soft"])
        }),
    ]) { props in
        DSButton(
            "Continue", emphasis: props.variant("emphasis"), size: props.variant("size"), width: props.variant("width"),
            isLoading: props.state == "loading"
        ) {}
    }

    private static let iconButton = SpecimenPage(extra: [
        ExtraBlock(
            "glyphFill: solid",
            ExtraItem("play") { DSIconButton(.play, glyphFill: .solid, accessibilityLabel: "Play", emphasis: .primary) {} },
            ExtraItem("bookmark") { DSIconButton(.bookmark, glyphFill: .solid, accessibilityLabel: "Bookmark", emphasis: .tertiary) {} }
        ),
    ]) { props in
        DSIconButton(
            .plus, accessibilityLabel: "Add", emphasis: props.variant("emphasis"), size: props.variant("size"), isLoading: props.state == "loading"
        ) {}
    }

    private static var pair: [DSButtonGroupItem] { [DSButtonGroupItem("Save") {}, DSButtonGroupItem("Discard", emphasis: .secondary) {}] }

    private static let buttonGroup = SpecimenPage(isWide: { $0["distribution"] == "fill" }, extra: [
        ExtraBlock("three buttons", ExtraItem {
            DSButtonGroup(["Day", "Week", "Month"].map { DSButtonGroupItem($0, emphasis: .secondary) {} }, size: .compact)
        }),
        ExtraBlock("stack, fill", ExtraItem(isWide: true) { DSButtonGroup(pair, axis: .stack, distribution: .fill) }),
    ]) { DSButtonGroup(pair, axis: $0.variant("axis"), distribution: $0.variant("distribution")) }

    private static let link = SpecimenPage(extra: [
        ExtraBlock("in a sentence", ExtraItem {
            DSLink(
                "Check the timetable", placement: .inline, before: "Trains fill up early in summer. ",
                after: " a day ahead and keep a seat by the window."
            ) {}
        }),
        ExtraBlock("trailingIcon", ExtraItem { DSLink("Read the guide", trailingIcon: .externalLink) {} }),
        ExtraBlock("quiet, standalone", ExtraItem { DSLink("Details", emphasis: .quiet, trailingIcon: .chevronRight) {} }),
    ]) { DSLink("Read the guide", placement: $0.variant("placement"), emphasis: $0.variant("emphasis"), isVisited: $0.state == "visited") {} }
}

/// Keeps the open state that a screen would use to show its menu.
private struct SampleSplitButton: View {
    let emphasis: DSSplitButton.Emphasis
    @SpecimenValue private var isOpen = false

    var body: some View { DSSplitButton("Merge", emphasis: emphasis, menuAccessibilityLabel: "More ways to merge", isMenuOpen: $isOpen) {} }
}
