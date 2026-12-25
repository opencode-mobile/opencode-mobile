import DesignSystemKit
import SwiftUI

/// Pages of the `overlays` group, by catalogue id. Each shows the open overlay drawn in place, for
/// captures, and buttons that open the real one.
enum OverlaysPages {
    static let pages: [String: SpecimenPage] = [
        "bottomSheet": SpecimenPage { BottomSheetSpecimens() },
        "dialog": SpecimenPage { DialogSpecimens() },
        "menu": SpecimenPage { MenuSpecimens() },
        "tooltip": SpecimenPage { TooltipSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { OverlaysOverview() }
}

private struct OverlaysOverview: View {
    var body: some View {
        OverlayFrame(height: 380) { DialogSample.destructive.dialog }
        MenuSample(variant: .danger).menu
        DSTooltip("Mark as favourite")
    }
}

/// An open overlay over a screen.
private struct OverlayFrame<Overlay: View>: View {
    var height: CGFloat = 480
    @ViewBuilder let overlay: Overlay

    var body: some View {
        SpecimenFrame(height: height) {
            SpecimenScreen().accessibilityHidden(true).overlay { overlay }
        }
    }
}

// MARK: Bottom Sheet

private struct SheetSample: View {
    @Environment(\.dsTheme) private var theme

    private static let rows = [
        ("Nearest first", "By walking time"), ("Newest first", "By the day you saved it"), ("By name", "A to Z"),
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.md) {
            ForEach(Self.rows, id: \.0) { title, detail in
                if title != Self.rows[0].0 { DSDivider() }
                VStack(alignment: .leading, spacing: theme.space.xxs) {
                    DSText(title)
                    DSText(detail, role: .caption, tone: .muted)
                }
            }
        }
    }
}

private struct BottomSheetSpecimens: View {
    var body: some View {
        SpecimenSection("Closed, tap to open") {
            SpecimenFlow {
                ForEach(DSBottomSheetDetent.allCases, id: \.self) { detent in
                    Specimen(detent.rawValue) { SheetTrigger(detent: detent) }
                }
            }
        }
        SpecimenSection("Open") {
            ForEach(DSBottomSheetDetent.allCases, id: \.self) { detent in
                Specimen(detent.rawValue) { OverlayFrame { sheet(detent) } }
            }
        }
        SpecimenSection("Dragging") {
            Specimen("content") { OverlayFrame { sheet(.content).dsPreviewState(.pressed) } }
        }
    }

    private func sheet(_ detent: DSBottomSheetDetent) -> some View {
        DSBottomSheet("Sort places", detent: detent, actions: [DSOverlayAction("Done")], dismissLabel: "Close") { SheetSample() }
    }
}

private struct SheetTrigger: View {
    let detent: DSBottomSheetDetent
    @State private var isOpen = false

    var body: some View {
        DSButton("Open sheet", emphasis: .secondary) { isOpen = true }
            .dsBottomSheet(isPresented: $isOpen, title: "Sort places", detent: detent, actions: [DSOverlayAction("Done")], dismissLabel: "Close") {
                SheetSample()
            }
    }
}

// MARK: Dialog

@MainActor private struct DialogSample {
    let kind: DSDialog.Kind
    let trigger: String
    let title: String
    let message: String
    let actions: [DSOverlayAction]

    static let destructive = DialogSample(
        kind: .destructive,
        trigger: "Delete trip",
        title: "Delete this trip?",
        message: "Its route, notes and photos go with it. This cannot be undone.",
        actions: [DSOverlayAction("Cancel"), DSOverlayAction("Delete")]
    )

    static let all = [
        DialogSample(
            kind: .alert,
            trigger: "Show alert",
            title: "Ferry cancelled",
            message: "The evening ferry does not run today. The next one leaves at seven tomorrow.",
            actions: [DSOverlayAction("OK")]
        ),
        DialogSample(
            kind: .confirm,
            trigger: "Ask to confirm",
            title: "Leave without saving?",
            message: "The changes to this trip are not saved yet.",
            actions: [DSOverlayAction("Stay"), DSOverlayAction("Leave")]
        ),
        destructive,
    ]

    var dialog: DSDialog { DSDialog(title, message: message, kind: kind, actions: actions) }
}

private struct DialogSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Closed, tap to open") {
            SpecimenFlow {
                ForEach(DialogSample.all, id: \.kind) { sample in
                    Specimen(sample.kind.rawValue) { DialogTrigger(sample: sample) }
                }
            }
        }
        SpecimenSection("Open") {
            ForEach(DialogSample.all.reversed(), id: \.kind) { sample in
                Specimen(sample.kind.rawValue) { OverlayFrame(height: 400) { sample.dialog } }
            }
        }
        SpecimenSection("Every layout a style can pick") {
            ForEach(["start", "center"], id: \.self) { align in
                ForEach(["row", "stack"], id: \.self) { actions in
                    Specimen("\(align), \(actions)") {
                        OverlayFrame(height: 400) { DialogSample.all[1].dialog }
                            .environment(\.dsTheme, theme.overriding("dialog", ["align": align, "actions": actions]))
                    }
                }
            }
        }
    }
}

private struct DialogTrigger: View {
    let sample: DialogSample
    @State private var isOpen = false

    var body: some View {
        DSButton(sample.trigger, emphasis: .secondary) { isOpen = true }
            .dsDialog(isPresented: $isOpen, title: sample.title, message: sample.message, kind: sample.kind, actions: sample.actions, dismissLabel: "Close")
    }
}

// MARK: Menu

@MainActor private struct MenuSample {
    let variant: DSMenu.Item.Variant
    var order = "Nearest first"
    var isSecondEnabled = true
    var select: (String) -> Void = { _ in }

    var menu: DSMenu { DSMenu(sections) }

    var sections: [[DSMenu.Item]] {
        switch variant {
        case .plain:
            [[.plain("Rename") {}, .plain("Duplicate", isEnabled: isSecondEnabled) {}, .plain("Move to folder") {}], [.plain("Print") {}]]
        case .icon:
            [
                [.icon("Rename", .edit) {}, .icon("Duplicate", .copy, isEnabled: isSecondEnabled) {}, .icon("Move to folder", .folder) {}],
                [.icon("Share", .share) {}],
            ]
        case .checked:
            [["Nearest first", "Newest first", "By name"].map { label in
                .checked(label, isOn: label == order, isEnabled: isSecondEnabled || label != "Newest first") { select(label) }
            }]
        case .danger:
            [[.icon("Rename", .edit) {}, .icon("Share", .share, isEnabled: isSecondEnabled) {}], [.danger("Delete", glyph: .trash) {}]]
        }
    }
}

private struct MenuSpecimens: View {
    var body: some View {
        SpecimenSection("Closed, tap to open") {
            SpecimenFlow {
                ForEach(DSMenu.Item.Variant.allCases, id: \.self) { variant in
                    Specimen(variant.rawValue) { MenuTrigger(variant: variant) }
                }
            }
        }
        SpecimenSection("Open") {
            MenuFrame { MenuSample(variant: .danger).menu }
        }
        SpecimenSection("Open, by item") {
            ForEach(DSMenu.Item.Variant.allCases, id: \.self) { variant in
                Specimen(variant.rawValue) { MenuSample(variant: variant).menu }
            }
        }
        SpecimenSection("States of the second item") {
            Specimen("pressed") { MenuSample(variant: .icon).menu.dsPreviewState(.pressed) }
            Specimen("focused") { MenuSample(variant: .icon).menu.dsPreviewState(.focused) }
            Specimen("disabled") { MenuSample(variant: .icon, isSecondEnabled: false).menu }
        }
    }
}

/// A menu under the button of the screen's top bar.
private struct MenuFrame<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        OverlayFrame(height: 320) {
            content
                .padding(.top, theme.size.controlLg + theme.space.lg)
                .padding(.trailing, theme.space.screen)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topTrailing)
        }
    }
}

private struct MenuTrigger: View {
    let variant: DSMenu.Item.Variant
    @State private var isOpen = false
    @State private var order = "Nearest first"

    var body: some View {
        DSButton(variant == .checked ? "Sort" : "Actions", emphasis: .secondary) { isOpen = true }
            .dsMenu(isPresented: $isOpen, sections: MenuSample(variant: variant, order: order) { order = $0 }.sections, dismissLabel: "Close")
    }
}

// MARK: Tooltip

private struct TooltipSpecimens: View {
    @State private var isShown = false
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Shown") {
            ForEach(DSTooltip.Edge.allCases, id: \.self) { edge in
                Specimen(edge.rawValue) {
                    SpecimenFrame(height: 140) {
                        VStack(spacing: theme.space.xs) {
                            if edge == .above { DSTooltip("Mark as favourite") }
                            star
                            if edge == .below { DSTooltip("Mark as favourite") }
                        }
                        .frame(maxHeight: .infinity)
                    }
                }
            }
        }
        SpecimenSection("Hidden, hold or point at one") {
            SpecimenFlow {
                ForEach(DSTooltip.Edge.allCases, id: \.self) { edge in
                    Specimen(edge.rawValue) { star.dsTooltip("Mark as favourite", edge: edge) }
                }
            }
        }
        SpecimenSection("Opened by a button") {
            DSButton(isShown ? "Hide the hint" : "Show the hint", emphasis: .secondary) { isShown.toggle() }
                .dsTooltip("This hint stays until you tap again", edge: .below, isPresented: $isShown)
        }
        SpecimenSection("Long text") {
            DSTooltip("A hint that needs more than one line stops growing here and wraps")
        }
    }

    private var star: some View { DSIconButton(.star, accessibilityLabel: "Favourite") {} }
}
