import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The page of the route and overlays screens, without what its buttons open.
struct RoutePage: View {
    let actions: [DSBarAction]
    let notices: ScreenNotices
    /// Where the notices show: the page's own place, or nil when what covers the page shows them.
    var host: DSSnackbarHostState?
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSImage(.sample(.one), ratio: .wide, accessibilityLabel: "Hills under a low sun")
                ScreenGroup {
                    DSText("Morning walk", role: .title)
                    DSStatusLabel("Open now", tone: .success)
                    TagRow([("Easy", .success), ("Dog friendly", .info)])
                }
                DSGrid {
                    DSStatTile(value: "4.2 km", label: "Distance")
                    DSStatTile(value: "42 min", label: "Time", trend: .up, delta: "3 min faster")
                }
                DSMeter("Shade", value: 0.6, kind: .segments)
                stops
                ScreenGroup {
                    DSSectionHeader("Details")
                    DSListGroup {
                        DSKeyValueRow("Surface", value: "Paved")
                        DSKeyValueRow("Climb", value: "38 m")
                        DSKeyValueRow("Best light", value: "Before nine")
                    }
                }
                DSAccordion([
                    DSAccordionItem("Getting there", content: "Tram 4 stops at the bridge. Bike racks are on the north side."),
                    DSAccordionItem("Accessibility", content: "Level paths and two benches."),
                ], group: .multiple, expandedLabel: "Expanded", collapsedLabel: "Collapsed", initiallyExpanded: ["Getting there"])
                DSCodeSnippet("trail://route/morning-walk", kind: .block, copyLabel: "Copy", copiedLabel: "Copied")
            }
        } topBar: {
            DSTopBar("Morning walk", leading: .back, leadingLabel: "Back", actions: actions) { model.open(page: nil) }
        } bottomBar: {
            DSToolbar(accessibilityLabel: "Route actions") {
                DSButtonGroup([
                    DSButtonGroupItem("Save for later", emphasis: .secondary, action: { notices.routeSaved() }),
                    DSButtonGroupItem("Start walk", leadingIcon: .play) { notices.tap("Start walk") },
                ], distribution: .fill)
            }
        } floating: {
            DSSnackbarHost(host ?? DSSnackbarHostState())
        }
    }

    private var stops: some View {
        ScreenGroup {
            DSSectionHeader("Stops")
            DSStepList([
                DSStep("Old bridge", state: .done),
                DSStep("Market square", state: .current),
                DSStep("Boathouse", state: .upcoming),
            ]) { state in
                switch state {
                case .done: "Done"
                case .current: "Current stop"
                case .upcoming: "Still to come"
                case .failed: "Skipped"
                }
            }
        }
    }
}
