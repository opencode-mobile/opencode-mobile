import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The head, the foot and the edges of a Bottom Sheet and a Modal.
extension OverlaysPages {
    static let sheetParts: [ExtraBlock] = [
        ExtraBlock(
            "head",
            ExtraItem("a close button", isWide: true) { sheet(headEnd: [close]) },
            ExtraItem("both ends", isWide: true) { sheet(headStart: DSBarAction(.arrowLeft, label: "Back") {}, headEnd: [DSBarAction(.share, label: "Share") {}, close]) },
            ExtraItem("a Button", isWide: true) {
                OverlayFrame { DSBottomSheet("Sort places", dismissLabel: "Close") { SheetRows() } headEndContent: { DSButton("Reset", emphasis: .secondary, size: .compact) {} } }
            }
        ),
        ExtraBlock("foot", ExtraItem("a row over the actions", isWide: true) {
            OverlayFrame {
                DSBottomSheet("Sort places", headEnd: [close], actions: [DSOverlayAction("Done")], dismissLabel: "Close") { SheetRows() } foot: { FootChoice() }
            }
        }),
        ExtraBlock("without a title", ExtraItem("accessibilityLabel", isWide: true) {
            OverlayFrame { DSBottomSheet("", accessibilityLabel: "Add something", edge: .floating, dismissLabel: "Close") { SheetRows() } }
        }),
        ExtraBlock("aboveBar, try it", ExtraItem(isWide: true) { SheetOverBar() }),
    ]

    static let modalParts = ExtraBlock(
        "head and foot",
        ExtraItem("two actions", isWide: true) {
            OverlayFrame {
                DSModal("New trip", leadingLabel: "Close", headEnd: [DSBarAction(.share, label: "Share") {}, DSBarAction(.more, label: "More") {}]) { DSText("Where shall we go?") }
            }
        },
        ExtraItem("a foot", isWide: true) {
            OverlayFrame { DSModal("New trip", leadingLabel: "Close", actions: [DSOverlayAction("Create trip")]) { DSText("Where shall we go?") } foot: { FootChoice() } }
        }
    )

    private static var close: DSBarAction { DSBarAction(.close, label: "Close", emphasis: .secondary) {} }

    static func sheet(edge: DSBottomSheetEdge = .attached, headStart: DSBarAction? = nil, headEnd: [DSBarAction] = []) -> some View {
        OverlayFrame {
            DSBottomSheet("Sort places", edge: edge, headStart: headStart, headEnd: headEnd, actions: [DSOverlayAction("Done")], dismissLabel: "Close") { SheetRows() }
        }
    }
}

struct SheetRows: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.md) {
            ForEach(["Nearest first", "Newest first", "By name"], id: \.self) { DSText($0) }
        }
    }
}

private struct FootChoice: View {
    @SpecimenValue private var isOn = true
    var body: some View {
        HStack {
            DSText("Remember this")
            Spacer(minLength: 0)
            DSSwitch(isOn: $isOn, accessibilityLabel: "Remember this")
        }
    }
}

/// A sheet over a page whose Tab Bar still works: a tap there closes the sheet and goes on.
private struct SheetOverBar: View {
    @State private var isOpen = false
    @State private var place = "map"
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenFrame(height: 560) {
            DSScreenScaffold {
                VStack(alignment: .leading, spacing: theme.space.lg) {
                    DSButton("Sort places", emphasis: .secondary) { isOpen = true }
                        .dsBottomSheet(
                            isPresented: $isOpen, title: "Sort places", edge: .aboveBar, headEnd: [DSBarAction(.close, label: "Close") { isOpen = false }],
                            dismissLabel: "Close"
                        ) { SheetRows() }
                    ForEach(["Harbour walk", "Lighthouse", "Market hall", "Old mill"], id: \.self) { DSText($0) }
                }
            } topBar: {
                DSTopBar(place == "map" ? "Places" : place == "walks" ? "Walks" : "Friends")
            } bottomBar: {
                DSTabBar([
                    DSTabBarItem(id: "map", glyph: .pin, label: "Places"), DSTabBarItem(id: "walks", glyph: .star, label: "Walks"),
                    DSTabBarItem(id: "friends", glyph: .users, label: "Friends"),
                ], selection: $place)
            }
        }
    }
}
