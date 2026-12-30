import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DrawnScreen {
    /// The screens after pictures of the app that `spotify` is modelled on.
    static let spotify: [DrawnScreen] = [
        DrawnScreen("refSpotifyMix", "Made for Spotify, dark. A large title on a picture that reaches the top of the screen, tools and tracks.") { MixScreen() },
        DrawnScreen("refSpotifyPlaying", "Made for Spotify, dark. One large cover, how far the song is and the buttons to play it.") { PlayingScreen() },
        DrawnScreen("refSpotifyLiked", "Made for Spotify, dark. A tinted top, tracks, and a row of moods that floats over the list.") { SavedSongsScreen() },
        DrawnScreen("refSpotifyCreate", "Made for Spotify, dark. Five things to make, in a panel over the shelf that leaves the bar in use.") { ShelfScreen() },
    ]
}

/// Glyphs of this app that the library has in another shape or not at all.
enum MusicGlyphs {
    static let nodes = DSGlyph.own("app.nodes"), mixer = DSGlyph.own("app.mixer"), order = DSGlyph.own("app.order"), down = DSGlyph.own("app.down")
    static let shelf = DSGlyph.own("app.shelf"), saved = DSGlyph.own("app.saved"), filter = DSGlyph.own("app.filter")
    static let previous = DSGlyph.own("app.previous"), next = DSGlyph.own("app.next"), again = DSGlyph.own("app.again"), upNext = DSGlyph.own("app.upNext")

    static func register() throws {
        try DSGlyph.register("app.nodes", paths: [
            "M15.5 5a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0", "M2.9 12a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0", "M15.5 19a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0",
            "m8.2 10.6 7.6-4.2", "m8.2 13.4 7.6 4.2",
        ])
        try DSGlyph.register("app.mixer", paths: ["M7 3v9", "M7 19v2", "M3.5 15.5h7", "M17 3v2", "M17 12v9", "M13.5 8.5h7"])
        try DSGlyph.register("app.order", paths: ["M3 12h18", "m8 7 4-4 4 4", "m8 17 4 4 4-4"])
        try DSGlyph.register("app.down", paths: ["m3 8 9 8 9-8"])
        try DSGlyph.register("app.shelf", paths: ["M4 3.5v17", "M10 3.5v17", "M15.5 3.8 21 7v13.5h-5.5z"], isSolid: true, filled: [2])
        try DSGlyph.register("app.saved", paths: [
            "M12 1.5a10.5 10.5 0 1 0 0 21a10.5 10.5 0 1 0 0-21z", "M6.9 12.3 10.7 16.1 17.4 9.4 15.8 7.8 10.7 12.9 8.5 10.7z",
        ], isSolid: true, filled: [0, 1], isShape: true)
        try DSGlyph.register("app.filter", paths: [
            "M2.5 7H5", "M5 7a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M11 7h10.5", "M2.5 17H13", "M13 17a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M19 17h2.5",
        ])
        try DSGlyph.register("app.previous", paths: ["M21 3v18L7 12.6v-1.2z", "M3.6 3v18"], isSolid: true, filled: [0, 1])
        try DSGlyph.register("app.next", paths: ["M3 3v18l14-8.4v-1.2z", "M20.4 3v18"], isSolid: true, filled: [0, 1])
        try DSGlyph.register("app.again", paths: [
            "M8.5 18.5H6a3.5 3.5 0 0 1-3.5-3.5V7A3.5 3.5 0 0 1 6 3.5h12A3.5 3.5 0 0 1 21.5 7v8a3.5 3.5 0 0 1-3.5 3.5h-5.5", "m15.5 15.2-3.3 3.3 3.3 3.3",
        ])
        try DSGlyph.register("app.upNext", paths: ["M5.8 3.5h12.4a2.5 2.5 0 0 1 0 5H5.8a2.5 2.5 0 0 1 0-5z", "M3.3 14.5h17.4", "M3.3 20.5h17.4"])
    }
}

// MARK: Parts

/// A colour that words stand on, so light mode has a paler one.
private struct Tint {
    let dark, light: String

    func value(_ theme: DSTheme) -> DSColorValue? { DSColorValue(hex: theme.isDark ? dark : light) }

    static let sea = Tint(dark: "#476B67", light: "#C4DAD3")
    static let rust = Tint(dark: "#501F19", light: "#F3D3CC")
    static let brick = Tint(dark: "#57100E", light: "#F3D3CC")
    static let page = Tint(dark: "#4F7D76", light: "#C4DAD3")
    static let night = Tint(dark: "#243683", light: "#C9D1F7")
}

/// The bar at the bottom of the main pages.
private struct MusicTabs: View {
    let place: String
    let notices: ScreenNotices
    var onMake: (() -> Void)?

    var body: some View {
        let stays = notices.staying(on: place)
        DSTabBar([
            DSTabBarItem(id: "Home", glyph: .home, label: "Home"), DSTabBarItem(id: "Find", glyph: .search, label: "Find"),
            DSTabBarItem(id: "Shelf", glyph: MusicGlyphs.shelf, label: "Shelf"), DSTabBarItem(id: "Make", glyph: .plus, label: "Make"),
        ], selection: Binding { place } set: { if $0 == "Make", let onMake { onMake() } else { stays.wrappedValue = $0 } })
    }
}

/// What plays, over the Tab Bar. The page's own button and this one change together.
private struct NowPlaying: View {
    let title, artist: String
    let source: DSImageSource
    let progress: Double
    let tint: Tint
    var isKept = false
    @Binding var isPlaying: Bool
    let notices: ScreenNotices
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSMiniPlayer(title, subtitle: artist, source: source, progress: progress, actions: [
            DSMiniPlayerAction(.devices, label: "Devices") { notices.tap("Devices") },
            isKept ? DSMiniPlayerAction(MusicGlyphs.saved, glyphFill: .solid, label: "Saved", tone: .accent) { notices.tap("Saved") }
                : DSMiniPlayerAction(.plusCircle, label: "Add") { notices.tap("Add") },
            DSMiniPlayerAction(isPlaying ? .pause : .play, glyphFill: .solid, label: isPlaying ? "Pause" : "Play") { isPlaying.toggle() },
        ], tint: tint.value(theme), accessibilityLabel: "Now playing, \(title), \(artist)") { notices.tap("Now playing") }
    }
}

private struct PlayButton: View {
    @Binding var isPlaying: Bool
    var size = DSIconButton.Size.regular
    var look: DSIconButtonLook?

    var body: some View {
        DSIconButton(isPlaying ? .pause : .play, glyphFill: .solid, accessibilityLabel: isPlaying ? "Pause" : "Play", emphasis: .primary, size: size, look: look) {
            isPlaying.toggle()
        }
    }
}

private struct Song {
    let title, artist: String
    let source: DSImageSource

    init(_ title: String, _ artist: String, _ source: DSImageSource) {
        self.title = title
        self.artist = artist
        self.source = source
    }
}

private struct Songs: View {
    let songs: [Song]
    let notices: ScreenNotices

    var body: some View {
        DSListGroup {
            ForEach(songs, id: \.title) { song in
                DSListItem(
                    song.title, subtitle: song.artist, lines: .two, leading: .avatar, trailing: .control, controlIsSeparate: true, action: { notices.tap(song.title) },
                    leadingContent: { DSImage(song.source, accessibilityLabel: "Cover") },
                    trailingContent: { MusicButton(.moreVertical, "More for \(song.title)", notices: notices) }
                )
            }
        }
    }
}

/// A button without a ground that only says what it was.
private struct MusicButton: View {
    let glyph: DSGlyph
    let label: String
    let fill: DSIcon.Fill
    let size: DSIconButton.Size
    let look: DSIconButtonLook?
    let notices: ScreenNotices

    init(_ glyph: DSGlyph, _ label: String, fill: DSIcon.Fill = .outline, size: DSIconButton.Size = .regular, look: DSIconButtonLook? = nil, notices: ScreenNotices) {
        self.glyph = glyph
        self.label = label
        self.fill = fill
        self.size = size
        self.look = look
        self.notices = notices
    }

    var body: some View {
        DSIconButton(glyph, glyphFill: fill, accessibilityLabel: label, emphasis: .tertiary, size: size, look: look) { notices.tap(label) }
    }
}

// MARK: Evening mix

/// Follows the page of a list made for the listener in the Spotify app.
private struct MixScreen: View {
    private static let tools = [
        DSInputOption("Longer", icon: .plus), DSInputOption("Softer", icon: .sliders), DSInputOption("Song words", icon: .note),
        DSInputOption("Stop at ten", icon: .clock), DSInputOption("Surprise me", icon: .sparkles),
    ]
    private static let songs = [
        Song("Kettle Weather", "The Slow Lamps", .drawing("lighthouse")), Song("Harbour Hours", "Low Tide Club", .sample(.three)),
        Song("Fog Signal", "Paper Harbour", .sample(.four)), Song("Window", "Paper Harbour", .sample(.one)),
        Song("Last Ferry But One", "Fern and Fox", .sample(.six)), Song("Wet Boots", "Lanterns", .sample(.two)),
    ]

    @State private var isPlaying = false
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                VStack(alignment: .leading, spacing: theme.space.xs) {
                    DSMediaHeader(
                        "Lamplight Mix", leading: .back, leadingLabel: "Back", actions: [DSBarAction(.moreVertical, label: "More") { notices.tap("More") }],
                        tint: Tint.rust.value(theme), onLeading: { model.open(page: nil) }
                    ) {
                        DSImage(.drawing("lanterns"), ratio: .free, accessibilityLabel: "Paper lanterns at night")
                    }
                    ScreenGroup {
                        DSText("Quiet songs for the walk home, one lamp after another. Bring a coat, the last mile has none.", role: .caption, tone: .muted)
                        VStack(alignment: .leading, spacing: theme.space.md) {
                            HStack(spacing: theme.space.sm) {
                                DSAvatar("", size: .tiny, content: .icon, glyph: .music)
                                DSText("Picked for Robin", role: .label, tone: .muted)
                            }
                            DSText("1h 47m", role: .caption, tone: .muted)
                            actions
                        }
                    }
                }
                VStack(alignment: .leading, spacing: theme.space.md) {
                    DSEdgeToEdge(kind: .scroll) { DSChips(Self.tools, look: .action, accessibilityLabel: "Tools") { notices.tap($0) } }
                    Songs(songs: Self.songs, notices: notices)
                }
            }
        } bottomBar: {
            MusicTabs(place: "Home", notices: notices)
        } strip: {
            NowPlaying(
                title: "Kettle Weather", artist: "The Slow Lamps", source: .drawing("lighthouse"), progress: 0, tint: .sea, isKept: true, isPlaying: $isPlaying,
                notices: notices
            )
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private var actions: some View {
        DSSplitRow(endGap: .none) {
            HStack(spacing: theme.space.md) {
                DSImage(.sample(.three), ratio: .tall, accessibilityLabel: "Preview").frame(width: 32)
                HStack(spacing: 0) {
                    MusicButton(.plusCircle, "Add", notices: notices)
                    MusicButton(.downloadCircle, "Download", notices: notices)
                    MusicButton(MusicGlyphs.nodes, "Share", notices: notices)
                }
            }
        } end: {
            MusicButton(MusicGlyphs.mixer, "Sound", notices: notices)
            MusicButton(.shuffle, "Shuffle", notices: notices)
            PlayButton(isPlaying: $isPlaying)
        }
    }
}

// MARK: Now playing

/// Follows the player of the Spotify app.
private struct PlayingScreen: View {
    @State private var isPlaying = false
    @State private var isSaved = true
    @State private var place = 0.0
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let space = theme.space
        DSScreenScaffold(wash: Tint.page.value(theme)?.color, washReach: .page, look: .roomy) {
            ScreenBlocks {
                DSImage(.drawing("lighthouse"), look: .large, accessibilityLabel: "Cover")
                    // The cover has room of its own, so the buttons come to the thumb.
                    .padding(.top, space.xxl + space.lg).padding(.bottom, space.xxl + space.sm)
                VStack(alignment: .leading, spacing: space.lg) {
                    ScreenGroup {
                        song
                        VStack(spacing: 0) {
                            DSSlider(value: $place, in: 0 ... 251, accessibilityLabel: "Place in the song")
                            DSSplitRow { DSText(Self.time(place), role: .caption, tone: .muted) } end: { DSText("4:11", role: .caption, tone: .muted) }
                            transport
                        }
                    }
                    DSSplitRow(endGap: .none, glyphEdge: .both) {
                        clear(.devices, "Devices")
                    } end: {
                        clear(MusicGlyphs.nodes, "Share")
                        clear(MusicGlyphs.upNext, "Queue")
                    }
                }
                DSCard(emphasis: .plain, content: {
                    ScreenGroup {
                        DSText("Recorded in a shed", role: .bodyStrong)
                        DSText("Four neighbours, one harmonium and a roof that joins in when it rains.", tone: .muted)
                    }
                })
            }
        } topBar: {
            DSTopBar(
                "Rainy Kitchen", subtitle: "Side two, third song", look: .small, actions: [DSBarAction(.moreVertical, label: "More") { notices.tap("More") }],
                leadingContent: {
                    DSIconButton(MusicGlyphs.down, accessibilityLabel: "Close the player", emphasis: .tertiary, size: .compact) { model.open(page: nil) }
                }
            )
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private var song: some View {
        DSSplitRow {
            VStack(alignment: .leading, spacing: 0) {
                DSText("Kettle Weather", role: .heading)
                DSText("The Slow Lamps", tone: .muted)
            }
        } end: {
            if isSaved {
                DSIconButton(.check, accessibilityLabel: "Saved", emphasis: .primary, size: .compact) { isSaved = false }
            } else {
                DSIconButton(.plusCircle, accessibilityLabel: "Save", emphasis: .tertiary, size: .compact, look: .strong) { isSaved = true }
            }
        }
    }

    /// Spread over the width, the outer glyphs on the edges of the page. Playback does not turn round in any language.
    private var transport: some View {
        ViewThatFits(in: .horizontal) {
            buttons
            // Large text makes them larger than a narrow page has room for.
            buttons.dynamicTypeSize(...DynamicTypeSize.large)
        }
        .padding(.horizontal, (theme.size.iconMd - theme.size.touch) / 2)
        .environment(\.layoutDirection, .leftToRight)
    }

    private var buttons: some View {
        HStack(spacing: 0) {
            clear(.shuffle, "Shuffle")
            Spacer(minLength: 0)
            clear(MusicGlyphs.previous, "Previous", fill: .solid)
            Spacer(minLength: 0)
            PlayButton(isPlaying: $isPlaying, size: .large, look: .strong)
            Spacer(minLength: 0)
            clear(MusicGlyphs.next, "Next", fill: .solid)
            Spacer(minLength: 0)
            clear(MusicGlyphs.again, "Repeat")
        }
    }

    private func clear(_ glyph: DSGlyph, _ label: String, fill: DSIcon.Fill = .outline) -> some View {
        MusicButton(glyph, label, fill: fill, look: .strong, notices: notices)
    }

    private static func time(_ seconds: Double) -> String { Duration.seconds(seconds).formatted(.time(pattern: .minuteSecond)) }
}

// MARK: Saved songs

/// Follows the page of saved songs in the Spotify app.
private struct SavedSongsScreen: View {
    private static let kinds = [
        DSInputOption("Favourites", icon: .star), DSInputOption("By mood", icon: MusicGlyphs.filter), DSInputOption("Long ones", icon: .clock),
        DSInputOption("Played at home", icon: .home), DSInputOption("With words", icon: .note),
    ]
    private static let songs = [
        Song("Night Ferry", "Low Tide Club", .sample(.six)), Song("Kettle Weather", "The Slow Lamps", .drawing("lighthouse")),
        Song("Platform Nine", "THE LAST BUS", .sample(.three)), Song("Two Stops Early", "Fern and Fox", .sample(.one)),
        Song("Fog Signal", "Paper Harbour", .sample(.four)), Song("Small Brass", "Lanterns", .sample(.five)),
        Song("Harbour Hours", "Low Tide Club", .sample(.two)), Song("Wet Boots", "Lanterns", .sample(.three)),
    ]
    private static let moods = ["Drizzle", "Slow", "Brass", "Trains", "Kitchen"]

    @State private var kinds: Set = ["By mood"]
    @State private var hasMoods = true
    @State private var isPlaying = false
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold(wash: Tint.night.value(theme)?.color, washReach: .short) {
            ScreenColumn {
                DSSplitRow(endGap: .none, glyphEdge: .start) {
                    MusicButton(.downloadCircle, "Download", notices: notices)
                } end: {
                    MusicButton(.shuffle, "Shuffle", notices: notices)
                    PlayButton(isPlaying: $isPlaying)
                }
                VStack(alignment: .leading, spacing: theme.space.md) {
                    DSEdgeToEdge(kind: .scroll) { DSChips(Self.kinds, selection: $kinds, look: .action, accessibilityLabel: "Show") }
                    Songs(songs: Self.songs, notices: notices)
                }
            }
        } topBar: {
            DSTopBar(
                "Kept for Winter", subtitle: "Six hours of music", size: .large, leading: .back, leadingLabel: "Back",
                leadingAction: DSTopBarLeadingAction(emphasis: .secondary, look: .onPicture), onLeading: { model.open(page: nil) }
            )
        } bottomBar: {
            MusicTabs(place: "Shelf", notices: notices)
        } strip: {
            NowPlaying(title: "Platform Nine", artist: "THE LAST BUS", source: .sample(.three), progress: 0.94, tint: .brick, isPlaying: $isPlaying, notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        } floatingBar: {
            // Buttons and not Chips: the list would show through Chips.
            if hasMoods {
                DSButton("Close the moods", size: .compact, words: .hidden, leadingIcon: .close, look: .own("spotify.disc")) { hasMoods = false }
                DSButtonGroup(
                    Self.moods.map { mood in DSButtonGroupItem(mood, look: .own("spotify.mood")) { notices.tap(mood) } }, layout: .scroll, size: .compact,
                    accessibilityLabel: "Moods"
                )
            }
        }
    }
}

// MARK: Things to make

/// Follows the menu for making something in the Spotify app, over the saved music.
private struct ShelfScreen: View {
    private enum Cover { case picture(DSImageSource), face(String, DSSamplePicture?) }

    private static let kept: [(title: String, words: String, cover: Cover)] = [
        ("Kept for Winter", "Six hours · Robin", .picture(.drawing("jar"))), ("Lanterns", "Four records", .face("L", nil)),
        ("Lamplight Mix", "Two hours · Quiet", .picture(.drawing("lanterns"))), ("Rainy Kitchen", "One hour · Robin", .picture(.sample(.four))),
        ("Harbour Hours", "Nine songs · Low Tide Club", .picture(.sample(.three))), ("Lark", "Two records", .face("L", .one)),
        ("Slow Trains", "Two hours · Robin", .picture(.sample(.six))), ("Paper Harbour", "One record", .face("PH", .five)),
        ("Fog Signal", "One song · Paper Harbour", .picture(.sample(.four))),
    ]
    private static let things: [(title: String, words: String, glyph: DSGlyph)] = [
        ("Song diary", "One song a day and a line about why", .note), ("Swap box", "Leave a song, take a song", .gift),
        ("Road music", "As long as the drive, to the minute", .clock), ("Letter in songs", "Six songs that say it for you", .mail),
        ("Lullaby", "Gets quieter until it stops", .music),
    ]

    @State private var isMaking = true
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold(look: .tight) {
            ScreenGroup {
                DSSplitRow(glyphEdge: .end) {
                    DSButton("My own order", emphasis: .tertiary, size: .compact, leadingIcon: MusicGlyphs.order, look: .own("spotify.order")) { notices.tap("My own order") }
                } end: {
                    MusicButton(.grid, "Show as a grid", size: .compact, notices: notices)
                }
                DSListGroup {
                    ForEach(Self.kept, id: \.title) { row in
                        DSListItem(
                            row.title, subtitle: row.words, lines: .two, leading: .avatar, leadingSize: .large, action: { notices.tap(row.title) },
                            leadingContent: { cover(row.cover) }
                        )
                    }
                }
            }
            // Inside the page, or the sheet does not know the Tab Bar and lies over it.
            .dsBottomSheet(isPresented: $isMaking, title: "", accessibilityLabel: "Make something", edge: .aboveBar, look: .own("spotify.menu")) {
                DSListGroup {
                    ForEach(Self.things, id: \.title) { thing in
                        DSListItem(
                            thing.title, subtitle: thing.words, lines: .two, leading: .avatar, look: .strong, action: { isMaking = false },
                            leadingContent: { DSAvatar("", size: .large, content: .icon, glyph: thing.glyph) }
                        )
                    }
                }
            }
        } topBar: {
            DSTopBar("On the Shelf", look: .own("spotify.shelf"), actions: [
                DSBarAction(.downloadCircle, label: "Downloads") { notices.tap("Downloads") }, DSBarAction(.search, label: "Search the shelf") { notices.tap("Search the shelf") },
                DSBarAction(.plus, label: "Add") { notices.tap("Add") },
            ], leadingContent: {
                DSAvatar("RO", size: .small, content: .image, source: .sample(.five), accessibilityLabel: "Robin")
            }, below: {
                DSEdgeToEdge(kind: .scroll) {
                    DSChips(["Evening", "With friends", "Long drives", "Unplayed"].map { DSInputOption($0, label: $0) }, accessibilityLabel: "Show") { notices.tap($0) }
                }
            })
        } bottomBar: {
            MusicTabs(place: "Shelf", notices: notices) { isMaking = true }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    @ViewBuilder private func cover(_ cover: Cover) -> some View {
        switch cover {
        case let .picture(source): DSImage(source, accessibilityLabel: "Cover")
        case let .face(initials, nil): DSAvatar(initials, size: .xl)
        case let .face(initials, picture?): DSAvatar(initials, size: .xl, content: .image, source: .sample(picture))
        }
    }
}
