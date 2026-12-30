import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DrawnScreen {
    /// The screens after pictures of the app that `reddit` is modelled on.
    static let reddit = [
        DrawnScreen("refRedditFeed", "Made for Reddit, dark. Posts with pictures, words, a link and a poll, each with votes and replies.") { ForumFeedScreen() },
        DrawnScreen("refRedditThread", "Made for Reddit, dark. A paid post over replies four levels deep, with a field to join in.") { ForumThreadScreen() },
        DrawnScreen("refRedditProfile", "Made for Reddit, dark. A person, four numbers, four tabs and what they wrote.") { ForumProfileScreen() },
        DrawnScreen("refRedditActivity", "Made for Reddit, dark. A question on a band of its own, news with pictures and a section that folds.") { ForumNewsScreen() },
    ]
}

/// Glyphs of the Reddit screens that the library has in another shape or not at all.
enum ForumGlyphs {
    static let repost = DSGlyph.own("app.repost")
    static let forward = DSGlyph.own("app.forward")
    static let answer = DSGlyph.own("app.answer")
    static let medal = DSGlyph.own("app.medal")
    static let tune = DSGlyph.own("app.tune")

    static func register() throws {
        try DSGlyph.register("app.repost", paths: ["M20 12.5A8 8 0 0 0 12 4H9.5", "m12.6 7.2L9.4 4l3.2-3.2", "M4 11.5a8 8 0 0 0 8 8.5h2.5", "m11.4 16.8 3.2 3.2-3.2 3.2"])
        try DSGlyph.register("app.forward", paths: ["M13 4.5 21.5 12 13 19.5v-4.3c-4.8 0-7.8 1.2-10.3 4.6.6-6 4-10.4 10.3-11z"], mirrors: true)
        try DSGlyph.register("app.answer", paths: ["m10 3.5-6.5 6.5 6.5 6.5", "M3.5 10H14a6.5 6.5 0 0 1 6.5 6.5v4"], mirrors: true)
        try DSGlyph.register("app.medal", paths: ["M5 9a7 7 0 1 0 14 0a7 7 0 1 0-14 0", "m6.6 13.6-3.4 5 3.5.3 1.7 2.8 3-5.6", "m17.4 13.6 3.4 5-3.5.3-1.7 2.8-3-5.6"])
        try DSGlyph.register("app.tune", paths: ["M2.5 7H14", "M14 7a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0-6.8 0", "M3.2 17a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0-6.8 0", "M10 17h11.5"])
    }
}

private extension DSButtonLook {
    static let count = own("reddit.count"), voted = own("reddit.voted"), fill = own("reddit.fill"), hushed = own("reddit.quiet")
    static let snug = own("reddit.snug"), lead = own("reddit.lead"), sift = own("reddit.filter")
}

/// What a group or a person looks like: a picture, or letters.
private enum Face {
    case photo(DSSamplePicture), letters(String), glyph(DSGlyph)

    func avatar(_ size: DSAvatar.Size, label: String? = nil) -> DSAvatar {
        switch self {
        case let .photo(picture): DSAvatar("", size: size, content: .image, source: .sample(picture), accessibilityLabel: label)
        case let .letters(letters): DSAvatar(letters, size: size, accessibilityLabel: label)
        case let .glyph(glyph): DSAvatar("", size: size, content: .icon, glyph: glyph, accessibilityLabel: label)
        }
    }
}

// MARK: Parts

/// The Tab Bar of the discussion app over a page of it.
private struct ForumScaffold<Content: View, TopBar: View>: View {
    let place: String
    let notices: ScreenNotices
    @ViewBuilder let content: Content
    @ViewBuilder let topBar: TopBar

    var body: some View {
        DSScreenScaffold { content } topBar: { topBar } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Home", glyph: .home, label: "Home"), DSTabBarItem(id: "Write", glyph: .plus, label: "Write"),
                DSTabBarItem(id: "News", glyph: .bell, label: "News"), DSTabBarItem(id: "Me", glyph: .user, label: "Me"),
            ], selection: notices.staying(on: place))
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}

/// Who posted, where and when. At large text the age goes under the name, and the buttons at the end keep their place beside it.
private struct Byline<End: View>: View {
    let name: String
    let when: String
    let face: Face
    var size = DSAvatar.Size.tiny
    var tag: String?
    /// Whether the last glyph, and not its button, stands on the text edge.
    var isOnEdge = true
    @ViewBuilder let end: End
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let button = theme.component("iconButton").size("sizeCompact")
        HStack(spacing: theme.space.sm) {
            // A long name at large text stands under the picture and is not broken.
            WrapLayout(spacing: theme.space.xs, lines: 0, isCentered: true) {
                face.avatar(size).padding(.trailing, theme.space.sm - theme.space.xs)
                DSText(name, role: .label)
                if let tag { DSTag(tag, tone: .info, look: .plain) }
                DSText("· \(when)", role: .caption, tone: .muted)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            HStack(spacing: theme.space.sm) { end }.fixedSize()
        }
        .padding(.trailing, isOnEdge ? (theme.size.iconSm - button) / 2 : 0)
    }
}

private struct PostActions: View {
    let votes: String
    let replies: String
    var isVoted = false
    let notices: ScreenNotices

    var body: some View {
        DSSplitRow {
            DSButtonGroup([
                DSButtonGroupItem(votes, emphasis: .secondary, leadingIcon: .blockUp, look: isVoted ? .voted : .count) { notices.tap("Vote up") },
                DSButtonGroupItem("Vote down", emphasis: .secondary, words: .hidden, leadingIcon: .blockDown, look: .count) { notices.tap("Vote down") },
            ], size: .compact, look: .joined, accessibilityLabel: "Votes")
            DSButton(replies, emphasis: .secondary, size: .compact, leadingIcon: .comment, look: .count) { notices.tap("Replies") }
        } end: {
            bare(ForumGlyphs.repost, "Post again")
            bare(ForumGlyphs.forward, "Share")
        }
    }

    private func bare(_ glyph: DSGlyph, _ label: String) -> some View {
        DSButton(label, emphasis: .secondary, size: .compact, words: .hidden, leadingIcon: glyph, look: .count) { notices.tap(label) }
    }
}

private struct Post<Content: View>: View {
    let name: String
    let when: String
    let face: Face
    let title: String
    let votes: String
    let replies: String
    var isVoted = false
    var isNew = false
    let notices: ScreenNotices
    @ViewBuilder let content: Content

    var body: some View {
        ScreenGroup {
            VStack(alignment: .leading, spacing: 0) {
                Byline(name: name, when: when, face: face) {
                    if isNew { DSButton("Add", size: .mini) { notices.tap("Add") } }
                    DSIconButton(.moreVertical, accessibilityLabel: "More for \(name)", emphasis: .tertiary, size: .compact) { notices.tap("More for \(name)") }
                }
                DSText(title, role: .bodyStrong)
            }
            content
            PostActions(votes: votes, replies: replies, isVoted: isVoted, notices: notices)
        }
    }
}

/// Pictures to turn, with the page's number and the dots on them.
private struct Gallery: View {
    let label: String
    let ratio: DSImage.Ratio
    let pictures: [(picture: DSSamplePicture, label: String)]
    @State private var current = 0

    var body: some View {
        DSPictureOverlay {
            DSCarousel(
                kind: .paged, indicator: .over, count: pictures.count, current: $current, accessibilityLabel: label,
                positionLabel: { "Picture \($0 + 1) of \(pictures.count)" }
            ) { DSImage(.sample(pictures[$0].picture), ratio: ratio, accessibilityLabel: pictures[$0].label) }
        } topEnd: {
            DSTag("\(current + 1) / \(pictures.count)")
        }
    }
}

private struct WideLine: View {
    var body: some View { DSEdgeToEdge { DSDivider() } }
}

// MARK: Feed

/// Follows the layout of the home feed of the Reddit app.
private struct ForumFeedScreen: View {
    @State private var search = ""
    @State private var notices = ScreenNotices()

    var body: some View {
        ForumScaffold(place: "Home", notices: notices) {
            ScreenGroup {
                Post(name: "g/hillwalking", when: "4h", face: .photo(.one), title: "First clear morning in three weeks", votes: "214", replies: "81", isNew: true, notices: notices) {
                    Gallery(label: "The morning", ratio: .tall, pictures: [(.one, "Hills under a low sun"), (.three, "The bay behind them")])
                }
                WideLine()
                Post(name: "g/slowbread", when: "2h", face: .letters("SB"), title: "Is it normal for a starter to smell of apples?", votes: "78", replies: "42", notices: notices) {
                    DSText("Day nine. It doubles by lunch and then sinks again. My neighbour says to throw it out, my grandmother says to bake.", tone: .muted)
                }
                WideLine()
                Post(name: "g/nighttrains", when: "6h", face: .photo(.two), title: "Four windows, one trip north", votes: "1.2k", replies: "96", notices: notices) {
                    Gallery(label: "Four windows", ratio: .wide, pictures: [(.two, "Window 1"), (.four, "Window 2"), (.three, "Window 3"), (.six, "Window 4")])
                }
                WideLine()
                Post(name: "g/smallharbours", when: "9h", face: .photo(.three), title: "The old ferry runs again from May", votes: "163", replies: "17", notices: notices) {
                    DSListGroup {
                        DSListItem("Timetable and fares for the summer", subtitle: "harbour.example.com", lines: .two, leading: .avatar, trailing: .control, action: {
                            notices.tap("Timetable and fares for the summer")
                        }, leadingContent: { DSImage(.sample(.three)) }, trailingContent: { DSIcon(.externalLink, size: .small, tone: .muted) })
                    }
                }
                WideLine()
                Post(name: "g/cyclecommute", when: "11h", face: .letters("CC"), title: "Where does your bike sleep?", votes: "55", replies: "130", notices: notices) {
                    ScreenGroup {
                        DSMeter("Under the stairs", value: 0.46)
                        DSMeter("On the balcony", value: 0.31)
                        DSMeter("In the hall, sorry", value: 0.23)
                    }
                    DSText("1,204 votes · 2 days left", role: .caption, tone: .muted)
                }
            }
        } topBar: {
            DSTopBar(
                search: DSSearchField(text: $search, placeholder: "Find a topic", clearLabel: "Clear"), leading: .menu, leadingLabel: "Menu", leadingAction: .menuWithNews,
                look: .own("reddit.feed"), onLeading: { notices.tap("Menu") },
                below: {
                    DSEdgeToEdge(kind: .scroll) {
                        DSTabs(["This morning", "Nearby"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "This morning"), look: .own("reddit.feed")).accessibilityLabel("Feeds")
                    }
                }
            )
        }
    }
}

private extension DSTopBarLeadingAction {
    /// The menu with a dot for what is new.
    static let menuWithNews = DSTopBarLeadingAction(badge: DSBadge(tone: .accent, accessibilityLabel: "Something new"))
}

// MARK: Thread

private struct Reply: Identifiable {
    let name, when: String
    let face: Face
    let votes: String
    var isVoted = false
    var tag: String?
    let words: String
    var replies: [Reply] = []
    var more: String?

    var id: String { name }

    static let all = [
        Reply(
            name: "quietgravel", when: "18h", face: .photo(.four), votes: "75",
            words: "The best part is that somebody called this in the second thread and everyone told them to calm down.",
            replies: [
                Reply(name: "teapotweather", when: "12h", face: .letters("TW"), votes: "62", isVoted: true, words: "I love finding those old guesses after the season ends.", replies: [
                    Reply(
                        name: "mossandrope", when: "12h", face: .photo(.six), votes: "23", tag: "Author",
                        words: "It is either a stroke of genius or the wildest idea anyone ever typed. No middle ground.",
                        replies: [Reply(name: "lanternfish", when: "9h", face: .letters("LF"), votes: "8", words: "Mine was the second kind.")]
                    ),
                ], more: "4 more replies"),
            ]
        ),
        Reply(name: "northplatform", when: "14h", face: .letters("NP"), votes: "41", words: "I missed it twice and I was watching for it."),
    ]
}

/// A reply with those to it under it, each level beside a line of its own. The first of a thread has the word on its reply button.
private struct ReplyView: View {
    let reply: Reply
    var isFirst = true
    let notices: ScreenNotices
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ScreenGroup {
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                Byline(name: reply.name, when: reply.when, face: reply.face, size: .small, tag: reply.tag, isOnEdge: false) {
                    small(.translate, "Translation for \(reply.name)", .own("reddit.link"))
                }
                DSText(reply.words, role: .bodyTight, tone: .soft)
            }
            DSSplitRow {} end: {
                small(.moreVertical, "More for \(reply.name)")
                if isFirst {
                    DSButton("Answer", emphasis: .tertiary, size: .compact, leadingIcon: ForumGlyphs.answer, look: .hushed) { notices.tap("Answer") }
                } else {
                    small(ForumGlyphs.answer, "Answer \(reply.name)")
                }
                small(ForumGlyphs.medal, "Give an award")
                HStack(spacing: 0) {
                    small(.blockUp, "Vote up", reply.isVoted ? .own("accent") : .quiet, fill: reply.isVoted ? .solid : .outline)
                    DSText(reply.votes, role: .labelSmall, tone: reply.isVoted ? .accent : .muted)
                    small(.blockDown, "Vote down")
                }
            }
            if !reply.replies.isEmpty {
                HStack(alignment: .top, spacing: theme.space.lg) {
                    DSDivider(axis: .vertical)
                    ScreenGroup {
                        ForEach(reply.replies) { AnyView(ReplyView(reply: $0, isFirst: false, notices: notices)) }
                        if let more = reply.more { DSButton(more, emphasis: .tertiary, size: .compact, leadingIcon: .plusCircle) { notices.tap(more) } }
                    }
                }
                .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private func small(_ glyph: DSGlyph, _ label: String, _ look: DSIconButtonLook = .quiet, fill: DSIcon.Fill = .outline) -> some View {
        DSIconButton(glyph, glyphFill: fill, accessibilityLabel: label, emphasis: .tertiary, size: .compact, look: look) { notices.tap(label) }
    }
}

/// Follows the layout of a post page in the Reddit app, scrolled past the post itself.
private struct ForumThreadScreen: View {
    @State private var words = ""
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ScreenGroup {
                Byline(name: "paperharbour", when: "Paid post", face: .photo(.three), isOnEdge: false) {
                    DSIconButton(.moreVertical, accessibilityLabel: "More for paperharbour", emphasis: .tertiary, size: .compact) { notices.tap("More for paperharbour") }
                }
                ShareColumns(end: 0.35, spacing: theme.space.xl) {
                    DSText("The night boat has new blankets. They are grey, heavy and smell faintly of soap. Bring your own cup.", role: .bodyTight, tone: .soft)
                    DSImage(.sample(.four), look: .small, accessibilityLabel: "The harbour at dusk")
                }
                DSListGroup {
                    DSListItem(
                        "Paper Harbour Boats", subtitle: "Timetable, tides and soup", lines: .two, leading: .icon, trailing: .control, look: .own("reddit.app"),
                        leadingContent: { DSImage(.sample(.three), look: .small).frame(width: theme.size.controlSm + theme.space.xs) },
                        trailingContent: { DSButton("Look inside", emphasis: .secondary, size: .compact, look: .fill) { notices.tap("Look inside") } }
                    )
                }
                DSEdgeToEdge { DSDivider(look: .own("reddit.band")) }
                ForEach(Reply.all) { ReplyView(reply: $0, notices: notices) }
            }
        } topBar: {
            DSTopBar("g/lamps", leading: .close, leadingLabel: "Close", look: .own("small"), actions: [
                action(.search, "Search in replies"), action(ForumGlyphs.tune, "Sort"), action(.moreVertical, "More"),
            ], onLeading: { model.open(page: nil) }, actionsContent: {
                Face.photo(.five).avatar(.small, label: "Your profile")
            })
        } bottomBar: {
            DSToolbar(accessibilityLabel: "Reply") {
                DSTextInput(text: $words, placeholder: "Say something kind", adornment: .leadingIcon, leadingIcon: .plus, accessibilityLabel: "Your reply", look: .quiet)
            }
        } floating: {
            VStack(alignment: .trailing, spacing: theme.space.md) {
                DSSnackbarHost(notices.host)
                DSFloatingActionButton(.chevronDown, labelContent: "Next reply", size: .small) { notices.tap("Next reply") }
            }
        }
    }

    private func action(_ glyph: DSGlyph, _ label: String) -> DSBarAction {
        DSBarAction(glyph, label: label) { notices.tap(label) }
    }
}

/// Two parts beside each other, of which the second has a share of the width.
private struct ShareColumns: Layout {
    let end: CGFloat
    let spacing: CGFloat

    private func widths(_ width: CGFloat) -> [CGFloat] { [width * (1 - end) - spacing, width * end] }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions().width
        return CGSize(width: width, height: zip(subviews, widths(width)).map { $0.sizeThatFits(ProposedViewSize(width: $1, height: nil)).height }.max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var x = bounds.minX
        for (view, width) in zip(subviews, widths(bounds.width)) {
            view.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(width: width, height: nil))
            x += width + spacing
        }
    }
}

// MARK: Profile

/// Follows the layout of a person's own page in the Reddit app.
private struct ForumProfileScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ForumScaffold(place: "Me", notices: notices) {
            ScreenGroup {
                DSSplitRow(align: .top) {
                    Face.photo(.five).avatar(.xxl, label: "Your picture")
                } end: {
                    DSButton("Edit", emphasis: .secondary, size: .medium, look: .snug) { notices.tap("Edit") }
                    DSButton("Invite", size: .medium, look: .snug) { notices.tap("Invite") }
                }
                VStack(alignment: .leading, spacing: 0) {
                    DSText("Robin of the Quay", role: .title)
                    DSText("On the north quay since spring", role: .caption, tone: .muted)
                    WrapLayout(spacing: theme.space.lg, lines: 0) { lead("Opening hours"); lead("Lamp list") }
                    figures
                }
                DSEdgeToEdge {
                    DSTabs(["Diary", "Maps", "Songs", "Notes"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "Diary"), width: .fill, look: .own("reddit.page"))
                }
                ScreenColumn {
                    DSButton("Only with pictures", emphasis: .secondary, size: .compact, leadingIcon: ForumGlyphs.tune, look: .sift) { notices.tap("Only with pictures") }
                    DSSurface(level: .raised, look: .own("reddit.row"), action: { notices.tap("Guests can read this page from May") }) {
                        DSSplitRow {
                            HStack(spacing: theme.space.md) { DSIcon(.eye, size: .small); DSText("Guests can read this page from May") }
                        } end: { DSIcon(.chevronRight, size: .small) }
                    }
                }
                WideLine()
                Post(
                    name: "g/smallharbours", when: "5w", face: .photo(.three), title: "I counted the lamps on the north quay so that you do not have to",
                    votes: "88", replies: "31", isVoted: true, notices: notices
                ) { DSImage(.sample(.six), ratio: .wide, accessibilityLabel: "Lit windows at night") }
                WideLine()
                Post(name: "g/slowbread", when: "3mo", face: .letters("SB"), title: "The apple starter: an update", votes: "140", replies: "26", notices: notices) {
                    DSText("My grandmother was right.", tone: .muted)
                }
            }
        } topBar: {
            DSTopBar(actions: [
                DSBarAction(.search, label: "Search your page") { notices.tap("Search your page") }, DSBarAction(.settings, label: "Settings") { notices.tap("Settings") },
                DSBarAction(.moreVertical, label: "More") { notices.tap("More") },
            ], leadingContent: { DSButton("robin_oakes", emphasis: .tertiary, size: .compact, trailingIcon: .chevronDown) { notices.tap("robin_oakes") } })
        }
    }

    private func lead(_ label: String) -> some View {
        DSButton(label, emphasis: .tertiary, size: .compact, trailingIcon: .chevronRight, look: .lead) { notices.tap(label) }
    }

    /// Spread over the width, or under each other where they do not fit.
    private var figures: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 0) {
                figure("212", "Lamps")
                between
                figure("14", "Quays")
                between
                figure("38", "Walks")
                between
                figure("3", "Boats")
            }
            .fixedSize(horizontal: false, vertical: true)
            WrapLayout(spacing: theme.space.sm, lines: 0) { figure("212", "Lamps"); figure("14", "Quays"); figure("38", "Walks"); figure("3", "Boats") }
        }
    }

    private var between: some View {
        Group { Spacer(minLength: theme.space.sm); DSDivider(axis: .vertical); Spacer(minLength: theme.space.sm) }
    }

    private func figure(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 0) { DSText(value, role: .bodyStrong); DSText(label, role: .micro, tone: .muted) }.fixedSize().accessibilityElement(children: .combine)
    }
}

// MARK: News

/// Follows the layout of the page of notices in the Reddit app.
private struct ForumNewsScreen: View {
    @State private var isAnswered = false
    @State private var isFolded = false
    @State private var notices = ScreenNotices()

    private struct Item {
        let title, words, when: String
        let face: Face
        var picture: DSSamplePicture?
    }

    private static let near = [
        Item(title: "g/smallharbours", words: "The harbour master has read your list of lamps and has questions", when: "40m", face: .photo(.three), picture: .six),
        Item(title: "Your loaf in g/slowbread", words: "Somebody baked it again with rye and it came out better. They are sorry", when: "5h", face: .letters("SB"), picture: .one),
        Item(title: "g/hillwalking", words: "Fog again. Bring a whistle", when: "4d", face: .photo(.one), picture: .two),
        Item(title: "Lamp of the month", words: "Yours came second. The winner is a bicycle light in a jam jar", when: "3w", face: .glyph(.star)),
    ]
    private static let far = [
        Item(title: "g/nighttrains", words: "Which window seat has the heater?", when: "6d", face: .photo(.two), picture: .four),
        Item(title: "g/cyclecommute", words: "Someone knitted a cover for the bell", when: "2w", face: .letters("CC"), picture: .five),
    ]

    var body: some View {
        ForumScaffold(place: "News", notices: notices) {
            VStack(alignment: .leading, spacing: 0) {
                if !isAnswered { DSPageSection(ground: .sunken) { question } }
                news(Self.near)
                DSSplitRow(glyphEdge: .end) { DSText("From further away", role: .bodyStrong) } end: {
                    DSIconButton(isFolded ? .chevronDown : .chevronUp, accessibilityLabel: isFolded ? "Show what is further away" : "Hide what is further away", emphasis: .tertiary) { isFolded.toggle() }
                }
                if !isFolded { news(Self.far) }
            }
        } topBar: {
            DSTopBar("News", leading: .menu, leadingLabel: "Menu", leadingAction: .menuWithNews, actions: [
                DSBarAction(.moreVertical, label: "More") { notices.tap("More") }, DSBarAction(.mailOpen, label: "Mark all as read") { notices.tap("Mark all as read") },
            ], onLeading: { notices.tap("Menu") }, below: {
                DSEdgeToEdge(kind: .scroll) {
                    DSTabs(["Unread", "Everything"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "Unread"), look: .own("reddit.news")).accessibilityLabel("News")
                }
            })
        }
    }

    private var question: some View {
        DSCard(look: .quiet, content: {
            ScreenColumn {
                ScreenGroup {
                    DSSplitRow(glyphEdge: .end) { DSText("Quiet after ten?", role: .labelSmall) } end: {
                        DSIconButton(.close, accessibilityLabel: "Put this away", emphasis: .tertiary, size: .compact) { isAnswered = true }
                    }
                    DSText("What comes in at night can wait in a pile and be there with your morning coffee.", role: .caption, tone: .muted)
                }
                DSSplitRow {} end: {
                    DSButton("Leave it", emphasis: .tertiary, size: .compact, look: .count) { isAnswered = true }
                    DSButton("Hold it", size: .compact, look: .count) { notices.tap("Hold it") }
                }
            }
        })
    }

    private func news(_ items: [Item]) -> some View {
        DSPageSection(ground: .raised, look: .own("reddit.list")) {
            DSListGroup {
                ForEach(items, id: \.title) { item in
                    DSListItem(
                        item.title, subtitle: item.words, meta: item.when, lines: .three, leading: .avatar, trailing: item.picture == nil ? .none : .control, look: .own("reddit.news"),
                        action: { notices.tap(item.title) }, leadingContent: { item.face.avatar(.small) },
                        trailingContent: { if let picture = item.picture { DSImage(.sample(picture), look: .small) } }
                    )
                }
            }
        }
    }
}
