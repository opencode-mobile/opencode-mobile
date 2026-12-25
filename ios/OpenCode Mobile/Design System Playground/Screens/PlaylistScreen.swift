import DesignSystemKit
import SwiftUI

/// Follows the layout of a playlist page in the Spotify app.
struct PlaylistScreen: View {
    @State private var playing = "Platform Nine"
    @State private var isPlaying = false
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let tools = [
        DSInputOption("Add", icon: .plus), DSInputOption("Mix", icon: .sliders), DSInputOption("Edit", icon: .list),
        DSInputOption("Sort", icon: .filter), DSInputOption("Name", icon: .edit),
    ]

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                ScreenInset(share: 0.73) { SamplePicture.square("Playlist cover") }
                ScreenGroup {
                    DSText("Slow Trains", role: .title)
                    HStack(spacing: theme.space.sm) {
                        DSAvatar("RO", size: .small)
                        DSText("Robin", role: .bodyStrong)
                    }
                    HStack(spacing: theme.space.sm) {
                        DSIcon(.globe, size: .small, tone: .muted)
                        DSText("1h 52m", tone: .muted)
                    }
                }
                actions
                DSChips(Self.tools, accessibilityLabel: "Playlist tools") { notices.tap($0) }
                    .dsScreenBleed()
                DSListGroup {
                    track("Platform Nine", "THE LAST BUS")
                    track("Window", "Paper Harbour")
                    track("Night Ferry", "Low Tide Club")
                    track("Two Stops Early", "Fern and Fox")
                }
            }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private var actions: some View {
        ScreenSplit {
            HStack(spacing: 0) {
                button(.download, "Download")
                button(.user, "Invite")
                button(.more, "More")
            }
            // The first glyph, not its empty frame, is on the page's edge.
            .padding(.leading, (theme.size.iconMd - theme.component("iconButton").size("size")) / 2)
        } end: {
            HStack(spacing: theme.space.sm) {
                button(.refresh, "Shuffle")
                DSIconButton(isPlaying ? .pause : .play, accessibilityLabel: isPlaying ? "Pause" : "Play", emphasis: .primary) { isPlaying.toggle() }
            }
        }
    }

    private func button(_ glyph: DSGlyph, _ label: String) -> some View {
        DSIconButton(glyph, accessibilityLabel: label, emphasis: .tertiary) { notices.tap(label) }
    }

    private func track(_ title: String, _ artist: String) -> some View {
        DSListItem(
            title, subtitle: artist, lines: .two, leading: .avatar, trailing: .control, controlIsSeparate: true,
            isSelected: title == playing, action: { playing = title },
            leadingContent: { SamplePicture.square("Cover") },
            trailingContent: {
                DSIconButton(.more, accessibilityLabel: "More for \(title)", emphasis: .tertiary, size: .compact) {
                    notices.tap("More for \(title)")
                }
            }
        )
    }
}
