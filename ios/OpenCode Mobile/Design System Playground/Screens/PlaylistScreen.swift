import DesignSystemKit
import SwiftUI

/// Follows the layout of a playlist page in the Spotify app.
struct PlaylistScreen: View {
    @State private var playing = "Platform Nine"
    @State private var isPlaying = false
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let tools = [
        DSInputOption("Put in", icon: .plus), DSInputOption("Tune", icon: .sliders), DSInputOption("Cue", icon: .list),
        DSInputOption("Sift", icon: .filter), DSInputOption("Label", icon: .edit),
    ]

    var body: some View {
        DSScreenScaffold(wash: DSSamplePicture.two.sky) {
            ScreenColumn {
                ScreenInset(share: 0.73) { DSImage(.sample(.two), ratio: .square, accessibilityLabel: "Playlist cover") }
                ScreenGroup {
                    DSText("Slow Trains", role: .title)
                    HStack(spacing: theme.space.sm) {
                        DSAvatar("RO", size: .tiny, content: .image, source: .sample(.five), accessibilityLabel: "Robin")
                        DSText("Robin", role: .label)
                    }
                    HStack(spacing: theme.space.sm) {
                        DSIcon(.globe, size: .small, tone: .muted)
                        DSText("1h 52m", role: .caption, tone: .muted)
                    }
                }
                actions
                DSEdgeToEdge(kind: .scroll) { DSChips(Self.tools, accessibilityLabel: "Playlist tools") { notices.tap($0) } }
                DSListGroup {
                    track("Platform Nine", "THE LAST BUS", .three)
                    track("Window", "Paper Harbour", .four)
                    track("Night Ferry", "Low Tide Club", .six)
                    track("Two Stops Early", "Fern and Fox", .one)
                }
            }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private var actions: some View {
        DSSplitRow(startGap: .none, glyphEdge: .start) {
            button(.download, "Download")
            button(.user, "Invite")
            button(.more, "More")
        } end: {
            button(.refresh, "Shuffle")
            DSIconButton(
                isPlaying ? .pause : .play, glyphFill: .solid, accessibilityLabel: isPlaying ? "Pause" : "Play", emphasis: .primary
            ) { isPlaying.toggle() }
        }
    }

    private func button(_ glyph: DSGlyph, _ label: String) -> some View {
        DSIconButton(glyph, accessibilityLabel: label, emphasis: .tertiary) { notices.tap(label) }
    }

    private func track(_ title: String, _ artist: String, _ cover: DSSamplePicture) -> some View {
        DSListItem(
            title, subtitle: artist, lines: .two, leading: .avatar, trailing: .control, controlIsSeparate: true,
            isSelected: title == playing, action: { playing = title },
            leadingContent: { DSImage(.sample(cover), ratio: .square, accessibilityLabel: "Cover") },
            trailingContent: {
                DSIconButton(.more, accessibilityLabel: "More for \(title)", emphasis: .tertiary, size: .compact) {
                    notices.tap("More for \(title)")
                }
            }
        )
    }
}
