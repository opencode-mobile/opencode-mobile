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

    private static let kinds = ["Artists", "Playlists", "Genres & Moods", "Songs", "Albums"]

    var body: some View {
        MusicScaffold(place: "Search", isPlaying: $isPlaying, notices: notices) {
            ScreenBlocks {
                ScreenColumn {
                    DSChips(Self.kinds.map { DSInputOption($0, label: $0) }, accessibilityLabel: "Kinds of result") { notices.tap($0) }
                        .dsScreenBleed()
                    DSListGroup { artist("Low Tide Club") { face("L", .six) } }
                }
                ScreenGroup {
                    DSSectionHeader("Featuring Low Tide Club")
                    CoverRow(width: 122, label: "Featuring Low Tide Club", covers: [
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
        } topBar: {
            DSTopBar(
                search: DSSearchField(text: $query, placeholder: "Search", clearLabel: "Clear", tone: .quiet, icon: .none),
                leading: .back, leadingLabel: "Back", onLeading: { model.open(page: nil) }
            )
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
                        DSText("Your year in sound", role: .display, tone: .accent)
                        DSText("See which songs you and your friends share.", tone: .accent)
                        DSButton("Let's go", size: .compact) { notices.tap("Let's go") }.padding(.top, theme.space.lg)
                    }
                    .multilineTextAlignment(.center)
                    .padding(.vertical, theme.space.xxl)
                    .padding(.horizontal, theme.space.lg)
                    .frame(maxWidth: .infinity, minHeight: 220)
                }
                ScreenGroup {
                    DSSectionHeader("Fresh this Friday")
                    CoverRow(width: 164, label: "Fresh this Friday", covers: [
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
private struct MusicScaffold<Content: View, TopBar: View>: View {
    let place: String
    @Binding var isPlaying: Bool
    let notices: ScreenNotices
    let content: Content
    let topBar: TopBar

    init(
        place: String, isPlaying: Binding<Bool>, notices: ScreenNotices,
        @ViewBuilder content: () -> Content, @ViewBuilder topBar: () -> TopBar = { EmptyView() }
    ) {
        self.place = place
        _isPlaying = isPlaying
        self.notices = notices
        self.content = content()
        self.topBar = topBar()
    }

    var body: some View {
        DSScreenScaffold { content } topBar: { topBar } bottomBar: {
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

/// As tall as its picture and padding at every text size. What does not fit gives way: Add, then Devices, and the
/// artist when two lines are too tall.
private struct MiniPlayer: View {
    @Binding var isPlaying: Bool
    let notices: ScreenNotices
    @Environment(\.dsTheme) private var theme

    private static let picture: CGFloat = 40
    /// The least width of the labels.
    private static let words: CGFloat = 96

    private enum Control { case devices, add, play }

    var body: some View {
        DSSurface(level: .raised, corner: .sm) {
            ViewThatFits(in: .horizontal) {
                line([.devices, .add, .play])
                line([.devices, .play])
                line([.play])
            }
            .padding(.horizontal, theme.space.sm)
            .frame(height: Self.picture + theme.space.sm * 2)
            .overlay(alignment: .bottom) {
                DSProgressBar(value: 0.3, accessibilityLabel: "Played").padding(.horizontal, theme.space.sm).allowsHitTesting(false)
            }
        }
    }

    private func line(_ controls: [Control]) -> some View {
        HStack(spacing: theme.space.sm) {
            DSImage(.sample(.six), cornerCap: .sm, accessibilityLabel: "Cover").frame(width: Self.picture)
            labels.frame(minWidth: Self.words, idealWidth: Self.words, maxWidth: .infinity, alignment: .leading)
            buttons(controls)
        }
    }

    private var labels: some View {
        ViewThatFits(in: .vertical) {
            VStack(alignment: .leading, spacing: 0) {
                name
                DSText("Low Tide Club", role: .caption, tone: .muted)
            }
            name
        }
        .lineLimit(1)
        // Twice the usual size is all that a strip of this height holds.
        .dynamicTypeSize(...DynamicTypeSize.accessibility2)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Night Ferry, Low Tide Club")
    }

    private var name: some View { DSText("Night Ferry", role: .label) }

    /// The places for a finger lie side by side and reach into the room above and below.
    private func buttons(_ controls: [Control]) -> some View {
        HStack(spacing: max(0, theme.size.touch - theme.component("iconButton").size("size"))) {
            ForEach(controls, id: \.self) { control in
                switch control {
                case .devices: DSIconButton(.devices, accessibilityLabel: "Devices", emphasis: .tertiary) { notices.tap("Devices") }
                case .add: DSIconButton(.plusCircle, accessibilityLabel: "Add", emphasis: .tertiary) { notices.tap("Add") }
                case .play:
                    DSIconButton(
                        isPlaying ? .pause : .play, glyphFill: .solid, accessibilityLabel: isPlaying ? "Pause" : "Play", emphasis: .tertiary
                    ) { isPlaying.toggle() }
                }
            }
        }
        // The strip does not grow, so its buttons do not either. The labels get the room.
        .dynamicTypeSize(...DynamicTypeSize.large)
    }
}
