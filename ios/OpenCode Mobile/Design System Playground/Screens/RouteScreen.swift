import DesignSystemKit
import SwiftUI

struct RouteScreen: View {
    var body: some View {
        RoutePage {
            DSIconButton(.share, accessibilityLabel: "Share", emphasis: .tertiary, size: .compact) {}
            DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary, size: .compact) {}
        }
    }
}

/// The route screen with its bar actions, and what floats over it, left open.
struct RoutePage<Actions: View, Floating: View>: View {
    var onSave: () -> Void = {}
    @ViewBuilder let actions: Actions
    @ViewBuilder let floating: Floating

    init(onSave: @escaping () -> Void = {}, @ViewBuilder actions: () -> Actions, @ViewBuilder floating: () -> Floating = { EmptyView() }) {
        self.onSave = onSave
        self.actions = actions()
        self.floating = floating()
    }

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                SamplePicture.wide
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
            DSTopBar("Morning walk", leading: .back, leadingLabel: "Back", actionsContent: { actions })
        } bottomBar: {
            DSToolbar(accessibilityLabel: "Route actions") {
                DSButtonGroup([
                    DSButtonGroupItem("Save for later", emphasis: .secondary, action: onSave),
                    DSButtonGroupItem("Start walk", leadingIcon: .play) {},
                ], distribution: .fill)
            }
        } floating: {
            floating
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
