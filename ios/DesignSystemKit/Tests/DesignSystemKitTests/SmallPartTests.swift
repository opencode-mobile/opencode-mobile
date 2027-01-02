import SwiftUI
import Testing
@testable import DesignSystemKit

/// Lines, corners, glyphs and gaps inside a component that follow a rule of their own.
@MainActor
struct SmallPartTests {
    private let base = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func marked(_ roles: DSColorRole..., in theme: DSTheme) -> DSTheme {
        theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: roles.map { ($0, Color.red) })), wash: nil)
    }

    @Test func aDisabledSegmentedControlFadesWithItsTrack() throws {
        let theme = marked(.borderStrong, .border, in: base.overriding("segmentedControl", ["track": "outline", "indicator": "underline", "stroke": "thick"]))
        func line(_ isDisabled: Bool) throws -> CGRect {
            let control = DSSegmentedControl([DSInputOption("Day"), DSInputOption("Week")], selection: .constant("Day"), width: .fill, accessibilityLabel: "Show")
            return try red(picture(control.disabled(isDisabled), width: 300, theme: theme))
        }
        #expect(try line(false).width == 300)
        #expect(try line(true).isNull, "it is not full red any more")
    }

    @Test func aQuietSplitButtonIsPartedInTheColourOfABorder() throws {
        func line(_ emphasis: DSSplitButton.Emphasis) throws -> CGRect {
            let theme = marked(.border, in: base.overriding("splitButton", ["primaryFill": "solid", "secondaryFill": "tonal", "stroke": "none", "separator": "thick", "halves": "joined"]))
            return try red(picture(DSSplitButton("Save", emphasis: emphasis, menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {}, theme: theme))
        }
        let quiet = try line(.secondary)
        #expect(!quiet.isNull && quiet.width <= 2 && quiet.height >= 40, "\(quiet)")
        #expect(try line(.primary).isNull)
    }

    @Test func theCloseButtonOfANoticeHasTheLineOfAnIconButton() throws {
        func circle(_ stroke: String) throws -> CGRect {
            let theme = marked(.border, in: base.overriding("iconButton", ["secondaryFill": "tonal", "stroke": stroke]).overriding("inlineNotice", ["fill": "tonal", "stroke": "none"]))
            return try red(picture(DSInlineNotice(title: "The path is closed", isDismissible: true, dismissLabel: "Close"), width: 300, theme: theme))
        }
        #expect(try circle("none").isNull)
        #expect(try circle("thick").width >= 28)
    }

    /// A corner of 8 on an edge that shows 8 of its height.
    @Test func theEdgesOfAPileAreAsRoundAsTheirNotice() throws {
        let theme = marked(.surface, in: base.overriding("statusStack", ["collapsed": "pile", "radius": "sm", "fill": "surface", "stroke": "none"]))
        let notices = (0 ..< 2).map { DSStatusStackNotice(id: "\($0)", DSInlineNotice(title: "The path is closed")) }
        let image = try picture(DSStatusStack(notices: notices, accessibilityLabel: "News", moreLabel: { "\($0) more" }, lessLabel: "Less"), width: 300, theme: theme)
        // Below the notice only the edge is left, which is narrower.
        func width(_ y: Int) throws -> CGFloat { try red(#require(image.cropping(to: CGRect(x: 0, y: y, width: image.width, height: 1)))).width }
        let rows = try (0 ..< image.height).map(width), first = try #require(rows.indices.last { rows[$0] > 290 }) + 1
        // The first of them may still be the corner of the notice.
        let edge = rows[first + 1 ..< min(first + 8, rows.count)]
        #expect(try #require(edge.first) - #require(edge.last) >= 6, "\(edge)")
    }

    @Test func theGlyphOfATagIsAsHighAsItsLine() throws {
        let text = base.component("tag").text("text"), glyph = DSGlyph.own("app.test.tag")
        try DSGlyph.register("app.test.tag", paths: ["M0 0h24v24h-24z"], isShape: true)
        let mark = try red(picture(DSTag("", leadingIcon: glyph).environment(\.dsContentColor, .red), theme: marked(.text, .textMuted, in: base)))
        #expect(abs(mark.height - text.lineHeight) < 1, "\(mark)")
    }

    @Test func aChipHasRoomBeforeItsCross() throws {
        let theme = marked(.text, in: base.overriding("inputChips", ["fill": "tonal"]))
        let image = try picture(DSInputChips(tokens: .constant([DSInputToken("█")]), removeLabel: { "Remove \($0)" }), width: 300, theme: theme)
        // The widest gap between the word and the cross, which has 4 units of its own box beside it.
        let columns = try (0 ..< image.width).filter { try !red(#require(image.cropping(to: CGRect(x: $0, y: 0, width: 1, height: image.height)))).isNull }
        let gap = zip(columns, columns.dropFirst()).map { $1 - $0 - 1 }.max() ?? 0
        #expect(CGFloat(gap) >= theme.space.xs + theme.space.sm + 4, "\(gap)")
    }

    @Test func theWordsRoundALinkHaveTheColourOfText() throws {
        let theme = marked(.text, in: base)
        #expect(try !red(picture(DSLink("the guide", placement: .inline, before: "███ ", after: " ███") {}, width: 300, theme: theme)).isNull)
    }

    @Test func aValueGoesUnderItsKeyBeforeAWordBreaks() throws {
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle).overriding("keyValueRow", ["keyColor": "textMuted", "inlineOverflow": "stack", "gap": "lg"])
        func places(_ key: String, _ value: String, _ width: CGFloat) throws -> (key: CGRect, value: CGRect) {
            func draw(_ color: DSColorRole) throws -> CGRect {
                let marked = theme.with(colors: theme.colors.replacing([color: .red]), wash: nil)
                return try red(picture(DSKeyValueRow(key, value: value).foregroundStyle(color == .text ? Color.red : .black), width: width, theme: marked))
            }
            return try (draw(.textMuted), draw(.text))
        }
        let beside = try places("HHHHH", "HHHHH", 300)
        #expect(beside.key.minX <= 2 && beside.value.maxX >= 297 && abs(beside.key.minY - beside.value.minY) <= 1, "\(beside)")
        // The key wraps in its half, although the value leaves more.
        let half = try places("HHHHH HHHHH HHHHH", "HH", 200)
        #expect(half.key.width <= 100 && half.key.height > 20 && half.value.maxX >= 197, "\(half)")
        let wide = try places("HHHHHHHHHHHH", "HH", 200)
        #expect(wide.key.width > 100 && wide.key.height < 16, "its longest word is more than half, \(wide)")
        let under = try places("HHHHHHHHHHHH", "HHHHHHHH", 200)
        #expect(under.value.minX <= 2 && under.value.minY > under.key.maxY && under.value.height < 16, "\(under)")
    }

    private struct Place: Identifiable { let id: String }

    @Test func allWordsOfARowOnATonalLiftHaveTheColourOfItsFill() throws {
        func extent(_ lift: String) throws -> (all: CGRect, height: CGFloat) {
            let theme = marked(.text, .textMuted, .textFaint, .accentText, in: base.overriding("reorderableList", ["liftFill": lift]))
            let words = DSReorderWords(
                handle: { $0 }, lifted: { name, _, _ in name }, moved: { place, _ in "\(place)" }, dropped: { name, _, _ in name }, cancelled: { name, _, _ in name },
                moveUp: "Up", moveDown: "Down", moveToTop: "Top", moveToBottom: "Bottom"
            )
            // The second row is the lifted one.
            let list = DSReorderableList(rows: [Place(id: "Hill"), Place(id: "Bay")], accessibilityLabel: "Stops", words: words, name: \.id, onMove: { _, _ in }) {
                DSListItem($0.id, subtitle: "Two hours", meta: "By boat", lines: .two, leading: .icon, trailing: .value, leadingContent: { DSIcon(.pin) }, trailingContent: { DSRowValue("9:40") })
            }
            let image = try picture(list.padding(12).dsPreviewState(.pressed), width: 320, theme: theme)
            return try (red(image), CGFloat(image.height))
        }
        let raised = try extent("raised"), tonal = try extent("tonal")
        #expect(raised.all.maxY > raised.height * 0.6, "\(raised)")
        #expect(!tonal.all.isNull && tonal.all.maxY < tonal.height * 0.55, "\(tonal)")
    }

    @Test func whatAnOpenMenuBelongsToKeepsItsSize() throws {
        let style = try #require(DSLibrary.shared.styles.first { $0.state.press == .scale })
        let theme = marked(.primary, in: DSTheme(style: style).overriding("contextMenu", ["lift": "none"]).overriding("button", ["primaryFill": "solid", "primaryColor": "primary"]))
        let button = DSButton("Open the map", width: .fill) {}
        func width(_ view: some View) throws -> CGFloat { try red(picture(view, width: 300, theme: theme)).width }
        #expect(try width(button.dsPreviewState(.pressed)) < 296)
        #expect(try width(DSContextMenu([[.plain("Copy") {}]]) { button }) >= 299)
    }

    @Test func aSeeThroughButtonOnAnInverseFieldLiesOverThePage() throws {
        // The bare one stays bare, and so does everything on a field with the page's colours.
        for (fill, ink, isLaid) in [("tonal", Color.white, true), ("tonal", nil, false), ("ghost", .white, false)] {
            var theme = base.overriding("button", ["secondaryFill": fill, "stroke": "none"]).overriding("iconButton", ["secondaryFill": fill, "stroke": "none"])
            theme = theme.with(colors: theme.colors.replacing([.bg: .red, .surfaceSunken: .black.opacity(0.02)]), wash: nil)
            func ground(_ button: some View) throws -> CGRect { try red(picture(button.environment(\.dsEndPlace, DSEndPlace(height: 48, edge: 12, step: 4, ink: ink)), theme: theme)) }
            #expect(try ground(DSButton("Near me", emphasis: .secondary, size: .mini) {}).isNull == !isLaid, "\(fill)")
            #expect(try ground(DSIconButton(.pin, accessibilityLabel: "Near me", emphasis: .secondary) {}).isNull == !isLaid, "\(fill)")
        }
    }

    @Test func inlineCodeHasRoomAtItsSides() throws {
        for size in [DynamicTypeSize.large, .xxxLarge] {
            let theme = marked(.surfaceSunken, in: base.overriding("renderedMarkdown", ["inlineCode": "tonal"]))
            let words = DSMarkdownWords(list: { "\($0)" }, quote: "", table: "", copy: "", copied: "")
            func width(_ code: String) throws -> CGFloat {
                let text = DSRenderedMarkdown(DSMarkdownDocument([.paragraph([.text("Run "), .code(code), .text(" now")])]), imageLabel: "", words: words) { _ in }
                return try red(picture(text.dynamicTypeSize(size), width: 300, theme: theme)).width
            }
            // Twice the letters are twice as wide, and the room stays.
            let one = try width("HHHH"), two = try width("HHHHHHHH"), room = 2 * one - two
            #expect(abs(room - 2 * theme.space.xs) <= 1.5, "\(room)")
        }
    }

    /// "A pill round several lines": how far down the corners of a red shape reach, and its height.
    private func corner(_ view: some View, width: CGFloat?, theme: DSTheme) throws -> (corner: CGFloat, height: CGFloat) {
        let image = try picture(view, width: width, theme: theme), all = try red(image)
        let widths = try (Int(all.minY) ..< Int(all.maxY)).map { try red(#require(image.cropping(to: CGRect(x: 0, y: $0, width: image.width, height: 1)))).width }
        return try (CGFloat(#require(widths.firstIndex { $0 >= all.width - 1 })), all.height)
    }

    @Test func aPillRoundTwoLinesKeepsTheCornersOfOne() throws {
        let pill = ["radius": "full", "stroke": "none", "primaryFill": "solid", "primaryColor": "primary"]
        let theme = marked(.primary, .surfaceSunken, in: base.overriding("button", pill).overriding("splitButton", pill.merging(["halves": "joined"]) { $1 })
            .overriding("segmentedControl", ["radius": "full", "track": "sunken", "stroke": "none", "overflow": "stack"]))
        // The words are in the colour of the shape, so only the shape counts.
        let same = theme.with(colors: theme.colors.replacing([.onPrimary: .red, .text: .red, .textMuted: .red, .surfaceRaised: .red]), wash: nil)
        func check(_ name: String, _ one: some View, _ two: some View, width: CGFloat) throws {
            let line = try corner(one.environment(\.dsTextFit, 1.6), width: nil, theme: same), lines = try corner(two.environment(\.dsTextFit, 1.6), width: width, theme: same)
            #expect(lines.height > line.height + 10, "\(name) has two lines")
            #expect(line.corner > line.height * 0.3, "\(name) is a pill with one line, \(line)")
            #expect(lines.corner <= line.height / 2 + 1, "\(name) \(line) \(lines)")
        }
        let long = "Continue without the boat"
        try check("button", DSButton("Go") {}, DSButton(long, width: .fill) {}, width: 170)
        try check("splitButton", DSSplitButton("Go", menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {}, DSSplitButton(long, menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {}, width: 200)
        func control(_ words: [String]) -> some View { DSSegmentedControl(words.map { DSInputOption($0) }, selection: .constant(words[0]), width: .fill, accessibilityLabel: "Time") }
        try check("segmentedControl", control(["Day", "Week"]).frame(width: 240), control(["A day out", "Six months"]), width: 200)
    }
}
