import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Follows the layout of search results in the Spotify app.
struct MusicSearchScreen: View {
    @State private var query = "l"
    @State private var followed: Set = ["Low Tide Club"]
    @State private var isPlaying = false
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    private static let kinds = ["Artists", "Playlists", "Genres & Moods", "Songs", "Albums"]

    var body: some View {
        MusicScaffold(place: "Search", isPlaying: $isPlaying, notices: notices) {
            ScreenBlocks {
                ScreenColumn {
                    HStack(spacing: theme.space.sm) {
                        DSIconButton(.arrowLeft, accessibilityLabel: "Back", emphasis: .tertiary) { model.open(page: nil) }
                            // The glyph, not its empty frame, is on the page's edge.
                            .padding(.leading, (theme.size.iconMd - theme.component("iconButton").size("size")) / 2)
                        DSSearchField(text: $query, placeholder: "Search", clearLabel: "Clear", tone: .quiet)
                    }
                    DSChips(Self.kinds.map { DSInputOption($0, label: $0) }, accessibilityLabel: "Kinds of result") { notices.tap($0) }
                        .dsScreenBleed()
                    DSListGroup { artist("Low Tide Club") { face("L", .six) } }
                }
                ScreenGroup {
                    DSSectionHeader("Featuring Low Tide Club")
                    CoverRow(width: 150, label: "Featuring Low Tide Club", covers: [
                        (.three, "Harbour Hours"), (.five, "Low Tide Club Radio"), (.two, "Slow Trains"),
                    ]) { DSText($0, role: .label) }
                }
                DSListGroup {
                    artist("Lanterns") { DSAvatar("L", size: .large) }
                    artist("Lark") { face("L", .four) }
                    DSListItem(
                        "Weekly Finds", subtitle: "Playlist · Made for you", lines: .two, leading: .avatar, trailing: .control,
                        controlIsSeparate: true, action: { notices.tap("Weekly Finds") }
                    ) { DSImage(.sample(.one)) } trailingContent: {
                        DSIconButton(.plusCircle, accessibilityLabel: "Add", emphasis: .tertiary, size: .compact) { notices.tap("Add") }
                    }
                    DSListItem("Long winter?", subtitle: "Genre", lines: .two, leading: .avatar, action: { notices.tap("Long winter?") }, leadingContent: {
                        DSImage(.sample(.six))
                    })
                }
                ScreenGroup {
                    DSSectionHeader("Music videos")
                    DSCarousel(kind: .peek, itemWidth: .units(280), count: 2, accessibilityLabel: "Music videos") { index in
                        DSImage(.sample(index == 0 ? .two : .three), ratio: .wide, accessibilityLabel: "Music video")
                    }
                    .dsScreenBleed()
                }
            }
        }
    }

    private func face(_ initials: String, _ picture: DSSamplePicture) -> DSAvatar {
        DSAvatar(initials, size: .large, content: .image, source: .sample(picture))
    }

    private func artist(_ name: String, @ViewBuilder face: () -> some View) -> some View {
        DSListItem(
            name, titleIcon: .verified, titleIconLabel: "Verified", subtitle: "Artist", lines: .two, leading: .avatar, trailing: .control,
            controlIsSeparate: true, action: { notices.tap(name) }, leadingContent: face
        ) {
            DSButton(followed.contains(name) ? "Following" : "Follow", emphasis: .secondary, size: .compact) {
                followed.formSymmetricDifference([name])
            }
            // Which one, for a person who hears only the button.
            .accessibilityHint(name)
        }
    }
}

/// Follows the layout of the Home tab in the Spotify app.
struct MusicHomeScreen: View {
    @State private var kind: String? = "All"
    @State private var isPlaying = false
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let mixes: [(name: String, picture: DSSamplePicture?)] = [
        ("Night Ferry Radio", .six), ("Weekly Finds", .one), ("Slow Trains", .two), ("Low Tide Club", .three),
        ("Liked Songs", nil), ("Fern and Fox Mix", .four), ("Paper Harbour", .five), ("Two Stops Early Radio", .one),
    ]

    var body: some View {
        MusicScaffold(place: "Home", isPlaying: $isPlaying, notices: notices) {
            ScreenBlocks {
                ScreenColumn {
                    ScreenLine {
                        DSAvatar("RO", size: .small, content: .image, source: .sample(.five), accessibilityLabel: "Robin")
                        // The line scrolls as a whole, so the chips do not do so by themselves.
                        DSChips(["All", "Music", "Podcasts", "Audiobooks"].map { DSInputOption($0, label: $0) }, selection: $kind, layout: .wrap, accessibilityLabel: "Show")
                    }
                    DSGrid {
                        ForEach(Self.mixes, id: \.name) { mix in
                            DSActionTile(.heart, glyphFill: .solid, source: mix.picture.map { .sample($0) }, label: mix.name, layout: .inline) {
                                notices.tap(mix.name)
                            }
                        }
                    }
                }
                DSSurface(level: .sunken, corner: .lg) {
                    VStack(spacing: theme.space.sm) {
                        DSText("Your year in sound", role: .title, tone: .accent)
                        DSText("See which songs you and your friends share.", tone: .accent)
                        DSButton("Let's go", size: .compact) { notices.tap("Let's go") }.padding(.top, theme.space.sm)
                    }
                    .multilineTextAlignment(.center)
                    .padding(.vertical, theme.space.xxl)
                    .padding(.horizontal, theme.space.lg)
                    .frame(maxWidth: .infinity)
                }
                ScreenGroup {
                    DSSectionHeader("Fresh this Friday")
                    CoverRow(width: 180, label: "Fresh this Friday", covers: [
                        (.three, "New songs from Fern and Fox and Lark"), (.four, "From artists you follow, plus picks for you"),
                        (.two, "The week's quiet releases"),
                    ]) { DSText($0, role: .caption, tone: .muted) }
                }
            }
        }
    }
}

/// Square pictures with words under them, in a row that scrolls to the screen's edges.
private struct CoverRow<Words: View>: View {
    let width: CGFloat
    let label: String
    let covers: [(picture: DSSamplePicture, words: String)]
    @ViewBuilder let words: (String) -> Words
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSCarousel(kind: .peek, itemWidth: .units(width), count: covers.count, accessibilityLabel: label) { index in
            VStack(alignment: .leading, spacing: theme.space.sm) {
                DSImage(.sample(covers[index].picture))
                words(covers[index].words)
            }
        }
        .dsScreenBleed()
    }
}

/// The bars both screens share, with what is playing above the lower one.
private struct MusicScaffold<Content: View>: View {
    let place: String
    @Binding var isPlaying: Bool
    let notices: ScreenNotices
    @ViewBuilder let content: Content

    var body: some View {
        DSScreenScaffold { content } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Home", glyph: .home, label: "Home"),
                DSTabBarItem(id: "Search", glyph: .search, label: "Search"),
                DSTabBarItem(id: "Your Library", glyph: .library, label: "Your Library"),
                DSTabBarItem(id: "Create", glyph: .plus, label: "Create"),
            ], selection: notices.staying(on: place))
        } strip: {
            MiniPlayer(isPlaying: $isPlaying, notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}

private struct MiniPlayer: View {
    @Binding var isPlaying: Bool
    let notices: ScreenNotices
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSSurface(level: .raised, corner: .sm) {
            HStack(spacing: theme.space.sm) {
                DSImage(.sample(.six), cornerCap: .sm, accessibilityLabel: "Cover").frame(width: 40)
                VStack(alignment: .leading, spacing: 0) {
                    DSText("Night Ferry", role: .label)
                    DSText("Low Tide Club", role: .caption, tone: .muted)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                buttons
            }
            .padding(theme.space.sm)
            .overlay(alignment: .bottom) {
                DSProgressBar(value: 0.3, accessibilityLabel: "Played").padding(.horizontal, theme.space.sm).allowsHitTesting(false)
            }
        }
    }

    /// The places for a finger lie side by side. They reach into the room above and below, so the picture sets the height.
    private var buttons: some View {
        let gap = max(0, theme.size.touch - theme.component("iconButton").size("size"))
        return HStack(spacing: gap) {
            DSIconButton(.devices, accessibilityLabel: "Devices", emphasis: .tertiary) { notices.tap("Devices") }
            DSIconButton(.plusCircle, accessibilityLabel: "Add", emphasis: .tertiary) { notices.tap("Add") }
            DSIconButton(
                isPlaying ? .pause : .play, glyphFill: .solid, accessibilityLabel: isPlaying ? "Pause" : "Play", emphasis: .tertiary
            ) { isPlaying.toggle() }
        }
        .padding(.vertical, -theme.space.sm)
    }
}
