import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Modal, Popover, Context Menu and Image Viewer.
extension OverlaysPages {
    static let panels: [String: SpecimenPage] = [
        "modal": SpecimenPage(isWide: { $0.state != "closed" }, extra: [
            ExtraBlock(
                "action",
                ExtraItem("a Button", isWide: true) { OverlayFrame { saveModal } },
                ExtraItem("an Icon Button", isWide: true) {
                    OverlayFrame { DSModal("New trip", leadingLabel: "Close", barAction: DSBarAction(.send, label: "Send") {}) { TripForm() } }
                }
            ),
            modalParts,
        ], settings: [
            ExtraBlock("modal", setting: "padX", ["md", "screen", "xl"], isWide: true) { OverlayFrame { tripModal(.close) } },
            ExtraBlock("modal", setting: "cover", ["full", "card"], isWide: true) { OverlayFrame { tripModal(.close) } },
            ExtraBlock("modal", setting: "fill", ["bg", "surface"], isWide: true) { OverlayFrame { tripModal(.close) } },
            ExtraBlock("modal", setting: "titleText", ["auto", "heading", "bodyStrong", "label"], isWide: true) { OverlayFrame { tripModal(.close) } },
            ExtraBlock("modal", setting: "titleAlign", ["start", "center"], isWide: true) { OverlayFrame { saveModal } },
        ]) { props in
            let leading: DSModalLeading = props.variant("leading")
            if props.state == "closed" { ModalTrigger(leading: leading) } else { OverlayFrame { tripModal(leading) } }
        },
        "popover": SpecimenPage(isWide: { $0.state != "closed" }, settings: [
            ExtraBlock(glass: "popover", needs: ["arrow": "true"], isWide: true) { StreakFrame() },
            ExtraBlock("popover", setting: "arrow", ["false", "true"], isWide: true) { StreakFrame() },
            ExtraBlock("arrow, above, end", ExtraItem("true", isWide: true) {
                StreakFrame(edge: .above, align: .end).specimenSettings("popover", ["arrow": "true"])
            }),
        ]) { props in
            if props.state == "closed" {
                StreakTrigger(edge: props.variant("edge"), align: props.variant("align"))
            } else {
                StreakFrame(edge: props.variant("edge"), align: props.variant("align"))
            }
        },
        "contextMenu": .wide(settings: [
            ExtraBlock(glass: "menu", isWide: true) { WalkFrame() },
            ExtraBlock("contextMenu", setting: "lift", ["raised", "none"], isWide: true) { WalkFrame() },
        ]) { if $0.state == "closed" { walk.dsContextMenu(walkMenu, accessibilityHint: "Has more actions", dismissLabel: "Close") } else { WalkFrame() } },
        "imageViewer": SpecimenPage(isWide: { $0.state != "closed" }, settings: [
            ExtraBlock("imageViewer", setting: "mode", ["dark", "theme"], isWide: true) { ViewerFrame() },
            ExtraBlock("imageViewer", setting: "position", ["count", "indicator"], isWide: true) { ViewerFrame() },
        ]) { props in if props.state == "closed" { ViewerTrigger() } else { ViewerFrame(isZoomed: props.state == "zoomed") } },
    ]

    private static func tripModal(_ leading: DSModalLeading) -> some View {
        DSModal("New trip", leading: leading, leadingLabel: "Close", actions: [DSOverlayAction("Create trip")]) { TripForm() }
    }

    private static var saveModal: some View {
        DSModal("New trip", leadingLabel: "Close", action: { DSButton("Save", size: .compact) {} }, content: { TripForm() })
    }

    fileprivate static let walkMenu: [[DSMenu.Item]] = [[.icon("Share", .share) {}], [.danger("Remove", glyph: .trash) {}]]

    fileprivate static var walk: some View {
        DSListItem("Harbour walk", subtitle: "Two hours, mostly flat", lines: .two, leading: .icon, action: {}, leadingContent: { DSIcon(.pin) })
    }
}

// MARK: Modal

private struct TripForm: View {
    @SpecimenValue private var name = ""
    @SpecimenValue private var note = ""
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.lg) {
            DSFormField("Name") { DSTextInput(text: $name, placeholder: "Weekend at the lake") }
            DSFormField("Note", requirement: .optional, requirementLabel: "Optional") { DSTextArea(text: $note, placeholder: "Add a note") }
        }
    }
}

private struct ModalTrigger: View {
    let leading: DSModalLeading
    @SpecimenValue private var isOpen = false

    var body: some View {
        DSButton("New trip", emphasis: .secondary) { isOpen = true }
            .dsModal(
                isPresented: $isOpen, title: "New trip", leading: leading, leadingLabel: leading == .back ? "Back" : "Close",
                actions: [DSOverlayAction("Create trip")]
            ) { TripForm() }
    }
}

// MARK: Popover

private struct StreakText: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.xs) {
            DSText("Weekly streak", role: .bodyStrong)
            DSText("Walk on five days of a week to keep it going.", role: .caption, tone: .muted)
            DSLink("How it is counted") {}
        }
    }
}

private struct StreakTrigger: View {
    let edge: DSPopoverEdge
    let align: DSPopoverAlign
    @SpecimenValue private var isOpen = false

    var body: some View {
        DSIconButton(.info, accessibilityLabel: "About the streak") { isOpen = true }
            .dsPopover(isPresented: $isOpen, label: "About the streak", edge: edge, align: align, dismissLabel: "Close") { StreakText() }
    }
}

private struct StreakFrame: View {
    var edge = DSPopoverEdge.below
    var align = DSPopoverAlign.start
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSPopover("About the streak", edge: edge, align: align) {
            DSIconButton(.info, accessibilityLabel: "About the streak") {}
        } content: {
            StreakText()
        }
        .overBackdrop("popover", isWide: true)
        .padding(.vertical, theme.space.xl)
        .padding(.horizontal, theme.space.screen)
        .frame(maxWidth: .infinity)
        .background(theme.colors.bg)
        .dsBox(DSBox(theme.fill(.outline), radius: theme.component("surface").radius("radius")))
    }
}

// MARK: Context Menu

private struct WalkFrame: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenFrame(height: 320) {
            SpecimenScreen().accessibilityHidden(true).overlay(alignment: .top) {
                DSContextMenu(OverlaysPages.walkMenu) { OverlaysPages.walk.background(theme.colors.bg) }
                    .padding(.horizontal, theme.space.sm)
                    .padding(.top, theme.size.controlLg + theme.space.lg)
            }
        }
    }
}

// MARK: Image Viewer

private enum ViewerSample {
    static let pictures = [
        DSViewerPicture(.sample(.one), label: "Hills under a low sun"), DSViewerPicture(.sample(.three), label: "The shore at dusk"),
        DSViewerPicture(.sample(.five), label: "Lit windows in town"),
    ]
    static let labels = DSImageViewerLabels(
        close: "Close", zoomIn: "Zoom in", zoomOut: "Zoom out", previous: "Previous", next: "Next", position: { "\($0) of \($1)" }
    )
}

private struct ViewerTrigger: View {
    @SpecimenValue private var isOpen = false
    @SpecimenValue private var current = 0

    var body: some View {
        DSButton("Show photos", emphasis: .secondary) { isOpen = true }
            .dsImageViewer(isPresented: $isOpen, title: "Photos", pictures: ViewerSample.pictures, current: $current, labels: ViewerSample.labels)
    }
}

private struct ViewerFrame: View {
    var isZoomed = false
    @SpecimenValue private var current = 0

    var body: some View {
        SpecimenFrame(height: 480) {
            DSImageViewer("Photos", pictures: ViewerSample.pictures, current: $current, labels: ViewerSample.labels, isZoomed: isZoomed)
        }
    }
}
