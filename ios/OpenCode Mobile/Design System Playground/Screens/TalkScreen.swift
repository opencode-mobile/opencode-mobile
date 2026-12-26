import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Follows the layout of Hex Code's home screen while it waits for an approval.
struct TalkScreen: View {
    @State private var asksPermission = false
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold(placement: .center) {
            VStack(alignment: .leading, spacing: theme.space.xl) {
                ScreenColumn {
                    DSText("Waiting for you · Login screen rewrite", role: .caption, tone: .subtle)
                    DSText("The auth tests need a clean database. Waiting for your approval.", role: .display)
                    DSText("Next: Then run the auth tests.", tone: .muted)
                }
                DSMeter("4 of 4 · Auth tests", value: 0.75, kind: .segments, segments: 4, valueText: "")
                DSSplitRow(endGap: .tight) {
                    DSStatusLabel("1 running", tone: .success)
                    DSLink("Details", emphasis: .quiet, trailingIcon: .chevronRight) { notices.tap("Details") }
                } end: {
                    DSIcon(.refresh, size: .small, tone: .muted)
                    DSText("now", role: .code, tone: .subtle)
                }
                DSInlineNotice(
                    title: "Approval needed", body: "bun run db:reset, bun test auth", tone: .warning, action: .link, actionLabel: "Review"
                ) { asksPermission = true }
            }
        } topBar: {
            DSTopBar("Needs input", status: .warning, actions: [
                DSBarAction(.target, label: "Goal") { notices.tap("Goal") },
                DSBarAction(.settings, label: "Settings") { notices.tap("Settings") },
            ])
        } bottomBar: {
            DSToolbar(accessibilityLabel: "Talk") {
                DSIconButton(.paperclip, accessibilityLabel: "Attach", emphasis: .tertiary) { notices.tap("Attach") }
                DSFloatingActionButton(.mic, labelContent: "Hold to talk", label: .extended, width: .fill) { notices.tap("Hold to talk") }
                DSIconButton(.stop, glyphFill: .solid, accessibilityLabel: "Stop", emphasis: .danger) { notices.tap("Stop") }
            }
        } floating: {
            DSSnackbarHost(notices.host)
        }
        .dsBottomSheet(
            isPresented: $asksPermission, title: "Permission requested", leadingAction: DSOverlayAction("Deny", emphasis: .danger),
            actions: [DSOverlayAction("Always", emphasis: .secondary), DSOverlayAction("Allow once")], dismissLabel: "Close"
        ) {
            PermissionRequest {
                asksPermission = false
                notices.tap("Say what to do instead")
            }
        }
        .onAppear { asksPermission = model.overlay == SampleOverlay.bottomSheet.rawValue }
    }
}

/// What the sheet asks. Its three answers only close it.
private struct PermissionRequest: View {
    let onSpeak: () -> Void

    var body: some View {
        ScreenGroup {
            DSText("Run a command", tone: .muted)
            DSCodeSnippet("bun run db:reset\nbun test auth", kind: .block, copyLabel: "Copy", copiedLabel: "Copied")
            DSText("Always allows bun * in this project, from now on.", role: .caption, tone: .subtle)
            DSActionTile(.mic, label: "Say what to do instead", layout: .inline) { onSpeak() }
        }
    }
}
