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
        DSScreenScaffold {
            VStack(alignment: .leading, spacing: theme.space.xl) {
                ScreenColumn {
                    DSText("Waiting for you · Login screen rewrite", role: .caption, tone: .subtle)
                    DSText("The auth tests need a clean database. Waiting for your approval.", role: .display)
                    DSText("Next: Then run the auth tests.", tone: .muted)
                }
                DSMeter("4 of 4 · Auth tests", value: 0.75, kind: .segments, segments: 4, valueText: "")
                ScreenSplit {
                    HStack(spacing: theme.space.md) {
                        DSStatusLabel("1 running", tone: .success)
                        DSLink("Details", emphasis: .quiet, trailingIcon: .chevronRight) { notices.tap("Details") }
                    }
                } end: {
                    HStack(spacing: theme.space.xs) {
                        DSIcon(.refresh, size: .small, tone: .muted)
                        DSText("now", role: .code, tone: .subtle)
                    }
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
        // In the middle while it fits between the bars. A longer one starts at the top.
        .defaultScrollAnchor(.center, for: .alignment)
        .dsBottomSheet(isPresented: $asksPermission, title: "Permission requested", dismissLabel: "Close") {
            PermissionRequest { answer in
                asksPermission = false
                if let answer { notices.tap(answer) }
            }
        }
        .onAppear { asksPermission = model.overlay == SampleOverlay.bottomSheet.rawValue }
    }
}

/// What the sheet asks. The three answers only close it.
private struct PermissionRequest: View {
    /// Gets the label of what was tapped when that is worth a notice.
    let onAnswer: (String?) -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ScreenGroup {
            DSText("Run a command", tone: .muted)
            DSCodeSnippet("bun run db:reset\nbun test auth", kind: .block, copyLabel: "Copy", copiedLabel: "Copied")
            DSText("Always allows bun * in this project, from now on.", role: .caption, tone: .subtle)
            DSActionTile(.mic, label: "Say what to do instead", layout: .inline) { onAnswer("Say what to do instead") }
            ScreenSplit {
                DSButton("Deny", emphasis: .danger, size: .compact) { onAnswer(nil) }
            } end: {
                DSButtonGroup([
                    DSButtonGroupItem("Always", emphasis: .secondary) { onAnswer(nil) },
                    DSButtonGroupItem("Allow once") { onAnswer(nil) },
                ], size: .compact)
            }
            .padding(.top, theme.space.sm)
        }
    }
}
