import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// List Group's line and ids, Tag's sizes and tint, Key Value Row's cut words and Inline Notice's action beside the words.
@MainActor
struct LeafAdditionTests {
    private func theme(_ changes: [String: Any] = [:], _ red: DSColorRole...) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(changes))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    // MARK: List Group

    @Test func theLineOfAGroupLiesBesideOverOrOnTheEdge() throws {
        func group(_ place: String) throws -> (line: CGRect, height: Int) {
            let theme = try theme(["components": ["listGroup": ["container": "card", "separator": "none", "stroke": "thick", "elevation": "none", "strokePlace": place]], "stroke": ["thick": 2]], .border)
            let image = try picture(DSListGroup { Color.clear.frame(height: 40) }.padding(10), width: 120, theme: theme)
            return try (red(image), image.height - 20)
        }
        let beside = try group("beside"), over = try group("over"), edge = try group("edge")
        #expect(beside.height == 44 && over.height == 40 && edge.height == 40)
        #expect(over.line == CGRect(x: 10, y: 10, width: 100, height: 40), "\(over)")
        #expect(edge.line.insetBy(dx: 1, dy: 1) == over.line, "\(edge)")
    }

    /// A Stat Tile has the line of a Card.
    @Test func theLineOfACardLiesHalfOutside() throws {
        func line(_ place: String, _ view: some View) throws -> CGRect {
            let one: [String: Any] = ["stroke": "thick", "elevation": "none", "strokePlace": place]
            let theme = try theme(["components": ["card": one, "statTile": ["stroke": "thick"]], "stroke": ["thick": 2]], .border)
            return try red(picture(view.padding(10).background(.white), width: 120, theme: theme))
        }
        let card = DSCard(content: { Color.clear.frame(height: 40) }), tile = DSStatTile(value: "", label: "")
        #expect(try line("over", card).width == 100 && line("edge", card).insetBy(dx: 1, dy: 1) == line("over", card))
        #expect(try line("over", tile).width == 100 && line("edge", tile).insetBy(dx: 1, dy: 1) == line("over", tile))
    }

    @Test func aRowIsCutToTheBlockItBeginsAtTheEdgeOf() throws {
        func isCut(_ place: String) throws -> Bool {
            let theme = try theme(["components": ["listGroup": ["container": "card", "radius": "lg", "stroke": "none", "strokePlace": place]]])
            let image = try picture(DSListGroup { Color.red.frame(height: 80) }, width: 120, theme: theme)
            return try red(#require(image.cropping(to: CGRect(x: 0, y: 0, width: 1, height: 1)))).isNull
        }
        #expect(try isCut("over") && isCut("edge"))
    }

    private struct Row: Identifiable { let id: Int }

    @Test func rowsFromDataKeepTheirIds() {
        let rows = DSListRowBuilder.buildExpression(ForEach([Row(id: 7), Row(id: 3)]) { Text("\($0.id)") })
        #expect(rows.map(\.id) == [AnyHashable(7), AnyHashable(3)])
        #expect(DSListRowBuilder.buildExpression(Text("Alone")).map(\.id) == [nil])
    }

    // MARK: Tag

    @Test func aTintIsTheToneSeeThrough() throws {
        let theme = try theme(["tint": ["tag": ["success": 0.5]]]), tag = theme.component("tag")
        #expect(tag.tinted(.success).background == theme.colors.success.opacity(0.5))
        #expect(tag.tinted(.warning).background == theme.colors.warning.opacity(0.12) && tag.tinted(.warning).content == theme.text(.warning))
        #expect(tag.tinted(.neutral).background == theme.colors.surfaceRaised && tag.tinted(.neutral).content == theme.colors.text)
        #expect(theme.component("inlineNotice").tinted(.success).background == theme.colors.success.opacity(0.12), "of that component alone")
    }

    @Test func aTagHasTwoSizesWithPaddingsOfTheirOwn() throws {
        func size(_ size: DSTag.Size, _ between: [String: CGFloat]) throws -> CGImage {
            try picture(DSTag("git", size: size), theme: theme(["components": ["tag": ["text": "caption", "textSmall": "caption"]], "between": ["tag": between]]))
        }
        for (tag, x, y) in [(DSTag.Size.medium, "padX", "padY"), (.small, "padXSmall", "padYSmall")] {
            let narrow = try size(tag, [x: 4, y: 1]), wide = try size(tag, [x: 10, y: 5])
            #expect(wide.width - narrow.width == 12 && wide.height - narrow.height == 8)
        }
        #expect(try size(.small, [:]).height < size(.medium, [:]).height)
    }

    @Test func aNeutralWordHasTheColourOfItsSize() throws {
        let theme = try theme(["components": ["tag": ["fill": "tint", "neutralColorSmall": "textMuted"]]], .textMuted)
        #expect(try !red(picture(DSTag("███", size: .small), theme: theme)).isNull)
        #expect(try red(picture(DSTag("███"), theme: theme)).isNull && red(picture(DSTag("███", tone: .success, size: .small), theme: theme)).isNull)
    }

    // MARK: Key Value Row

    @Test func theKeyHasTheRoomItAsksForBeforeTheValue() {
        func key(_ key: CGFloat, _ keyWord: CGFloat, _ valueWord: CGFloat) -> CGFloat { DSKeyValueShare.wrapping(row: 320, gap: 20, key: key, keyWord: keyWord, valueWord: valueWord) }
        #expect(key(120, 60, 80) == 120, "all of it")
        #expect(key(290, 60, 80) == 220, "the longest word of the value stays whole")
        #expect(key(290, 200, 250) == 150, "neither fits, so each has half")
    }

    /// Neither ever puts the value under the key; the value has the red ink, in blocks since thin letters are not all red.
    @Test func aRowIsSharedByHalvesOrTheKeyGoesFirst() throws {
        let address = String(repeating: "█", count: 60), words = "Meeting point of the early boat"
        func value(_ word: String, _ key: String, _ value: String, large: Bool = false) throws -> (ink: CGRect, height: Int) {
            let theme = try theme(["components": ["keyValueRow": ["inlineOverflow": word, "keyColor": "textMuted", "gap": "lg"]]])
            let image = try picture(DSKeyValueRow(key, value: value).foregroundStyle(.red).environment(\.dynamicTypeSize, large ? .accessibility3 : .large), width: 240, theme: theme)
            let ink = try red(image)
            try #require(!ink.isNull, "nothing to measure")
            return (ink, image.height)
        }
        let gap = try theme().space.lg, half = (240 - gap) / 2
        for word in ["halves", "squeeze"] {
            let short = try value(word, "Day", "████")
            #expect(try short.height < 30 && short.height == value("wrap", "Day", "████").height, "\(word): with room for both nothing gives way")
            #expect(try value(word, "Day", address).ink.minX < half, "\(word): a short key leaves its room to the value")
            #expect(try value(word, "Day", "████", large: true).ink.minX > 60, "\(word): beside it at the largest text too")
        }
        #expect(try value("halves", words, address).ink.minX >= half + gap - 1, "each has half")
        #expect(try value("halves", words, "████").ink.minX > half + gap, "the value has what it asks for, the key the rest")
        let first = try value("squeeze", "Meeting point early", address), halved = try value("halves", "Meeting point early", address)
        #expect(first.ink.minX > halved.ink.minX && first.height > halved.height, "the key keeps its line, the value breaks more often: \(first) \(halved)")
    }

    @Test func cutWordsStayOnTheirLines() throws {
        let long = "Harbour Garden Lighthouse Station Meadow", theme = try theme()
        func height(_ lines: Int?) throws -> Int { try picture(DSKeyValueRow("Stop", value: long, layout: .stacked, valueMaxLines: lines), width: 90, theme: theme).height }
        #expect(try height(1) < height(2) && height(2) < height(nil))
    }

    @Test func aRowWithItsOwnPaddingGetsNoneFromTheGroup() throws {
        func height(_ own: Bool) throws -> Int {
            try picture(DSListGroup { DSKeyValueRow("Seats", value: "21", ownPadding: own) }, width: 300, theme: theme(["components": ["listItem": ["padY": "xl"]]])).height
        }
        #expect(try height(false) - height(true) == Int(theme().space.xl * 2))
    }

    // MARK: Inline Notice

    private func notice(_ words: String, _ emphasis: DSInlineNotice.Emphasis = .soft) -> some View {
        DSInlineNotice(body: words, tone: .neutral, emphasis: emphasis, actionContent: { Color.red.frame(width: 60, height: 40) })
    }

    @Test func theActionStandsBesideTheWordsOrUnderThem() throws {
        let theme = try theme(["components": ["inlineNotice": ["accent": "none", "actionPlace": "end", "padX": "md", "stroke": "none"]]]), pad = theme.space.md
        let beside = try picture(notice("The path is closed"), width: 300, theme: theme)
        #expect(try red(beside) == CGRect(x: 240 - pad, y: pad, width: 60, height: 40) && beside.height == Int(40 + 2 * pad))
        let under = try red(picture(notice("Harbourmasterslodge"), width: 170, theme: theme))
        #expect(under.minX == pad && under.minY > pad, "\(under)")
    }

    /// Where the longest word does not fit beside the action. The action asks for 200 and takes less.
    @Test func theActionStaysBesideTheWordsBySqueezeAndByHalves() throws {
        func ink(_ word: String, asks: CGFloat, width: CGFloat) throws -> CGRect {
            let theme = try theme(["components": ["inlineNotice": ["accent": "none", "actionPlace": "end", "actionOverflow": word, "padX": "md", "stroke": "none"]]])
            let notice = DSInlineNotice(body: "Harbourmasterslodge", tone: .neutral, actionContent: { Color.red.frame(minWidth: 0, idealWidth: asks, maxWidth: asks).frame(height: 40) })
            return try red(picture(notice, width: width, theme: theme))
        }
        let pad = try theme().space.md, line = 300 - pad * 3
        #expect(try ink("under", asks: 200, width: 300).minX == pad)
        let squeezed = try ink("squeeze", asks: 200, width: 300), halved = try ink("halves", asks: 200, width: 300)
        #expect(squeezed.width == 200 && squeezed.maxX == 300 - pad, "its whole line: \(squeezed)")
        #expect(abs(halved.width - line / 2) <= 1 && halved.maxX == 300 - pad, "half of the room: \(halved)")
        #expect(try ink("halves", asks: 60, width: 170) == ink("squeeze", asks: 60, width: 170), "what asks for less than half has all of it")
        #expect(try ink("halves", asks: 60, width: 170).width == 60)
    }

    @Test func theWordsBesideAnActionAreCutToTheHeightTheyGet() throws {
        let style = try DSTheme(style: testStyle([:])).overriding("inlineNotice", ["actionPlace": "end", "bodyColor": "content"])
        let theme = style.with(colors: style.colors.replacing([.text: .red]), wash: nil)
        func words(_ overflow: String, _ height: CGFloat?) throws -> CGFloat {
            let notice = DSInlineNotice(body: "The server did not answer in time, so the list may be old", emphasis: .plain, actionContent: { Color.blue.frame(width: 60, height: 20) })
            return try red(picture(notice.frame(maxHeight: height), width: 240, theme: theme.overriding("inlineNotice", ["actionOverflow": overflow]))).height
        }
        #expect(try words("halves", nil) > 25 && words("halves", 22) < 22)
    }

    @Test func aPlainNoticeIsItsWordsAndItsAction() throws {
        let theme = try theme(["components": ["inlineNotice": ["accent": "none", "actionPlace": "end", "stroke": "thick", "fill": "outline"]]])
        let image = try picture(notice("The path is closed", .plain), width: 300, theme: theme)
        #expect(try red(image) == CGRect(x: 240, y: 0, width: 60, height: 40) && image.height == 40)
    }
}
