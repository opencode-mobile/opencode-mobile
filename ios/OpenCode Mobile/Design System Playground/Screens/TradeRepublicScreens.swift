import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DrawnScreen {
    /// The screens after pictures of the app that `traderepublic` is modelled on.
    static let tradeRepublic: [DrawnScreen] = [
        DrawnScreen(
            "refTradeRepublicHome",
            "Made for Trade Republic, dark. A total with its change, a line over a time range, short news, and a list of things owned, each with a small line."
        ) { ShelfScreen() },
        DrawnScreen(
            "refTradeRepublicBrowse",
            "Made for Trade Republic, dark. Three choices, a few indexes, small cards with a line each, a map of blocks, and a search field over the end."
        ) { HarbourScreen() },
        DrawnScreen("refTradeRepublicProfile", "Made for Trade Republic, dark. A name, three small cards in a row, and a short list of odds and ends.") { OwnerScreen() },
        DrawnScreen("refTradeRepublicPin", "Made for Trade Republic, dark. Four hidden digits and a number pad.") { CodeScreen() },
    ]
}

// MARK: Parts

/// A workshop one can own a piece of. The logos are drawings of our own.
private struct Workshop {
    let name, logo: String
    let isUp: Bool
    let change: String
}

/// A made-up run of values, the same every time. `seed` picks the run, `lift` how far it ends above its start.
private func wander(_ seed: Int, lift: Double, count: Int = 72) -> [Double] {
    // In floating point, as the web's: the products are larger than it holds exactly, and the runs have to be the same.
    var n = Double(seed), at = 0.0
    let steps = (0 ..< count).map { _ in
        n = (n * 1_103_515_245 + 12345).truncatingRemainder(dividingBy: 2_147_483_648)
        at += n / 2_147_483_648 - 0.5
        return at
    }
    let last = Double(count - 1)
    return steps.indices.map { i in 100 + (steps[i] - steps[count - 1] * Double(i) / last) * 4 + lift * Double(i) / last }
}

/// A line beside or over a few words. It says nothing the words do not.
private struct SmallLine: View {
    let seed: Int
    let isUp: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSCharts(points: wander(seed, lift: isUp ? 5 : -5, count: 24).map { DSChartPoint("", value: $0) }, height: 20, accessibilityLabel: "", summary: "", emptyText: "")
            .frame(width: theme.size.controlMd)
            .accessibilityHidden(true)
    }
}

/// A change with its direction, in the colour of its sign.
private struct Change: View {
    let isUp: Bool
    let value: String
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(spacing: theme.space.xs) {
            DSIcon(isUp ? .triangleUp : .triangleDown, size: .small, tone: isUp ? .success : .danger, fill: .solid)
            DSStatusLabel("\(isUp ? "+" : "-")\(value)", tone: isUp ? .success : .danger).fixedSize()
        }
        .accessibilityElement(children: .combine)
    }
}

private struct Logo: View {
    let name: String
    var size = DSAvatar.Size.mini

    var body: some View { DSAvatar("", size: size, content: .image, source: .drawing(name)) }
}

/// A piece of news in the middle.
private struct News: View {
    let notices: ScreenNotices
    private static let words = "Lantern week: no fees until Sunday"

    var body: some View {
        DSButton(Self.words, emphasis: .secondary, size: .compact, leadingIcon: .gift, look: .quiet) { notices.tap(Self.words) }
            .frame(maxWidth: .infinity)
    }
}

/// The names of the two pages. On the page about the person neither is chosen.
private struct Pages: View {
    let isFirst: Bool
    let notices: ScreenNotices

    var body: some View {
        DSSplitRow {
            DSTabs(["Shelf", "Purse"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: isFirst ? "Shelf" : ""), look: .title)
        } end: {
            DSAvatar("O", size: .small, accessibilityLabel: "Odile", look: isFirst ? .quiet : nil)
        }
    }
}

/// Two large buttons that stay over the page.
private struct LookAndMove: View {
    let notices: ScreenNotices

    var body: some View {
        DSButtonGroup([
            DSButtonGroupItem("Find a shop", trailingIcon: .search) { notices.tap("Find a shop") },
            DSButtonGroupItem("Swap jars", trailingIcon: .swap) { notices.tap("Swap jars") },
        ], distribution: .fill, accessibilityLabel: "What to do")
    }
}

private struct Part<Content: View>: View {
    let title: String
    @ViewBuilder let content: Content

    var body: some View {
        ScreenGroup {
            DSSectionHeader(title)
            content
        }
    }
}

// MARK: What one owns

/// Follows the first page of the Trade Republic app.
private struct ShelfScreen: View {
    private static let ranges = ["Week", "Month", "Season", "Year", "Ever"]
    private static let short = [
        ("Since breakfast", Workshop(name: "Kestrel Kites", logo: "kite", isUp: true, change: "6.02%")),
        ("On the quay", Workshop(name: "Tidewater", logo: "wave", isUp: true, change: "0.48%")),
        ("After the rain", Workshop(name: "Oddfellow", logo: "loaf", isUp: false, change: "1.37%")),
    ]
    private static let news = ["Lanterns are lit all week", "A jar for each umbrella", "Slips for last year"]
    private static let owned = [
        ("€\u{A0}2,310.40", "0.31%", Workshop(name: "Kestrel Kites", logo: "kite", isUp: true, change: "6.02%")),
        ("€\u{A0}1,874.15", "0.22%", Workshop(name: "Oddfellow Bakeries", logo: "loaf", isUp: false, change: "1.37%")),
        ("€\u{A0}1,102.90", "1.05%", Workshop(name: "Tidewater Ferries", logo: "wave", isUp: true, change: "0.48%")),
        ("€\u{A0}3,124.62", "0.09%", Workshop(name: "Hundred Shops", logo: "tile", isUp: true, change: "3.75%")),
    ]

    @State private var range = "Year"
    @State private var isToday = false
    @State private var width: CGFloat = 0
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ScreenBlocks {
                News(notices: notices)
                Pages(isFirst: true, notices: notices)
                total
                DSEdgeToEdge(kind: .scroll) { DSTabs(Self.ranges.map { DSTabsItem(id: $0, label: $0) }, selection: $range) }
                line
                ScreenCarousel("In short", width: .units(184), growsWithText: true, count: Self.short.count) { index in
                    let (label, workshop) = Self.short[index]
                    VStack(alignment: .leading, spacing: theme.space.xs) {
                        DSText(label, role: .caption, tone: .muted)
                        HStack(spacing: theme.space.xs) {
                            Logo(name: workshop.logo)
                            DSText(workshop.name, role: .caption)
                            Change(isUp: workshop.isUp, value: workshop.change)
                        }
                    }
                }
                DSCarousel(kind: .peek, itemWidth: .share(1), count: Self.news.count, accessibilityLabel: "News") { news($0) }
                DSSplitRow {
                    DSText("On the shelf", role: .bodyStrong)
                } end: {
                    DSButton(isToday ? "Today" : "This year", emphasis: .tertiary, size: .compact, trailingIcon: .chevronDown, look: .quiet) { isToday.toggle() }
                }
                DSListGroup { ForEach(Self.owned.indices, id: \.self) { row($0) } }
                    .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
            }
        } floating: {
            DSSnackbarHost(notices.host)
        } floatingBar: {
            LookAndMove(notices: notices)
        }
    }

    private var total: some View {
        VStack(alignment: .leading, spacing: theme.space.xs) {
            DSText("All shelves", role: .bodyStrong, tone: .muted)
            ViewThatFits(in: .horizontal) {
                HStack(spacing: theme.space.md) { sums }
                VStack(alignment: .leading, spacing: theme.space.xs) { sums }
            }
        }
    }

    @ViewBuilder private var sums: some View {
        DSText("€\u{A0}8,412.07", role: .title)
        HStack(spacing: theme.space.xs) {
            DSIcon(.triangleUp, size: .small, fill: .solid)
            DSText("+€\u{A0}176.25", role: .bodyStrong)
        }
    }

    /// The library has no long line chart: this is its sparkline, made tall.
    private var line: some View {
        let place = Self.ranges.firstIndex(of: range) ?? 0
        let points = wander(11 + place * 7, lift: Double(6 + place * 2)).enumerated().map { index, value in
            DSChartPoint("Point \(index + 1)", value: value, text: value.formatted(.number.precision(.fractionLength(2))))
        }
        return DSCharts(points: points, height: 144, accessibilityLabel: "Everything you own, \(range)", summary: "Higher at the end than at the start", emptyText: "")
    }

    private func news(_ index: Int) -> some View {
        let title = Self.news[index]
        return DSCard(emphasis: .tonal, content: {
            DSSplitRow(glyphEdge: .end) {
                VStack(alignment: .leading, spacing: theme.space.xxs) {
                    HStack(spacing: theme.space.xs) {
                        DSText(title, role: .bodyStrong)
                        DSIcon(.chevronRight, size: .small)
                    }
                    DSPageIndicator(count: Self.news.count, current: index + 1, accessibilityLabel: "\(index + 1) of \(Self.news.count)")
                }
            } end: {
                DSIconButton(.close, accessibilityLabel: "Put away: \(title)", emphasis: .tertiary, size: .compact) { notices.tap("Put away: \(title)") }
            }
        })
    }

    private func row(_ index: Int) -> some View {
        let (worth, today, workshop) = Self.owned[index]
        return DSListItem(workshop.name, subtitle: worth, lines: .two, leading: .avatar, trailing: .badge, look: .tight, action: { notices.tap(workshop.name) }, leadingContent: {
            Logo(name: workshop.logo)
        }, trailingContent: {
            // The line repeats the change after it, so in a narrow row the name has its room.
            if width >= theme.size.touch * 7 { SmallLine(seed: 31 + index, isUp: workshop.isUp) }
            Change(isUp: workshop.isUp, value: isToday ? today : workshop.change)
        })
    }
}

// MARK: Look around

/// Follows the page for finding things in the Trade Republic app.
private struct HarbourScreen: View {
    private static let places = ["Harbour", "Hills", "Odd ones"]
    private static let indexes = [("Harbour 30", "4,118.20", true, "0.26%"), ("Upland 60", "912.75", false, "0.41%"), ("Isles 12", "2,046.10", true, "0.08%")]
    private static let heard = [
        Workshop(name: "Kestrel", logo: "kite", isUp: true, change: "6.02%"), Workshop(name: "Oddfellow", logo: "loaf", isUp: false, change: "1.37%"),
        Workshop(name: "Tidewater", logo: "wave", isUp: true, change: "0.48%"), Workshop(name: "Old Tile", logo: "tile", isUp: true, change: "2.90%"),
    ]
    private static let odd = [("Kestrel Kites", "kite", true, "64%", "36%"), ("Oddfellow Bakeries", "loaf", false, "28%", "72%")]

    @State private var place: String? = "Harbour"
    @State private var search = ""
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ZStack(alignment: .bottom) {
                VStack(alignment: .leading, spacing: theme.space.xxl) {
                    top
                    ScreenCarousel("Indexes", width: .units(140), growsWithText: true, count: Self.indexes.count) { index in
                        let (name, value, isUp, by) = Self.indexes[index]
                        VStack(alignment: .leading, spacing: theme.space.xs) {
                            DSText(name, role: .caption, tone: .muted)
                            HStack(spacing: theme.space.xs) {
                                DSText(value, role: .caption)
                                Change(isUp: isUp, value: by)
                            }
                        }
                    }
                    Part(title: "Heard on the pier") {
                        ScreenCarousel("Heard on the pier", width: .units(108), growsWithText: true, count: Self.heard.count) { heard(Self.heard[$0], seed: 51 + $0) }
                    }
                    Part(title: "Workshops and boats") { BlockMap(name: "Workshops and boats") }
                    Part(title: "Odd ones") {
                        ScreenCarousel("Odd ones", width: .units(264), growsWithText: true, count: Self.odd.count) { odd($0) }
                    }
                }
                DSBottomFade()
            }
        } floating: {
            DSSnackbarHost(notices.host)
        } floatingBar: {
            DSSearchField(text: $search, placeholder: "Try soup", clearLabel: "Clear", accessibilityLabel: "Search")
            DSIconButton(.filter, accessibilityLabel: "Filter", look: .own("traderepublic.filter")) { notices.tap("Filter") }
        }
    }

    private var top: some View {
        VStack(spacing: 0) {
            // The page is one that was pulled up, and can be pulled down.
            Capsule().fill(theme.colors.borderStrong).frame(width: theme.size.iconLg, height: theme.space.xs)
                .padding(.top, -theme.space.xs).padding(.bottom, theme.space.lg)
                .accessibilityHidden(true)
            ScreenBlocks {
                DSPageHeader("Round the harbour")
                DSEdgeToEdge(kind: .scroll) { DSChips(Self.places.map { DSInputOption($0) }, selection: $place, accessibilityLabel: "What to see") }
            }
        }
    }

    private func heard(_ workshop: Workshop, seed: Int) -> some View {
        DSCard(look: .quiet, content: {
            VStack(alignment: .leading, spacing: 0) {
                Logo(name: workshop.logo)
                SmallLine(seed: seed, isUp: workshop.isUp)
                DSText(workshop.name, role: .labelSmall)
                Change(isUp: workshop.isUp, value: workshop.change)
            }
        })
    }

    private func odd(_ index: Int) -> some View {
        let (name, logo, isUp, more, less) = Self.odd[index]
        return DSCard(emphasis: .tonal, content: {
            ScreenColumn {
                DSSplitRow {
                    Logo(name: logo, size: .tiny)
                    DSText(name, role: .bodyStrong)
                } end: {
                    SmallLine(seed: 71 + index, isUp: isUp)
                }
                DSSplitRow {
                    DSText("Rain", role: .caption, tone: .muted)
                    DSText(less, role: .caption)
                } end: {
                    DSText(more, role: .caption)
                    DSText("Sun", role: .caption, tone: .muted)
                }
            }
        })
    }
}

/// Nine workshops, sized by worth and coloured by their change, with an arrow that says the same as the colour. A drawing in place
/// of a heat map, which the library does not have. A screen reader gets every name and change after it.
private struct BlockMap: View {
    private struct Block {
        let box: CGRect
        let name: String
        let change: Double

        init(_ x: CGFloat, _ y: CGFloat, _ width: CGFloat, _ height: CGFloat, _ name: String, _ change: Double) {
            box = CGRect(x: x, y: y, width: width, height: height)
            self.name = name
            self.change = change
        }

        var isUp: Bool { change > 0 }
        var isTall: Bool { box.height > 60 }
        var signed: String { "\(isUp ? "+" : "-")\(abs(change).formatted())%" }
    }

    private static let blocks = [
        Block(0, 0, 130, 84, "Kite", 0.4), Block(132, 0, 124, 84, "Ferry", 0.7), Block(258, 0, 80, 84, "Wool", 1.6),
        Block(0, 86, 130, 84, "Lamp", 0.2), Block(132, 86, 70, 84, "Oats", -0.9), Block(204, 86, 68, 36, "Reed", 0.5),
        Block(274, 86, 64, 36, "Salt", -2.1), Block(204, 124, 66, 46, "Bell", -0.3), Block(272, 124, 66, 46, "Pear", -1.2),
    ]
    private static let size = CGSize(width: 338, height: 170)

    let name: String
    @Environment(\.dsTheme) private var theme

    private var spoken: String {
        let up = Self.blocks.filter(\.isUp).count, most = Self.blocks.map { $0.box.width * $0.box.height }.max()
        let largest = Self.blocks.filter { $0.box.width * $0.box.height == most }.map(\.name).joined(separator: " and ")
        return "\(name), a drawing of \(Self.blocks.count) blocks: \(up) up, \(Self.blocks.count - up) down. \(largest) are the largest."
    }

    var body: some View {
        ScreenGroup {
            Canvas { context, size in
                context.scaleBy(x: size.width / Self.size.width, y: size.height / Self.size.height)
                for block in Self.blocks { draw(block, in: &context) }
            }
            .aspectRatio(Self.size, contentMode: .fit)
            .accessibilityLabel(spoken)
            .accessibilityChildren {
                VStack { ForEach(Self.blocks, id: \.name) { Text("\($0.name), \($0.signed)") } }
            }
            DSText("Drawn by worth. The arrow is the change.", role: .caption, tone: .muted)
        }
    }

    private func draw(_ block: Block, in context: inout GraphicsContext) {
        let box = block.box, fill = block.isUp ? theme.colors.success : theme.colors.danger
        context.fill(Path(roundedRect: box, cornerRadius: 4), with: .color(theme.colors.bg))
        context.fill(Path(roundedRect: box, cornerRadius: 4), with: .color(fill.opacity(0.6)))
        let side = min(theme.type.overline.size, theme.size.iconSm), font = Font.system(size: side, weight: .bold)
        func write(_ words: String, x: CGFloat, y: CGFloat) {
            // On its baseline, as the web draws it.
            let line = context.resolve(Text(verbatim: words).font(font).foregroundStyle(theme.colors.text)), room = line.measure(in: Self.size)
            context.draw(line, at: CGPoint(x: x, y: y - line.firstBaseline(in: room)), anchor: .topLeading)
        }
        let corner = block.isTall ? CGPoint(x: box.minX + 6, y: box.maxY - 14) : CGPoint(x: box.maxX - 12, y: box.minY + 6)
        context.fill(Path { path in
            path.move(to: CGPoint(x: corner.x, y: corner.y + (block.isUp ? 6 : 0)))
            path.addLine(to: CGPoint(x: corner.x + 7, y: corner.y + (block.isUp ? 6 : 0)))
            path.addLine(to: CGPoint(x: corner.x + 3.5, y: corner.y + (block.isUp ? 0 : 6)))
            path.closeSubpath()
        }, with: .color(theme.colors.text))
        write(block.name, x: box.minX + 6, y: box.maxY - 8 - (block.isTall ? side * 1.3 : 0))
        if block.isTall { write(block.signed, x: box.minX + 15, y: box.maxY - 8) }
    }
}

// MARK: The person

/// Follows the page about the person in the Trade Republic app.
private struct OwnerScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ScreenBlocks {
                News(notices: notices)
                Pages(isFirst: false, notices: notices)
                DSPageHeader("Odile Marsh", eyebrow: "Just you")
                ScreenCarousel("Yours", width: .units(128), growsWithText: true, itemHeight: 103, count: 3) { small($0) }
                Part(title: "In the back room") {
                    DSListGroup {
                        service(.phone, "Harbour desk", "Odd questions welcome", isHelp: true)
                        service(.file, "Recipes", "Soup, bread and one cake")
                        service(.folder, "Old maps", "Drawn before the bridge")
                        service(.settings, "Workshop", "Clamps, glue and string")
                    }
                }
            }
        } floating: {
            DSSnackbarHost(notices.host)
        } floatingBar: {
            LookAndMove(notices: notices)
        }
    }

    private func small(_ index: Int) -> some View {
        DSCard(look: .quiet, content: {
            VStack(alignment: .leading, spacing: theme.space.xs) {
                DSText(["Rowing with", "Next supper", "Postcards"][index], role: .bodyStrong, tone: .muted)
                switch index {
                case 0:
                    DSAvatarGroup([
                        DSAvatarGroupItem("O", name: "Odile"),
                        DSAvatarGroupItem("", name: "Add someone", content: .icon, glyph: .plus, look: .own("traderepublic.more")),
                    ], size: .tiny)
                case 1: DSText("Pea soup", role: .bodyStrong)
                default: DSAvatar("", size: .tiny, content: .icon, glyph: .mail, look: .quiet)
                }
            }
        })
    }

    private func service(_ glyph: DSGlyph, _ title: String, _ subtitle: String, isHelp: Bool = false) -> some View {
        DSListItem(
            title, subtitle: subtitle, lines: .two, leading: .avatar, tone: isHelp ? .link : .default, toneOf: .whole, look: .own("traderepublic.entry"),
            leadingContent: { DSAvatar("", size: .tiny, content: .icon, glyph: glyph, look: isHelp ? .own("traderepublic.help") : nil) }
        )
    }
}

// MARK: A short code

/// Follows the code entry of the Trade Republic app.
private struct CodeScreen: View {
    private static let length = 4

    @State private var code = "27"
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold(placement: .spread) {
            DSPageHeader("What opens the jar?")
        } foot: {
            ScreenColumn {
                VStack(spacing: theme.space.xl) {
                    DSCodeInput(value: $code, length: .four, kind: .secure, accessibilityLabel: "Four digits") { _ in unlocked() }
                    DSLink("Answer the riddle", emphasis: .quiet, trailingIcon: .chevronRight) { notices.tap("Answer the riddle") }
                }
                .frame(maxWidth: .infinity)
                // About half way between the title and the keys.
                .padding(.bottom, theme.space.xxl * 3)
                DSLink("Pick another", placement: .inline, before: "Not your jar? ", sentenceRole: .caption) { notices.tap("Pick another") }
                    .foregroundStyle(theme.colors.textMuted)
                DSEdgeToEdge {
                    ScreenBlocks {
                        ForEach([1, 4, 7], id: \.self) { first in
                            DSGrid(columns: .three) { ForEach(first ..< first + 3, id: \.self) { key("\($0)") } }
                        }
                        DSGrid(columns: .three) {
                            Color.clear.frame(height: 0).accessibilityHidden(true)
                            key("0")
                            DSIconButton(.arrowLeft, accessibilityLabel: "Take back the last digit", emphasis: .tertiary, size: .large) { code = String(code.dropLast()) }
                                .frame(maxWidth: .infinity)
                        }
                    }
                }
                DSIconButton(.chevronLeft, accessibilityLabel: "Back", look: .own("traderepublic.foot")) { model.open(page: nil) }
            }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private func key(_ digit: String) -> some View {
        DSButton(digit, emphasis: .tertiary, width: .fill, look: .own("traderepublic.key")) {
            guard code.count < Self.length else { return }
            code += digit
            if code.count == Self.length { unlocked() }
        }
    }

    private func unlocked() { notices.show("Unlocked", tone: .success) }
}
