import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// What a row of a tree can hold beside its title, its sizes, and a row that its caller opens and closes.
@MainActor
struct TreeRowTests {
    private static let words = DSTreeWords(expanded: "Open", collapsed: "Closed") { _, _, _ in "" }
    private let low: [String: Any] = ["between": ["treeRow": ["height": 34, "heightTwo": 50, "padStart": 0, "padEnd": 16, "padY": 0]]]

    private func theme(_ changes: [String: Any] = [:], colors: [String: String] = [:], _ red: DSColorRole...) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(changes, colors: colors))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    private func row(_ item: DSTreeItem, isOpen: Bool = false) -> some View {
        DSTreeRow(item, depth: 0, isExpanded: .constant(isOpen), words: Self.words).padding(20)
    }

    @Test func aRowIsAsLowAsTheStyleSays() throws {
        func height(_ item: DSTreeItem, _ changes: [String: Any]) throws -> Int { try picture(row(item), width: 240, theme: theme(changes)).height - 40 }
        let one = DSTreeItem(title: "Harbour"), two = DSTreeItem(title: "Harbour", subtitle: "By the sea")
        #expect(try height(one, low) == 34 && height(two, low) == 50)
        #expect(try height(one, [:]) >= 44, "no less than a finger needs, where the style says nothing")
    }

    /// The owner's word for iPhone: a file with its folder under it is as low as the app's own row, and the folder has the library's colour.
    @Test func openCodesRowWithAFolderIsForty() throws {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode")))
        func height(_ item: DSTreeItem) throws -> Int { try picture(row(item), width: 240, theme: theme).height - 40 }
        #expect(try height(DSTreeItem(glyph: .folder, title: "Harbour", titleMaxLines: 1, subtitle: "walks/by-the-sea", subtitleMaxLines: 1)) == 40)
        #expect(try height(DSTreeItem(glyph: .folder, title: "Harbour", titleMaxLines: 1)) == 36)
        #expect(theme.component("treeRow").option("subtitleColor") == "textMuted")
    }

    @Test func theShapeReachesPastTheTextAsFarAsItsPadding() throws {
        let theme = try theme(low.merging(["components": ["treeRow": ["selected": "surface"]]]) { $1 }, .surface)
        let shape = try red(picture(row(DSTreeItem(title: "", isSelected: true)), width: 240, theme: theme))
        #expect(shape == CGRect(x: 20, y: 20, width: 216, height: 34), "\(shape)")
    }

    @Test func aRowOnASurfaceKeepsItsColours() throws {
        let theme = try theme(["components": ["treeRow": ["selected": "surface"]]], .text)
        #expect(try !red(picture(row(DSTreeItem(title: "███", isSelected: true)), width: 240, theme: theme)).isNull)
    }

    @Test func aLineIsCutWhereItsEndCounts() throws {
        // Only the end of the name is drawn in ink that reaches down.
        let long = String(repeating: "- ", count: 60) + "███"
        func ink(_ item: DSTreeItem) throws -> CGRect { try red(picture(row(item), width: 160, theme: theme(low, .text, .textMuted))) }
        let end = try ink(DSTreeItem(title: long, titleMaxLines: 1)), middle = try ink(DSTreeItem(title: long, titleMaxLines: 1, titleCut: .middle))
        #expect(middle.height > end.height + 4, "\(middle) \(end)")
        func under(_ cut: DSCut) throws -> CGFloat { try ink(DSTreeItem(title: "-", subtitle: long, subtitleMaxLines: 1, subtitleCut: cut)).maxY }
        #expect(try under(.start) > under(.end))
    }

    @Test func aDimmedRowKeepsItsTag() throws {
        let theme = try theme(["between": ["treeRow": ["dimmed": 0.5]]], .text)
        func ink(_ item: DSTreeItem) throws -> CGRect { try red(picture(row(item), width: 240, theme: theme)) }
        #expect(try !ink(DSTreeItem(title: "███")).isNull && ink(DSTreeItem(title: "███", isDimmed: true)).isNull)
        let tagged = DSTreeItem(title: "███", isDimmed: true, tagContent: { Color.red.frame(width: 10, height: 10) })
        #expect(try ink(tagged).size == CGSize(width: 10, height: 10))
    }

    @Test func aPictureTakesThePlaceOfTheGlyph() throws {
        let theme = try theme([:], .textMuted), slot = DSTreeItem(glyph: .folder, title: "Harbour") { Color.blue.frame(width: 18, height: 18) }
        #expect(try !red(picture(row(DSTreeItem(glyph: .folder, title: "Harbour")), width: 240, theme: theme)).isNull)
        #expect(try red(picture(row(slot), width: 240, theme: theme)).isNull)
    }

    /// The strength of a dimmed row lies in the colour of a drawing of one colour, and over a picture as a whole.
    @Test func aDrawingOfOneColourIsDimmedInItsColour() throws {
        func leading(_ color: Color?, dimmed: Bool) throws -> CGRect {
            // Its own red is over the colour of the row, unless the row fades all of it.
            let item = DSTreeItem(title: "", isDimmed: dimmed, leadingColor: color) {
                HStack(spacing: 0) { Rectangle().frame(width: 10, height: 10); Color.red.frame(width: 10, height: 10) }
            }
            return try red(picture(DSTreeRow(items: [item], accessibilityLabel: "", words: Self.words) { _ in }.background(.white), width: 240, theme: theme()))
        }
        #expect(try leading(.red, dimmed: false).width == 20 && leading(.red, dimmed: true).width == 10, "the colour of the row alone is weaker")
        #expect(try leading(nil, dimmed: false).width == 10 && leading(nil, dimmed: true).isNull, "all of a picture is")
    }

    @Test func colourRolesOfGlyphsFallBack() throws {
        let plain = try theme().colors, set = try theme(colors: ["glyphMuted": "#010203", "glyphFaint": "#040506"]).colors
        #expect(plain[.glyphMuted] == plain.textMuted && plain[.glyphFaint] == plain.borderStrong)
        #expect(set[.glyphMuted] != plain[.glyphMuted] && set[.glyphFaint] != plain[.glyphFaint])
    }

    /// The caller owns whether it is open, and the rows under it.
    @Test func aRowOfTheCallersFollowsItsBinding() throws {
        final class Host { var isOpen = false; var sets: [Bool] = []; var taps = 0; var press: (() -> Void)? }
        nonisolated(unsafe) let host = Host()
        let hook = DSFocusHook(id: "test") { control, _, activate in
            host.press = activate
            return control
        }
        func draw(_ items: [DSTreeItem]?) throws -> CGImage {
            // A new one each time, as in a body: a binding by itself keeps the value it was made with.
            let isExpanded = Binding { host.isOpen } set: { host.sets.append($0); host.isOpen = $0 }
            let row = DSTreeRow(DSTreeItem(title: "Walks", items: items), depth: 1, isExpanded: isExpanded, words: Self.words) { host.taps += 1 }
            return try picture(row.padding(20).environment(\.dsFocusHook, hook), width: 240, theme: theme(["components": ["treeRow": ["indicator": "start"]]]))
        }
        let closed = try draw([DSTreeItem(title: "Not drawn")])
        host.press?()
        #expect(host.sets == [true] && host.taps == 0)
        let open = try draw([DSTreeItem(title: "Not drawn")])
        #expect(try open.height == closed.height && differ(open, closed), "the chevron turns, and the rows are the caller's")
        host.press?()
        #expect(host.sets == [true, false])
        _ = try draw(nil)
        host.press?()
        #expect(host.taps == 1 && host.sets.count == 2)
    }
}
