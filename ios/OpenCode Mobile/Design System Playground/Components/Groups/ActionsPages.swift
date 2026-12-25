import DesignSystemKit
import SwiftUI

/// Pages of the `actions` group, by catalogue id.
enum ActionsPages {
    static let pages: [String: SpecimenPage] = [
        "button": SpecimenPage { ButtonSpecimens() },
        "iconButton": SpecimenPage { IconButtonSpecimens() },
        "buttonGroup": SpecimenPage { ButtonGroupSpecimens() },
        "splitButton": SpecimenPage { SplitButtonSpecimens() },
        "fab": SpecimenPage { FloatingActionButtonSpecimens() },
        "link": SpecimenPage { LinkSpecimens() },
        "actionTile": SpecimenPage { ActionTileSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { ActionsOverview() }
}

private struct ActionsOverview: View {
    var body: some View {
        SpecimenFlow {
            DSButton("Start walk", trailingIcon: .arrowRight) {}
            DSButton("Save", emphasis: .secondary) {}
            DSButton("Not now", emphasis: .tertiary) {}
            DSButton("Delete", emphasis: .danger) {}
        }
        SpecimenFlow {
            DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {}
            DSIconButton(.heart, accessibilityLabel: "Favourite") {}
            DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary) {}
            DSFloatingActionButton(.edit, labelContent: "New note", label: .extended) {}
        }
        DSButtonGroup([DSButtonGroupItem("Day", emphasis: .secondary) {}, DSButtonGroupItem("Week", emphasis: .secondary) {}])
        SampleSplitButton()
        DSLink("Read the guide", trailingIcon: .arrowRight) {}
        DSGrid {
            DSActionTile(.camera, label: "Scan a page", caption: "Uses the camera") {}
            DSActionTile(.bookmark, label: "Saved", caption: "12 places", isSelected: true) {}
        }
    }
}

private struct ButtonSpecimens: View {
    var body: some View {
        SpecimenSection("Emphasis") {
            SpecimenFlow {
                ForEach(DSButton.Emphasis.allCases, id: \.self) { emphasis in
                    Specimen(emphasis.rawValue) { DSButton("Continue", emphasis: emphasis) {} }
                }
            }
        }
        SpecimenSection("Size") {
            SpecimenFlow {
                ForEach(DSButton.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSButton("Continue", size: size) {} }
                }
            }
        }
        SpecimenSection("Width") {
            Specimen("hug") { DSButton("Continue", width: .hug) {} }
            Specimen("fill") { DSButton("Continue", width: .fill) {} }
        }
        SpecimenSection("Icons") {
            SpecimenFlow {
                Specimen("leadingIcon") { DSButton("Add", emphasis: .secondary, leadingIcon: .plus) {} }
                Specimen("trailingIcon") { DSButton("Next", emphasis: .secondary, trailingIcon: .arrowRight) {} }
            }
        }
        ForEach(DSButton.Emphasis.allCases, id: \.self) { emphasis in
            SpecimenSection("States, \(emphasis.rawValue)") {
                SpecimenFlow {
                    Specimen("enabled") { DSButton("Send", emphasis: emphasis) {} }
                    Specimen("pressed") { DSButton("Send", emphasis: emphasis) {}.dsPreviewState(.pressed) }
                    Specimen("focused") { DSButton("Send", emphasis: emphasis) {}.dsPreviewState(.focused) }
                    Specimen("disabled") { DSButton("Send", emphasis: emphasis) {}.disabled(true) }
                    Specimen("loading") { DSButton("Send", emphasis: emphasis, isLoading: true) {} }
                }
            }
        }
    }
}

private struct IconButtonSpecimens: View {
    var body: some View {
        SpecimenSection("Emphasis") {
            SpecimenFlow {
                ForEach(DSIconButton.Emphasis.allCases, id: \.self) { emphasis in
                    Specimen(emphasis.rawValue) { DSIconButton(.edit, accessibilityLabel: "Edit", emphasis: emphasis) {} }
                }
            }
        }
        SpecimenSection("Size") {
            SpecimenFlow {
                ForEach(DSIconButton.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSIconButton(.edit, accessibilityLabel: "Edit", size: size) {} }
                }
            }
        }
        ForEach(DSIconButton.Emphasis.allCases, id: \.self) { emphasis in
            SpecimenSection("States, \(emphasis.rawValue)") {
                SpecimenFlow {
                    Specimen("enabled") { button(emphasis) }
                    Specimen("pressed") { button(emphasis).dsPreviewState(.pressed) }
                    Specimen("focused") { button(emphasis).dsPreviewState(.focused) }
                    Specimen("disabled") { button(emphasis).disabled(true) }
                    Specimen("loading") { button(emphasis, isLoading: true) }
                }
            }
        }
    }

    private func button(_ emphasis: DSIconButton.Emphasis, isLoading: Bool = false) -> DSIconButton {
        DSIconButton(.send, accessibilityLabel: "Send", emphasis: emphasis, isLoading: isLoading) {}
    }
}

private struct ButtonGroupSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ForEach(DSButtonGroup.Axis.allCases, id: \.self) { axis in
            SpecimenSection("Axis, \(axis.rawValue)") {
                ForEach(DSButtonGroup.Distribution.allCases, id: \.self) { distribution in
                    Specimen(distribution.rawValue) { DSButtonGroup(pair, axis: axis, distribution: distribution) }
                }
            }
        }
        SpecimenSection("Three buttons") {
            Specimen("compact") { DSButtonGroup(three, size: .compact) }
            Specimen("fill, one disabled") { DSButtonGroup(three, distribution: .fill) }
        }
        ForEach(["separate", "attached"], id: \.self) { join in
            SpecimenSection("Join, \(join)") {
                DSButtonGroup(pair).environment(\.dsTheme, theme.overriding("buttonGroup", ["join": join]))
            }
        }
    }

    private var pair: [DSButtonGroupItem] {
        [DSButtonGroupItem("Save") {}, DSButtonGroupItem("Discard", emphasis: .secondary) {}]
    }

    private var three: [DSButtonGroupItem] {
        [
            DSButtonGroupItem("Day", emphasis: .secondary) {},
            DSButtonGroupItem("Week", emphasis: .secondary) {},
            DSButtonGroupItem("Month", emphasis: .secondary, isEnabled: false) {},
        ]
    }
}

/// Keeps the open state that a screen would use to show its menu.
private struct SampleSplitButton: View {
    var emphasis = DSSplitButton.Emphasis.primary
    @State var isOpen = false

    var body: some View {
        DSSplitButton("Merge", emphasis: emphasis, menuAccessibilityLabel: "More ways to merge", isMenuOpen: $isOpen) {}
    }
}

private struct SplitButtonSpecimens: View {
    var body: some View {
        ForEach(DSSplitButton.Emphasis.allCases, id: \.self) { emphasis in
            SpecimenSection("States, \(emphasis.rawValue)") {
                SpecimenFlow {
                    Specimen("enabled") { SampleSplitButton(emphasis: emphasis) }
                    Specimen("pressed") { SampleSplitButton(emphasis: emphasis).dsPreviewState(.pressed) }
                    Specimen("disabled") { SampleSplitButton(emphasis: emphasis).disabled(true) }
                    Specimen("menu open") { SampleSplitButton(emphasis: emphasis, isOpen: true) }
                }
            }
        }
    }
}

private struct FloatingActionButtonSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ForEach(DSFloatingActionButton.Label.allCases, id: \.self) { label in
            SpecimenSection("Size, \(label.rawValue)") {
                SpecimenFlow {
                    ForEach(DSFloatingActionButton.Size.allCases, id: \.self) { size in
                        Specimen(size.rawValue) { button(size, label) }
                    }
                }
            }
        }
        SpecimenSection("Extended, no glyph") {
            SpecimenFlow {
                ForEach(DSFloatingActionButton.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSFloatingActionButton("New note", size: size) {} }
                }
            }
        }
        ForEach(DSFloatingActionButton.Label.allCases, id: \.self) { label in
            SpecimenSection("States, \(label.rawValue)") {
                SpecimenFlow {
                    Specimen("enabled") { button(.regular, label) }
                    Specimen("pressed") { button(.regular, label).dsPreviewState(.pressed) }
                    Specimen("focused") { button(.regular, label).dsPreviewState(.focused) }
                    Specimen("disabled") { button(.regular, label).disabled(true) }
                }
            }
        }
        SpecimenSection("Every color a style can pick") {
            SpecimenFlow {
                ForEach(["accent", "primary", "surface"], id: \.self) { color in
                    Specimen(color) { button(.regular, .icon).environment(\.dsTheme, theme.overriding("fab", ["color": color])) }
                }
            }
        }
    }

    private func button(_ size: DSFloatingActionButton.Size, _ label: DSFloatingActionButton.Label) -> DSFloatingActionButton {
        DSFloatingActionButton(.plus, labelContent: "New note", size: size, label: label) {}
    }
}

private struct LinkSpecimens: View {
    @Environment(\.dsTheme) private var theme
    @State private var presses = 0

    var body: some View {
        ForEach(DSLink.Placement.allCases, id: \.self) { placement in
            SpecimenSection("States, \(placement.rawValue)") {
                SpecimenFlow {
                    Specimen("enabled") { link(placement) }
                    Specimen("pressed") { link(placement).dsPreviewState(.pressed) }
                    Specimen("focused") { link(placement).dsPreviewState(.focused) }
                    Specimen("disabled") { link(placement).disabled(true) }
                    Specimen("visited") { DSLink("Read the guide", placement: placement, isVisited: true) {} }
                }
            }
        }
        SpecimenSection("In a sentence") {
            Specimen("pressed \(presses) times") { sentence() }
            Specimen("trailingIcon") { sentence(icon: .externalLink) }
            Specimen("disabled") { sentence().disabled(true) }
        }
        SpecimenSection("trailingIcon") {
            DSLink("Read the guide", trailingIcon: .externalLink) {}
        }
        SpecimenSection("Underline") {
            SpecimenFlow {
                ForEach(["none", "always", "pressed"], id: \.self) { underline in
                    Specimen(underline) {
                        link(.standalone).environment(\.dsTheme, theme.overriding("link", ["underline": underline]))
                    }
                }
            }
        }
    }

    private func link(_ placement: DSLink.Placement) -> DSLink { DSLink("Read the guide", placement: placement) {} }

    private func sentence(icon: DSGlyph? = nil) -> DSLink {
        DSLink(
            "Check the timetable",
            placement: .inline,
            before: "Trains fill up early in summer. ",
            after: " a day ahead and keep a seat by the window.",
            trailingIcon: icon
        ) { presses += 1 }
    }
}

private struct ActionTileSpecimens: View {
    @Environment(\.dsTheme) private var theme
    @State private var isSaved = false

    var body: some View {
        ForEach(DSActionTile.Layout.allCases, id: \.self) { layout in
            SpecimenSection("States, \(layout.rawValue)") {
                SpecimenFlow {
                    Specimen("enabled") { tile(layout) }
                    Specimen("pressed") { tile(layout).dsPreviewState(.pressed) }
                    Specimen("disabled") { tile(layout).disabled(true) }
                    Specimen("selected") { tile(layout, isSelected: true) }
                }
            }
        }
        SpecimenSection("In a grid") {
            DSGrid {
                DSActionTile(.bookmark, label: "Saved places", caption: "Press to select", isSelected: isSaved) { isSaved.toggle() }
                DSActionTile(.folder, label: "Open folder", caption: "Everything you looked at in the last week") {}
            }
        }
    }

    private func tile(_ layout: DSActionTile.Layout, isSelected: Bool = false) -> some View {
        DSActionTile(.camera, label: "Scan a page", caption: "Uses the camera", layout: layout, isSelected: isSelected) {}
            .frame(width: theme.size.row * (layout == .stacked ? 2.6 : 4))
    }
}
