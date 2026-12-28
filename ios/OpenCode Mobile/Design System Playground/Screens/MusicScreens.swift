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

    private static let kinds = ["Nearby", "Acoustic", "Heard this week", "Duets", "On film"]
    private static let featuring: [(DSSamplePicture, String)] = [
        (.three, "Harbour Hours"), (.five, "Low Tide Club Demos"), (.two, "Slow Trains"),
    ]
    private static let videos: [(DSSamplePicture, String)] = [(.two, "Slow Trains, on film"), (.three, "Harbour Hours, on film")]

    var body: some View {
        MusicScaffold(place: "Find", isPlaying: $isPlaying, notices: notices) {
            // A part with a header is closer to the one before it.
            VStack(alignment: .leading, spacing: theme.space.md) {
                DSListGroup { artist("Low Tide Club", "Quintet") { face("L", .six) } }
                ScreenColumn {
                    ScreenGroup {
                        DSSectionHeader("Around Low Tide Club")
                        TileRow(width: 122, label: "Around Low Tide Club", count: Self.featuring.count) { index in
                            let (picture, title) = Self.featuring[index]
                            return DSMediaTile(.sample(picture), title: title) { notices.tap(title) }
                        }
                    }
                    results
                }
                ScreenGroup {
                    DSSectionHeader("Seen on film")
                    TileRow(width: 280, label: "Seen on film", count: Self.videos.count) { index in
                        let (picture, name) = Self.videos[index]
                        return DSMediaTile(.sample(picture), shape: .wide, accessibilityLabel: name) { notices.tap(name) }
                    }
                }
            }
        } topBar: {
            DSTopBar(
                search: DSSearchField(text: $query, placeholder: "Search", clearLabel: "Clear", tone: .quiet, icon: .none),
                leading: .back, leadingLabel: "Back", onLeading: { model.open(page: nil) },
                below: {
                    DSEdgeToEdge(kind: .scroll) {
                        DSChips(Self.kinds.map { DSInputOption($0, label: $0) }, accessibilityLabel: "Narrow the results") { notices.tap($0) }
                    }
                }
            )
        }
    }

    private var results: some View {
        DSListGroup {
            artist("Lanterns", "Duet") { DSAvatar("L", size: .large) }
            artist("Lark", "Soloist") { face("L", .four) }
            DSListItem(
                "Pocket Finds", subtitle: "Nine songs · By Robin", lines: .two, leading: .avatar, trailing: .control,
                controlIsSeparate: true, action: { notices.tap("Pocket Finds") }
            ) { DSImage(.sample(.one)) } trailingContent: {
                DSIconButton(.plusCircle, accessibilityLabel: "Add", emphasis: .tertiary, size: .compact) { notices.tap("Add") }
            }
            DSListItem("Wool jumpers", subtitle: "A mood for winter", lines: .two, leading: .avatar, action: { notices.tap("Wool jumpers") }, leadingContent: {
                DSImage(.sample(.six))
            })
        }
    }

    private func face(_ initials: String, _ picture: DSSamplePicture) -> DSAvatar {
        DSAvatar(initials, size: .large, content: .image, source: .sample(picture))
    }

    private func artist(_ name: String, _ kind: String, @ViewBuilder face: () -> some View) -> some View {
        DSListItem(
            name, titleIcon: .verified, titleIconLabel: "Verified", subtitle: kind, lines: .two, leading: .avatar, trailing: .control,
            controlIsSeparate: true, action: { notices.tap(name) }, leadingContent: face
        ) {
            DSButton(followed.contains(name) ? "Listening" : "Listen", emphasis: .secondary, size: .compact) {
                followed.formSymmetricDifference([name])
            }
            // Which one, for a person who hears only the button.
            .accessibilityHint(name)
        }
    }
}

/// Follows the layout of the Home tab in the Spotify app.
struct MusicHomeScreen: View {
    @State private var kind: String? = "Now"
    @State private var isPlaying = false
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let mixes: [(name: String, picture: DSSamplePicture?)] = [
        ("Night Ferry Demo", .six), ("Pocket Finds", .one), ("Slow Trains", .two), ("Low Tide Club", .three),
        ("Good Things", nil), ("Fern and Fox II", .four), ("Paper Harbour", .five), ("Two Stops Early Again", .one),
    ]
    private static let fresh: [(DSSamplePicture, String)] = [
        (.three, "Fern and Fox and Lark share a kettle"), (.four, "For peeling potatoes, and one more for the tea"),
        (.two, "Three quiet ones for naps"),
    ]

    var body: some View {
        MusicScaffold(place: "Home", isPlaying: $isPlaying, notices: notices) {
            ScreenBlocks {
                ScreenColumn {
                    DSEdgeToEdge(kind: .scroll) {
                        DSChips(["Now", "Quiet", "Outdoors", "With Robin"].map { DSInputOption($0, label: $0) }, selection: $kind, accessibilityLabel: "Show") {
                            DSAvatar("RO", size: .small, content: .image, source: .sample(.five), accessibilityLabel: "Robin")
                        }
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
                        DSText("One song, one lamp", role: .display, tone: .accent)
                        DSText("Put both in the window and see who waves.", tone: .accent)
                        DSButton("Light it", size: .compact) { notices.tap("Light it") }.padding(.top, theme.space.lg)
                    }
                    .multilineTextAlignment(.center)
                    .padding(.vertical, theme.space.xxl)
                    .padding(.horizontal, theme.space.lg)
                    .frame(maxWidth: .infinity, minHeight: 220)
                }
                ScreenGroup {
                    DSSectionHeader("For a slow Sunday")
                    TileRow(width: 164, label: "For a slow Sunday", count: Self.fresh.count) { index in
                        let (picture, caption) = Self.fresh[index]
                        return DSMediaTile(.sample(picture), caption: caption) { notices.tap(caption) }
                    }
                }
            }
        }
    }
}

/// Tiles in a row that scrolls to the screen's edges.
private struct TileRow: View {
    let width: CGFloat
    let label: String
    let count: Int
    let tile: (Int) -> DSMediaTile

    var body: some View {
        DSEdgeToEdge(kind: .scroll) {
            DSCarousel(kind: .peek, itemWidth: .units(width), count: count, accessibilityLabel: label, page: tile)
        }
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
                DSTabBarItem(id: "Find", glyph: .search, label: "Find"),
                DSTabBarItem(id: "Shelf", glyph: .library, label: "Shelf"),
                DSTabBarItem(id: "Make", glyph: .plus, label: "Make"),
            ], selection: notices.staying(on: place))
        } strip: {
            DSMiniPlayer("Night Ferry", subtitle: "Low Tide Club", source: .sample(.six), progress: 0.3, actions: [
                DSMiniPlayerAction(.devices, label: "Devices") { notices.tap("Devices") },
                DSMiniPlayerAction(.plusCircle, label: "Add") { notices.tap("Add") },
                DSMiniPlayerAction(isPlaying ? .pause : .play, glyphFill: .solid, label: isPlaying ? "Pause" : "Play") { isPlaying.toggle() },
            ], accessibilityLabel: "Now playing, Night Ferry, Low Tide Club") { notices.tap("Now playing") }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}
