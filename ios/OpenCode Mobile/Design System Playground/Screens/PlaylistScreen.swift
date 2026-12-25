import DesignSystemKit
import SwiftUI

/// Follows the layout of a playlist page in the Spotify app.
struct PlaylistScreen: View {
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
                DSChips(Self.tools, accessibilityLabel: "Playlist tools") { _ in }
                    .dsScreenBleed()
                DSListGroup {
                    track("Platform Nine", "THE LAST BUS", isSelected: true)
                    track("Window", "Paper Harbour")
                    track("Night Ferry", "Low Tide Club")
                    track("Two Stops Early", "Fern and Fox")
                }
            }
        }
    }

    private var actions: some View {
        ScreenSplit {
            HStack(spacing: 0) {
                DSIconButton(.download, accessibilityLabel: "Download", emphasis: .tertiary) {}
                DSIconButton(.user, accessibilityLabel: "Invite", emphasis: .tertiary) {}
                DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary) {}
            }
            // The first glyph, not its empty frame, is on the page's edge.
            .padding(.leading, (theme.size.iconMd - theme.component("iconButton").size("size")) / 2)
        } end: {
            HStack(spacing: theme.space.sm) {
                DSIconButton(.refresh, accessibilityLabel: "Shuffle", emphasis: .tertiary) {}
                DSIconButton(.play, accessibilityLabel: "Play", emphasis: .primary) {}
            }
        }
    }

    private func track(_ title: String, _ artist: String, isSelected: Bool = false) -> some View {
        DSListItem(title, subtitle: artist, lines: .two, leading: .avatar, trailing: .control, isSelected: isSelected, leadingContent: {
            SamplePicture.square("Cover")
        }, trailingContent: {
            // The row names its control after itself.
            DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary, size: .compact) {}.accessibilityHint("Shows more actions")
        })
    }
}
