import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `overlays` group, by catalogue id. Closed is a button that opens the real overlay; the other
/// states are drawn in place, over a piece of a screen.
enum OverlaysPages {
    static let pages: [String: SpecimenPage] = [
        "bottomSheet": SpecimenPage(isWide: { $0.state != "closed" }, extra: [
            ExtraBlock("leadingAction", ExtraItem(isWide: true) {
                OverlayFrame {
                    DSBottomSheet(
                        "Sort places", leadingAction: DSOverlayAction("Reset", emphasis: .danger),
                        actions: [DSOverlayAction("Cancel", emphasis: .secondary), DSOverlayAction("Apply")], dismissLabel: "Close"
                    ) { SheetSample() }
                }
            }),
        ] + sheetParts, settings: [
            ExtraBlock("bottomSheet", setting: "padX", ["md", "screen", "xl"], isWide: true) { sheet() },
            ExtraBlock("bottomSheet", setting: "inset", ["xs", "sm", "lg"], isWide: true) { sheet(edge: .floating) },
            ExtraBlock("bottomSheet", setting: "foot", ["edge", "clear"], isWide: true) { sheet(edge: .floating) },
            ExtraBlock(glass: "bottomSheet", isWide: true) {
                OverlayFrame { DSBottomSheet("Sort places", actions: [DSOverlayAction("Done")], dismissLabel: "Close") { SheetSample() } }
            },
        ]) { props in
            let detent: DSBottomSheetDetent = props.variant("detent")
            if props.state == "closed" {
                SheetTrigger(detent: detent)
            } else {
                OverlayFrame { DSBottomSheet("Sort places", detent: detent, edge: props.variant("edge"), actions: [DSOverlayAction("Done")], dismissLabel: "Close") { SheetSample() } }
            }
        },
        "dialog": SpecimenPage(isWide: { $0.state != "closed" }, extra: [
            ExtraBlock(
                "leadingAction", ExtraItem(isWide: true) { discard() },
                ExtraItem("too long for one line", isWide: true) { discard("Throw the changes away") }
            ),
        ], settings: [
            ExtraBlock("dialog", setting: "actions", ["row", "stack"], isWide: true) { discard() },
        ]) { props in
            let sample = DialogSample.of(props.variant("kind"))
            if props.state == "closed" { DialogTrigger(sample: sample) } else { OverlayFrame(height: 400) { sample.dialog } }
        },
        // Pressed and disabled are the second item's.
        "menu": SpecimenPage(isWide: { $0.state != "closed" }, ownStates: ["disabled"], extra: [
            ExtraBlock("open, by item", openMenu(.plain), openMenu(.icon), openMenu(.checked), openMenu(.danger)),
        ], settings: [
            ExtraBlock(glass: "menu", isWide: true) { MenuFrame { MenuSample(variant: .icon).menu } },
        ]) { props in
            let item: DSMenu.Item.Variant = props.variant("item")
            if props.state == "closed" {
                MenuTrigger(variant: item)
            } else {
                MenuFrame { MenuSample(variant: item, isSecondEnabled: props.state != "disabled").menu }
            }
        },
        "tooltip": SpecimenPage(isWide: { $0.state == "shown" }) { props in
            let edge: DSTooltip.Edge = props.variant("edge")
            if props.state == "shown" { TooltipFrame(edge: edge) } else { Star().dsTooltip("Mark as favourite", edge: edge) }
        },
    ].merging(panels) { first, _ in first }

    private static func discard(_ label: String = "Discard") -> some View {
        OverlayFrame(height: 400) {
            DSDialog(
                "Leave without saving?", message: "The changes to this trip are not saved yet.", kind: .confirm,
                leadingAction: DSOverlayAction(label, emphasis: .danger), actions: [DSOverlayAction("Stay"), DSOverlayAction("Save")], dismissLabel: "Close"
            )
        }
    }

    private static func openMenu(_ item: DSMenu.Item.Variant) -> ExtraItem {
        ExtraItem(item.rawValue, isWide: true) { MenuFrame { MenuSample(variant: item).menu } }
    }
}

/// An open overlay over a screen.
struct OverlayFrame<Overlay: View>: View {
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

private struct SheetTrigger: View {
    let detent: DSBottomSheetDetent
    @SpecimenValue private var isOpen = false

    var body: some View {
        DSButton("Open sheet", emphasis: .secondary) { isOpen = true }
            .dsBottomSheet(isPresented: $isOpen, title: "Sort places", detent: detent, actions: [DSOverlayAction("Done")], dismissLabel: "Close") {
                SheetSample()
            }
    }
}

// MARK: Dialog

private struct DialogSample {
    let kind: DSDialog.Kind
    let trigger: String
    let title: String
    let message: String
    let actions: [DSOverlayAction]

    static func of(_ kind: DSDialog.Kind) -> DialogSample {
        switch kind {
        case .alert:
            DialogSample(
                kind: kind, trigger: "Show alert", title: "Ferry cancelled",
                message: "The evening ferry does not run today. The next one leaves at seven tomorrow.", actions: [DSOverlayAction("OK")]
            )
        case .confirm:
            DialogSample(
                kind: kind, trigger: "Ask to confirm", title: "Leave without saving?", message: "The changes to this trip are not saved yet.",
                actions: [DSOverlayAction("Stay"), DSOverlayAction("Leave")]
            )
        case .destructive:
            DialogSample(
                kind: kind, trigger: "Delete trip", title: "Delete this trip?",
                message: "Its route, notes and photos go with it. This cannot be undone.",
                actions: [DSOverlayAction("Cancel"), DSOverlayAction("Delete")]
            )
        }
    }

    var dialog: DSDialog { DSDialog(title, message: message, kind: kind, actions: actions) }
}

private struct DialogTrigger: View {
    let sample: DialogSample
    @SpecimenValue private var isOpen = false

    var body: some View {
        DSButton(sample.trigger, emphasis: .secondary) { isOpen = true }
            .dsDialog(isPresented: $isOpen, title: sample.title, message: sample.message, kind: sample.kind, actions: sample.actions, dismissLabel: "Close")
    }
}

// MARK: Menu

private struct MenuSample {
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
    @SpecimenValue private var isOpen = false
    @SpecimenValue private var order = "Nearest first"

    var body: some View {
        DSButton(variant == .checked ? "Sort" : "Actions", emphasis: .secondary) { isOpen = true }
            .dsMenu(isPresented: $isOpen, sections: MenuSample(variant: variant, order: order) { order = $0 }.sections, dismissLabel: "Close")
    }
}

// MARK: Tooltip

private struct Star: View {
    var body: some View { DSIconButton(.star, accessibilityLabel: "Favourite") {} }
}

private struct TooltipFrame: View {
    let edge: DSTooltip.Edge
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenFrame(height: 140) {
            VStack(spacing: theme.space.xs) {
                if edge == .above { DSTooltip("Mark as favourite") }
                Star()
                if edge == .below { DSTooltip("Mark as favourite") }
            }
            .frame(maxHeight: .infinity)
        }
    }
}
