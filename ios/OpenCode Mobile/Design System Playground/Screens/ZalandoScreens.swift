import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DrawnScreen {
    /// The screens after pictures of the app that `zalando` is modelled on.
    static let zalando = [
        DrawnScreen(
            "refZalandoHome",
            "Made for Zalando, light. An offer with links in it, a maker with a wide picture and a row of things, a fan of three things, and pictures of uneven height in two columns."
        ) { ShopFeedScreen() },
        DrawnScreen("refZalandoFind", "Made for Zalando, light. A search field, three places to dress for and a long list of kinds of clothes.") { ShopIndexScreen() },
        DrawnScreen("refZalandoList", "Made for Zalando, light. Rows with a tall picture, a price with what it was and buttons at the end, and a tip between them.") {
            KeptListScreen()
        },
        DrawnScreen(
            "refZalandoBoards", "Made for Zalando, light. What was kept as one large picture and four small ones, a bundle, and bundles by neighbours on a grey ground."
        ) { KeptBoardsScreen() },
        DrawnScreen("refZalandoAccount", "Made for Zalando, light. A card with a level, a loud title, three chips beside a button, and rows under a grey band.") {
            WardrobeScreen()
        },
    ]
}

// MARK: Things for sale

private struct Ware {
    let maker, name, now, art: String
    var was, off: String?
    var isKept = false

    var source: DSImageSource { .image(Image(art)) }

    static let coat = Ware(maker: "Otter & Oak", name: "Long coat with horn buttons", now: "€ 129.00", art: "shopCoat", was: "€ 184.00", off: "-30%", isKept: true)
    static let jumper = Ware(maker: "Tuesday Mill", name: "Striped boat jumper", now: "€ 58.50", art: "shopJumper")
    static let boot = Ware(maker: "Pell", name: "Rain boots, low heel", now: "€ 74.00", art: "shopBoot")
    static let trousers = Ware(maker: "Otter & Oak", name: "Wide canvas trousers", now: "€ 41.00", art: "shopTrousers", was: "€ 82.00", off: "-50%")
    static let satchel = Ware(maker: "Lindqvist Bags", name: "Half moon satchel", now: "€ 96.00", art: "shopSatchel", isKept: true)
    static let jacket = Ware(maker: "Tuesday Mill", name: "Garden jacket in wax cotton", now: "€ 110.00", art: "shopJacket")
}

/// What is kept or not, which every heart on a page changes.
private struct Heart: View {
    let ware: Ware
    @State private var isKept: Bool

    init(_ ware: Ware, isKept: Bool? = nil) {
        self.ware = ware
        _isKept = State(initialValue: isKept ?? ware.isKept)
    }

    var body: some View {
        DSIconButton(
            .heart, glyphFill: isKept ? .solid : .outline, accessibilityLabel: "\(isKept ? "Forget" : "Keep") \(ware.name)", emphasis: .secondary, size: .compact, look: .onPicture
        ) { isKept.toggle() }
    }
}

/// A thing on the colour of the page, where an Image would bring a ground of its own.
private struct WareOnPage: View {
    let ware: Ware
    let radius: CGFloat
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Color.clear.overlay { Image(ware.art).resizable().scaledToFit() }
            .background(theme.colors.bg, in: RoundedRectangle(cornerRadius: radius, style: .continuous))
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            .accessibilityElement()
            .accessibilityLabel(ware.name)
            .accessibilityAddTraits(.isImage)
    }
}

/// An amount that no longer holds.
private struct FormerPrice: View {
    let amount: String
    let role: DSTextRole

    var body: some View { DSText(amount, role: role, tone: .muted).strikethrough().accessibilityLabel("Was \(amount)") }
}

// MARK: Parts of every page

private struct ShopTabBar: View {
    let place: String
    let notices: ScreenNotices

    var body: some View {
        DSTabBar([
            DSTabBarItem(id: "Today", glyph: .home, label: "Today"), DSTabBarItem(id: "Look", glyph: .search, label: "Look"),
            DSTabBarItem(id: "Kept", glyph: .heart, label: "Kept", badge: .count(14, accessibilityLabel: "14 things")),
            DSTabBarItem(id: "Bag", glyph: .bag, label: "Bag"), DSTabBarItem(id: "You", glyph: .user, label: "You"),
        ], selection: notices.staying(on: place), labels: .none)
    }
}

/// Small words with an info glyph, before them or after.
private struct Noted: View {
    let words: String
    var isAfter = false
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(spacing: theme.space.sm) {
            if !isAfter { info }
            DSText(words, role: .overline, tone: .muted)
            if isAfter { info }
        }
    }

    private var info: some View { DSIcon(.info, size: .small, tone: .muted) }
}

private struct QuietButton: View {
    let glyph: DSGlyph
    let label: String
    let notices: ScreenNotices

    init(_ glyph: DSGlyph, _ label: String, notices: ScreenNotices) {
        self.glyph = glyph
        self.label = label
        self.notices = notices
    }

    var body: some View { DSIconButton(glyph, accessibilityLabel: label, emphasis: .tertiary) { notices.tap(label) } }
}

// MARK: Feed

/// Follows the layout of the first tab in the Zalando app.
private struct ShopFeedScreen: View {
    @State private var current = 0
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let shown = [Ware.satchel, .boot, .jumper, .jacket, .trousers]

    var body: some View {
        DSScreenScaffold(look: .tight, floatingEdge: .attached, startPlace: .side) {
            ScreenColumn {
                ScreenGroup {
                    DSSplitRow(glyphEdge: .end) { DSText("Fresh off the rail", role: .title) } end: {
                        DSButton("Regular", emphasis: .secondary, size: .mini, leadingIcon: .star) { notices.tap("Regular") }
                        QuietButton(.bell, "News", notices: notices)
                    }
                    Noted(words: "Why you see these")
                    offer
                }
                maker
                DSSurface(level: .sunken) { fan }
                columns
            }
            // Without a Top Bar the app starts its page nearer to the status bar.
            .padding(.top, -theme.space.md)
        } bottomBar: {
            ShopTabBar(place: "Today", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        } floatingStart: {
            DSFloatingActionButton(.sparkles, labelContent: "Ask for advice") { notices.tap("Ask for advice") }
        }
    }

    /// In the inverse colours, with links along its foot that run to its end.
    private var offer: some View {
        let pad = theme.component("surface").space("pad")
        return DSSurface(level: .inverse) {
            VStack(alignment: .leading, spacing: theme.space.xs) {
                VStack(alignment: .leading, spacing: 0) {
                    DSText("Wool week, a third less", role: .heading, tone: .inverse)
                    DSText("Until the first snow", role: .heading, tone: .inverse)
                }
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: theme.space.md) {
                        ForEach(["Jumpers", "Coats", "Scarves", "Socks", "Blankets", "Gloves"], id: \.self) { label in DSLink(label) { notices.tap(label) } }
                    }
                    .padding(.trailing, pad)
                }
                .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
                .dsTheme(style: theme.overriding("link", ["underline": "none"]).style, themeID: theme.colorTheme.id, dark: !theme.isDark)
                .padding(.trailing, -pad)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var maker: some View {
        ScreenGroup {
            VStack(alignment: .leading, spacing: 0) {
                WrapLayout(spacing: 0, lines: 0, isCentered: true) {
                    DSText("Lindqvist Bags", role: .caption)
                    DSButton("Get news", emphasis: .tertiary, size: .compact, leadingIcon: .plus, look: .own("zalando.link")) { notices.tap("Get news") }
                }
                Noted(words: "Paid for by the maker", isAfter: true)
            }
            VStack(spacing: theme.space.xs) {
                filled(DSImage(.image(Image("shopRailBrown")), ratio: .free, accessibilityLabel: "Three brown coats on a rail"), 25 / 12)
                DSCarousel(kind: .peek, itemWidth: .units(105), look: .tight, count: Self.shown.count, current: $current, accessibilityLabel: "From Lindqvist Bags") { index in
                    let ware = Self.shown[index]
                    DSPictureOverlay(mode: .theme) {
                        filled(DSImage(ware.source, fit: .contain, ratio: .free, accessibilityLabel: ware.name), 5 / 7)
                    } topEnd: { Heart(ware) }
                }
            }
            DSSplitRow(glyphEdge: .end) {
                VStack(alignment: .leading, spacing: 0) { DSText("Lindqvist Bags"); DSText("Carry less, further", role: .bodyStrong) }
            } end: { QuietButton(.more, "More about this", notices: notices) }
        }
    }

    private func filled(_ picture: DSImage, _ ratio: CGFloat) -> some View {
        Color.clear.aspectRatio(ratio, contentMode: .fit).overlay { picture }
    }

    /// Three things held like cards, the middle one in front.
    private var fan: some View {
        HStack(spacing: 0) {
            held(.boot).rotationEffect(.degrees(-12))
            DSPictureOverlay(mode: .theme) {
                DSImage(Ware.jumper.source, fit: .contain, ratio: .tall, accessibilityLabel: Ware.jumper.name)
            } topEnd: { Heart(.jumper, isKept: true) }.scaleEffect(1.2).zIndex(1)
            held(.satchel).rotationEffect(.degrees(12))
        }
    }

    private func held(_ ware: Ware) -> some View {
        Color.clear.aspectRatio(3 / 4, contentMode: .fit).overlay { WareOnPage(ware: ware, radius: theme.shape.sm) }
    }

    private var columns: some View {
        HStack(alignment: .top, spacing: theme.space.sm) {
            ScreenGroup {
                story("shopRailDark", .tall, "Dark coats on a rail")
                WrapLayout(spacing: theme.space.sm, lines: 0, isCentered: true) { DSAvatar("V", size: .tiny); DSText("verabastes", role: .caption) }
            }
            .frame(maxWidth: .infinity)
            ScreenColumn {
                VStack(alignment: .leading, spacing: theme.space.xs) {
                    story("shopRailGreen", .square, "Green and ochre on a rail")
                    DSText("Seven ways with moss", role: .label)
                }
                DSCard("Slow reads", emphasis: .tonal, content: { story("shopRailBlue", .square, "Blue and red on a rail") })
            }
            .frame(maxWidth: .infinity)
        }
    }

    private func story(_ name: String, _ ratio: DSImage.Ratio, _ label: String) -> DSImage { DSImage(.image(Image(name)), ratio: ratio, accessibilityLabel: label) }
}

// MARK: Where to look

/// Follows the layout of the second tab in the Zalando app.
private struct ShopIndexScreen: View {
    @State private var search = ""
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let kinds = [
        "Coats", "Jumpers", "Rainwear", "Walking trousers", "Boots", "Thick socks", "Hats and scarves", "Gloves", "Rucksacks", "Last pairs, half price", "Second layers",
        "Nightwear", "Mending kits",
    ]

    var body: some View {
        DSScreenScaffold(look: .tight) {
            DSEdgeToEdge(flush: .top) {
                DSListGroup {
                    ForEach(Self.kinds, id: \.self) { kind in
                        DSListItem(kind, trailing: .chevron, tone: kind.hasPrefix("Last") ? .danger : .default, toneOf: .row, look: .own("zalando.way"), action: { notices.tap(kind) })
                    }
                }
                .padding(.horizontal, theme.component("screenScaffold", look: DSScreenScaffoldLook.tight).space("padX"))
            }
        } topBar: {
            DSTopBar(search: DSSearchField(text: $search, placeholder: "Find a coat", clearLabel: "Clear", trailing: {
                DSIconButton(.sparkles, accessibilityLabel: "Ask for advice", emphasis: .secondary, size: .match, look: .quiet) { notices.tap("Ask for advice") }
            }), below: {
                DSEdgeToEdge(kind: .scroll) {
                    DSTabs(["Town", "Hills", "Sea"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "Hills"), width: .fill)
                        .accessibilityLabel("Where you will wear it")
                }
            })
        } bottomBar: {
            ShopTabBar(place: "Look", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}

// MARK: Kept and sorted

/// One large picture beside small ones, which share the rest line by line.
private struct Mosaic: Layout {
    /// The width of the large one against that of a small one.
    let share: CGFloat
    let columns, rows: Int
    let ratio, gap: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions().width
        return CGSize(width: width, height: width / ratio)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let unit = (bounds.width - gap * CGFloat(columns)) / (share + CGFloat(columns)), height = (bounds.height - gap * CGFloat(rows - 1)) / CGFloat(rows)
        for (index, view) in subviews.enumerated() {
            guard index > 0 else {
                view.place(at: bounds.origin, proposal: ProposedViewSize(width: unit * share, height: bounds.height))
                continue
            }
            let column = CGFloat((index - 1) % columns), row = CGFloat((index - 1) / columns)
            view.place(
                at: CGPoint(x: bounds.minX + unit * share + gap + (unit + gap) * column, y: bounds.minY + (height + gap) * row), proposal: ProposedViewSize(width: unit, height: height)
            )
        }
    }
}

/// Some things that go together, with a name.
private struct Bundle: View {
    let title, count: String
    let wares: [Ware]
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.xs) {
            DSSurface(level: .sunken, look: .tight) {
                Mosaic(share: 4, columns: 1, rows: 3, ratio: 9 / 10, gap: theme.space.xs) {
                    ForEach(wares, id: \.name) { WareOnPage(ware: $0, radius: theme.shape.xs) }
                }
            }
            VStack(alignment: .leading, spacing: 0) { DSText(title, role: .labelSmall); DSText(count, role: .overline) }
        }
    }
}

/// Follows the layout of the third tab in the Zalando app.
private struct KeptBoardsScreen: View {
    @State private var current = 0
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let neighbours = [
        Bundle(title: "Mushroom season", count: "21 things", wares: [.jacket, .boot, .jumper, .satchel]),
        Bundle(title: "Opera, back row", count: "6 things", wares: [.satchel, .coat, .trousers, .boot]),
        Bundle(title: "First boat out", count: "12 things", wares: [.jumper, .trousers, .boot, .coat]),
    ]

    var body: some View {
        DSScreenScaffold(look: .roomy) {
            VStack(alignment: .leading, spacing: theme.space.xxl) {
                ScreenColumn {
                    ScreenGroup {
                        DSSplitRow(glyphEdge: .end) {
                            VStack(alignment: .leading, spacing: 0) { DSText("Kept", role: .title); DSText("14 things", role: .caption, tone: .muted) }
                        } end: { QuietButton(.chevronRight, "All that you kept", notices: notices) }
                        Mosaic(share: 2.3, columns: 2, rows: 2, ratio: 5 / 3, gap: theme.space.xs) {
                            ForEach([Ware.coat, .jumper, .boot, .satchel, .trousers], id: \.name) { DSImage($0.source, fit: .contain, ratio: .free, accessibilityLabel: $0.name) }
                        }
                        .environment(\.dsTheme, theme.overriding("image", ["radius": "xs"]))
                    }
                    ScreenGroup {
                        DSSectionHeader("Your bundles")
                        DSGrid(columns: .two) { Bundle(title: "For the ferry", count: "9 things", wares: [.trousers, .boot, .satchel, .jumper]) }
                    }
                }
                DSPageSection(ground: .subtle) {
                    ScreenColumn {
                        ScreenGroup { DSText("Bundles by neighbours", role: .title); DSText("Borrow an idea for the weekend", role: .caption) }
                        DSEdgeToEdge(kind: .scroll) {
                            DSCarousel(
                                kind: .peek, itemWidth: .units(160), look: .roomy, count: Self.neighbours.count, current: $current, accessibilityLabel: "Bundles by neighbours"
                            ) { Self.neighbours[$0] }
                        }
                    }
                }
            }
            .padding(.top, -theme.space.md)
        } bottomBar: {
            ShopTabBar(place: "Kept", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        } floatingCenter: {
            DSButton("Tie a bundle", size: .medium, leadingIcon: .grid, look: .own("zalando.block")) { notices.tap("Tie a bundle") }
        }
    }
}

// MARK: Kept things

/// One kept thing. List Item takes neither a large picture nor several lines and buttons, so the screen lays it out.
private struct KeptRow: View {
    let ware: Ware
    var size: String?
    var lowest: (amount: String, off: String)?
    var isGone = false
    let notices: ScreenNotices
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var textSize

    var body: some View {
        HStack(alignment: .top, spacing: textSize.isAccessibilitySize ? theme.space.sm : theme.space.lg) {
            DSImage(ware.source, fit: .contain, ratio: .free, accessibilityLabel: ware.name)
                .environment(\.dsTheme, theme.overriding("image", ["radius": "xs"]))
                .frame(width: theme.size.touch * 2 + theme.space.xs)
                .frame(minHeight: theme.size.touch * 3 - theme.space.xxs, maxHeight: .infinity)
            if textSize.isAccessibilitySize {
                // Beside the buttons the longest words would break.
                VStack(alignment: .leading, spacing: 0) { words; buttons }.padding(.vertical, theme.space.sm).padding(.trailing, theme.space.sm).frame(maxWidth: .infinity, alignment: .leading)
            } else {
                words.padding(.top, theme.space.sm).frame(maxWidth: .infinity, alignment: .leading)
                buttons.padding(.top, theme.space.sm)
            }
        }
        // The picture fills the row from line to line.
        .fixedSize(horizontal: false, vertical: true)
    }

    private var words: some View {
        VStack(alignment: .leading, spacing: theme.space.xs) {
            VStack(alignment: .leading, spacing: 0) { DSText(ware.maker, role: .label); DSText(ware.name, role: .caption) }
            if let lowest {
                VStack(alignment: .leading, spacing: 0) {
                    DSText(ware.now, tone: .danger)
                    earlier("Before:", ware.was ?? "", ware.off ?? "")
                    earlier("Lowest this month:", lowest.amount, lowest.off)
                }
            } else if let was = ware.was {
                line(theme.space.sm) { DSText(ware.now, role: .bodyStrong, tone: .danger); FormerPrice(amount: was, role: .body) }
            } else {
                DSText(ware.now, role: .bodyStrong)
            }
            if lowest == nil, let size { DSText(size, role: .caption, tone: .muted) }
            if isGone {
                DSTag("All gone", tone: .danger, look: .quiet)
            } else {
                line(theme.space.xs) { DSTag("Regular", look: .plain); DSText("With you by Friday", role: .caption) }
            }
        }
    }

    private var buttons: some View {
        let line = textSize.isAccessibilitySize ? AnyLayout(HStackLayout(spacing: 0)) : AnyLayout(VStackLayout(spacing: 0))
        return line {
            QuietButton(.more, "More about \(ware.name)", notices: notices)
            Spacer(minLength: 0)
            button(.bell, "Tell me when \(ware.name) gets cheaper", .secondary)
            if !isGone { button(.bag, "Put \(ware.name) in the bag", .primary) }
        }
    }

    private func button(_ glyph: DSGlyph, _ label: String, _ emphasis: DSIconButton.Emphasis) -> some View {
        DSIconButton(glyph, accessibilityLabel: label, emphasis: emphasis, size: .match, look: emphasis == .secondary ? .quiet : nil) { notices.tap(label) }
    }

    private func earlier(_ words: String, _ amount: String, _ off: String) -> some View {
        line(theme.space.xs) { DSText(words, role: .overline, tone: .muted); FormerPrice(amount: amount, role: .overline); DSText(off, role: .overline, tone: .danger) }
    }

    /// Beside each other as far as there is room.
    private func line(_ gap: CGFloat, @ViewBuilder _ content: () -> some View) -> some View { WrapLayout(spacing: gap, lines: 0, isCentered: true) { content() } }
}

/// Follows the layout of a list under the third tab in the Zalando app.
private struct KeptListScreen: View {
    @State private var season: String? = "This winter"
    @State private var isTipShown = true
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSScreenScaffold(look: .own("zalando.white")) {
            ScreenColumn {
                DSChips(["This winter", "For spring", "Someday"].map { DSInputOption($0) }, selection: $season, layout: .wrap, accessibilityLabel: "When")
                list([
                    KeptRow(ware: .coat, lowest: ("€ 141.00", "-9%"), notices: notices), KeptRow(ware: .trousers, size: "Kept in size 40", notices: notices),
                ])
                if isTipShown {
                    DSInlineNotice(
                        body: "A coat, its boots and a bag make a good bundle.", tone: .neutral, media: .sample(.five), action: .link, actionLabel: "Tie a bundle",
                        isDismissible: true, dismissLabel: "Dismiss"
                    ) { notices.tap("Tie a bundle") } onDismiss: { isTipShown = false }
                }
                list([
                    KeptRow(ware: .satchel, size: "Fits every shoulder", isGone: true, notices: notices), KeptRow(ware: .jumper, size: "Kept in size M", notices: notices),
                ])
            }
        } topBar: {
            DSTopBar("Kept", leading: .back, leadingLabel: "Back", look: .own("ruled"), onLeading: { model.open(page: nil) })
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private func list(_ rows: [KeptRow]) -> some View {
        DSEdgeToEdge {
            VStack(spacing: 0) {
                DSListGroup { ForEach(rows, id: \.ware.name) { $0 } }
                DSDivider()
            }
        }
    }
}

// MARK: Account

/// Follows the layout of the last tab in the Zalando app.
private struct WardrobeScreen: View {
    @State private var place: String? = "Cabin"
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let rows: [(glyph: DSGlyph, title: String, tag: String?)] = [
        (.palette, "Colours that suit you", nil), (.ruler, "Measurements", nil), (.refresh, "At the tailor", "Two there"), (.calendar, "Airing days", nil),
        (.users, "Who may borrow", nil), (.map, "Shops near by", nil), (.edit, "Washing notes", nil),
    ]

    var body: some View {
        DSScreenScaffold(look: .roomy) {
            VStack(alignment: .leading, spacing: theme.space.xl) {
                level
                ScreenColumn {
                    DSText("What hangs here", role: .display)
                    choice
                }
                VStack(spacing: 0) {
                    DSSectionHeader("Your clothes").environment(\.dsTheme, theme.overriding("sectionHeader", ["band": "sunken"]))
                    DSListGroup { ForEach(Self.rows, id: \.title) { row($0.glyph, $0.title, $0.tag) } }
                }
            }
            .padding(.top, -theme.space.sm)
        } bottomBar: {
            ShopTabBar(place: "You", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private var level: some View {
        DSCard(emphasis: .tonal, look: .own("zalando.level"), content: {
            DSSplitRow(glyphEdge: .end) {
                ScreenColumn {
                    WrapLayout(spacing: theme.space.sm, lines: theme.space.sm, isCentered: true) {
                        DSText("You are a", role: .bodyStrong)
                        DSTag("Regular", leadingIcon: .star, look: .plain)
                    }
                    DSText("Three coats mended", role: .heading)
                    VStack(alignment: .leading, spacing: 0) {
                        DSText("Two more and the next one is on us.", role: .caption)
                        DSText("Bring them before the first frost.", role: .caption)
                    }
                }
            } end: { QuietButton(.chevronRight, "What a regular gets", notices: notices) }
        })
    }

    /// The chips and a button on one line, with a line between them.
    private var choice: some View {
        WrapLayout(spacing: theme.space.sm, lines: theme.space.sm, isCentered: true) {
            DSChips(["Town", "Cabin", "Boat"].map { DSInputOption($0) }, selection: $place, layout: .wrap, accessibilityLabel: "Which one")
            HStack(spacing: theme.space.sm) {
                DSDivider(axis: .vertical, look: .own("zalando.between")).frame(height: theme.size.controlLg)
                DSButton("Pack", emphasis: .secondary, look: .own("zalando.plain")) { notices.tap("Pack") }
            }
        }
    }

    private func row(_ glyph: DSGlyph, _ title: String, _ tag: String?) -> some View {
        DSListItem(
            title, leading: .icon, trailing: tag == nil ? .chevron : .control, look: .own("zalando.way"), action: { notices.tap(title) }, leadingContent: { DSIcon(glyph) },
            trailingContent: { if let tag { HStack(spacing: theme.space.sm) { DSTag(tag, look: .quiet); DSIcon(.chevronRight, size: .large).dsIconInTextColor() } } }
        )
    }
}
