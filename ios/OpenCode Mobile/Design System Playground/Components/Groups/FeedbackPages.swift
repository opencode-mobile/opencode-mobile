import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `feedback` group, by catalogue id.
enum FeedbackPages {
    static let pages: [String: SpecimenPage] = [
        "spinner": SpecimenPage(settings: [
            ExtraBlock("spinner", setting: "kind", ["ring", "dots", "bars", "system"]) { DSSpinner(size: .xl, tone: .muted) },
            ExtraBlock("spinner", setting: "track", ["none", "borderSoft"]) { DSSpinner(size: .xl, tone: .muted).specimenSettings("spinner", ["kind": "ring"]) },
        ]) { DSSpinner(size: $0.variant("size"), tone: $0.variant("tone")) },
        "progressBar": .wide(extra: [ExtraBlock("value", bar(0), bar(0.08), bar(0.5), bar(1))], settings: [
            ExtraBlock("progressBar", setting: "segment", ["wide", "narrow"], isWide: true) { DSProgressBar(kind: .indeterminate, accessibilityLabel: "Upload") },
            ExtraBlock("progressBar", setting: "travel", ["eased", "even"], isWide: true) { DSProgressBar(kind: .indeterminate, accessibilityLabel: "Upload") },
        ]) { props in
            DSProgressBar(
                value: 0.64, kind: props.variant("kind"), tone: props.variant("tone"), isComplete: props.state == "complete",
                accessibilityLabel: "Upload"
            )
        },
        "progressRing": SpecimenPage(extra: [
            ExtraBlock(
                "diameter: 20",
                ExtraItem("determinate") { DSProgressRing(value: 0.64, diameter: 20, tone: .warning, isDecorative: true) },
                ExtraItem("indeterminate") { DSProgressRing(kind: .indeterminate, diameter: 20, tone: .muted, isDecorative: true) }
            ),
        ]) { DSProgressRing(value: 0.64, label: "Synced", size: $0.variant("size"), isComplete: $0.state == "complete") },
        "inlineNotice": .wide(extra: [
            ExtraBlock(
                "emphasis: solid",
                ExtraItem("with a button", isWide: true) {
                    Dismissable { dismiss in
                        DSInlineNotice(
                            title: "Upload failed", body: "Check the connection and try again.", tone: .danger, emphasis: .solid, action: .button,
                            actionLabel: "Try again", isDismissible: true, dismissLabel: "Dismiss", onDismiss: dismiss
                        )
                    }
                },
                ExtraItem("with a link", isWide: true) {
                    DSInlineNotice(
                        title: "Backup finished", body: "Twelve photos were added to the album.", tone: .neutral, emphasis: .solid, action: .link,
                        actionLabel: "Show album"
                    )
                }
            ),
            ExtraBlock(
                "dismissible",
                ExtraItem("with a link", isWide: true) {
                    Dismissable { dismiss in
                        DSInlineNotice(
                            title: "Backup finished", body: "Twelve photos were added to the album.", action: .link, actionLabel: "Show album",
                            isDismissible: true, dismissLabel: "Dismiss", onDismiss: dismiss
                        )
                    }
                },
                ExtraItem("with a button", isWide: true) {
                    Dismissable { dismiss in
                        DSInlineNotice(
                            title: "Storage is almost full", body: "Remove old files to keep saving.", tone: .warning, action: .button,
                            actionLabel: "Clean up", isDismissible: true, dismissLabel: "Dismiss", onDismiss: dismiss
                        )
                    }
                }
            ),
            ExtraBlock("actionContent", ExtraItem("under the words", isWide: true) { ownAction }, ExtraItem("actionPlace: end", isWide: true) {
                ownAction.specimenSettings("inlineNotice", ["actionPlace": "end", "accent": "none"])
            }),
            ExtraBlock(
                "actionOverflow", overflowing("under"), overflowing("squeeze"), overflowing("halves")
            ),
            ExtraBlock("media", ExtraItem(isWide: true) {
                Dismissable { dismiss in
                    DSInlineNotice(
                        body: "See which friends are already here.", tone: .neutral, media: .sample(.five), action: .link,
                        actionLabel: "Look them up", isDismissible: true, dismissLabel: "Dismiss", onDismiss: dismiss
                    )
                }
            }),
        ], settings: [
            ExtraBlock("inlineNotice", setting: "fill", ["surface", "tonal", "tint"], isWide: true) { danger },
            ExtraBlock("inlineNotice", setting: "bodyColor", ["text", "tone"], isWide: true) { danger },
        ]) { props in
            let action: DSInlineNotice.Action = props.variant("action")
            Dismissable { dismiss in
                DSInlineNotice(
                    title: "Backup finished", body: "Twelve photos were added to the album.", tone: props.variant("tone"),
                    emphasis: props.variant("emphasis"), action: action, actionLabel: action == .dismiss ? "Dismiss" : "Show album",
                    onAction: { if action == .dismiss { dismiss() } }
                )
            }
        },
        "banner": .wide { props in
            let action: DSBanner.Action = props.variant("action")
            Dismissable { dismiss in
                DSBanner(
                    "A new version is ready to install.", tone: props.variant("tone"), action: action,
                    actionLabel: action == .dismiss ? "Dismiss" : "Update", onAction: { if action == .dismiss { dismiss() } }
                )
            }
        },
        "snackbar": snackbar,
        "emptyState": .wide(extra: [
            ExtraBlock("two actions", ExtraItem("secondaryAction", isWide: true) { twoActions }),
            ExtraBlock("glyph: none", ExtraItem(isWide: true) { DSEmptyState(title: "Nothing here yet", body: "Trips you save show up in this list.", showsGlyph: false) }),
        ], settings: [
            ExtraBlock("emptyState", setting: "actionWidth", ["hug", "fill"], isWide: true) { twoActions },
            ExtraBlock("emptyState", setting: "iconSize", ["iconLg", "controlMd"], isWide: true) { EmptyStateSample(kind: .empty) },
        ]) { EmptyStateSample(kind: $0.variant("kind")) },
        "statusStack": .wide(settings: [
            ExtraBlock("statusStack", setting: "collapsed", ["list", "pile"], isWide: true) { StackSample() },
        ]) { StackSample(isExpanded: $0.state == "expanded") },
        "pullToRefresh": .wide(settings: [
            ExtraBlock("pullToRefresh", setting: "placement", ["push", "over"], isWide: true) { PullSample().dsPreviewState(.refreshing) },
            ExtraBlock("pullToRefresh", setting: "indicator", ["spinner", "arrow"], isWide: true) { PullSample().dsPreviewState(.pulling).isPicture() },
            ExtraBlock("pullToRefresh", setting: "color", ["text", "accent"], isWide: true) { PullSample().dsPreviewState(.refreshing) },
            ExtraBlock("elevation", disc("none"), disc("low"), disc("high")),
        ]) { _ in PullSample() },
        "statusLabel": SpecimenPage(settings: [
            ExtraBlock("statusLabel", setting: "gap", ["xs", "sm"]) { DSStatusLabel("Connected", tone: .success).specimenSettings("statusLabel", ["marker": "dot"]) },
            ExtraBlock("statusLabel", setting: "color", ["text", "textMuted"]) { DSStatusLabel("Connected", tone: .success).specimenSettings("statusLabel", ["marker": "dot"]) },
        ]) { props in
            let label = ["neutral": "Paused", "success": "Connected", "warning": "Slow connection", "danger": "Offline"][props["tone"]] ?? "Connecting"
            DSStatusLabel(label, tone: props.variant("tone"))
        },
    ]

    private static var danger: some View { DSInlineNotice(title: "Upload failed", body: "Check the connection and try again.", tone: .danger) }

    private static var ownAction: some View {
        DSInlineNotice(body: "Twelve photos wait for Wi-Fi.", tone: .neutral, actionContent: { DSButton("Send now", emphasis: .tertiary, size: .compact) {} })
    }

    /// Too narrow for the longest word beside the action.
    private static func overflowing(_ word: String) -> ExtraItem {
        ExtraItem(word, isWide: true) {
            DSInlineNotice(body: "Waiting for harbourmaster.example.com", tone: .neutral, actionContent: { DSButton("Send reminder now", emphasis: .tertiary, size: .compact) {} })
                .frame(width: 240)
                .specimenSettings("inlineNotice", ["actionPlace": "end", "accent": "none", "actionOverflow": word])
        }
    }

    private static var twoActions: some View {
        DSEmptyState(kind: .error, title: "Could not load trips", body: "The list did not arrive.", actionLabel: "Try again", secondaryAction: "Change the server")
    }

    private static func disc(_ elevation: String) -> ExtraItem {
        ExtraItem(elevation, isWide: true) {
            PullSample().dsPreviewState(.refreshing).specimenSettings("pullToRefresh", ["placement": "over", "elevation": elevation])
        }
    }

    private static func bar(_ value: Double) -> ExtraItem {
        ExtraItem(value.formatted(.percent), isWide: true) { DSProgressBar(value: value, accessibilityLabel: "Upload") }
    }

    private static let snackbar = SpecimenPage(usualState: "shown", isWide: { $0.state != "shown" }, extra: [
        ExtraBlock("over a screen", ExtraItem("shown", isWide: true) {
            SnackbarFrame { DSSnackbar("Moved to the archive", action: .button, actionLabel: "Undo") }
        }),
        ExtraBlock("open it", ExtraItem(isWide: true) { LiveSnackbar() }),
    ], settings: [
        ExtraBlock(glass: "snackbar", needs: ["fill": "surface"]) { DSSnackbar("Moved to the archive", action: .button, actionLabel: "Undo").overBackdrop("snackbar") },
    ]) { props in
        let phase = DSSnackbar.Phase(rawValue: props.state) ?? .shown
        let bar = DSSnackbar(
            "Moved to the archive", tone: props.variant("tone"), action: props.variant("action"), actionLabel: "Undo", phase: phase
        )
        if phase == .shown { bar.overBackdrop("snackbar") } else { SnackbarFrame { bar } }
    }
}

/// A message that goes away when it is dismissed, and a button to get it back.
private struct Dismissable<Content: View>: View {
    @ViewBuilder let content: (@escaping () -> Void) -> Content
    @SpecimenValue private var isShown = true

    var body: some View {
        if isShown { content { isShown = false } } else { DSButton("Show again", emphasis: .secondary) { isShown = true } }
    }
}

private struct SnackbarFrame<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenFrame(height: 280) {
            SpecimenScreen().accessibilityHidden(true).overlay(alignment: .bottom) { content.padding(theme.space.lg) }
        }
    }
}

/// A small page that shows real snackbars at its bottom edge, one after another.
private struct LiveSnackbar: View {
    @State private var messages = DSSnackbarHostState()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenFrame(height: 280) {
            VStack(alignment: .leading, spacing: theme.space.md) {
                button("Show neutral") { await messages.show("Moved to the archive", actionLabel: "Undo") }
                button("Show success") { await messages.show("Link copied", tone: .success) }
                button("Show danger") { await messages.show("Could not save", tone: .danger, actionLabel: "Retry") }
            }
            .padding(theme.space.lg)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .dsSnackbarHost(messages)
        }
    }

    private func button(_ label: String, show: @escaping @MainActor () async -> Bool) -> some View {
        DSButton(label, emphasis: .secondary, size: .compact) { Task { _ = await show() } }
    }
}

private struct EmptyStateSample: View {
    let kind: DSEmptyState.Kind

    var body: some View {
        switch kind {
        case .empty: DSEmptyState(title: "Nothing here yet", body: "Trips you save show up in this list.", actionLabel: "Add a trip")
        case .error:
            DSEmptyState(
                kind: .error, title: "Could not load trips", body: "The list did not arrive. Check the connection and try again.",
                actionLabel: "Try again"
            )
        case .noResults:
            DSEmptyState(kind: .noResults, title: "No matches", body: "Try a shorter word or remove a filter.", actionLabel: "Clear search")
        }
    }
}

/// Notices that go away one by one, and a button to get them back.
private struct StackSample: View {
    @SpecimenValue private var isExpanded: Bool
    @SpecimenValue private var dismissed: Set<String> = []

    init(isExpanded: Bool = false) { _isExpanded = SpecimenValue(wrappedValue: isExpanded) }

    private static let notices: [(tone: DSMessageTone, title: String, body: String)] = [
        (.info, "Maps update on Wi-Fi only", "You can change this in Settings."),
        (.danger, "Upload failed", "Check the connection and try again."),
        (.warning, "Storage is almost full", "Remove old files to keep saving."),
        (.neutral, "Quiet hours are on", "Alerts start again at eight."),
    ]

    var body: some View {
        let left = Self.notices.filter { !dismissed.contains($0.title) }
        if left.isEmpty {
            DSButton("Show again", emphasis: .secondary) { dismissed = [] }
        } else {
            DSStatusStack(
                notices: left.map { notice in
                    DSStatusStackNotice(id: notice.title, DSInlineNotice(
                        title: notice.title, body: notice.body, tone: notice.tone, isDismissible: true, dismissLabel: "Dismiss",
                        onDismiss: { dismissed.insert(notice.title) }
                    ))
                },
                visible: 2, isExpanded: $isExpanded, accessibilityLabel: "Notices", moreLabel: { "\($0) more" }, lessLabel: "Show less"
            )
        }
    }
}

/// A small page that can be pulled down.
private struct PullSample: View {
    @Environment(\.dsTheme) private var theme

    private static let places = ["Harbour walk", "Lighthouse", "Market hall", "Old mill", "Rose garden", "Ferry pier", "Boathouse", "Hill path"]

    var body: some View {
        SpecimenFrame(height: 280) {
            VStack(spacing: 0) {
                DSTopBar("Places")
                ScrollView {
                    DSPullToRefresh(refreshLabel: "Refresh", refreshingLabel: "Refreshing") {
                        // The frame may go away meanwhile, and then nobody waits for the end.
                        try? await Task.sleep(for: .seconds(1.5))
                    } content: {
                        VStack(alignment: .leading, spacing: theme.space.lg) { ForEach(Self.places, id: \.self) { DSText($0) } }
                            .padding(theme.space.screen)
                    }
                }
            }
        }
    }
}
