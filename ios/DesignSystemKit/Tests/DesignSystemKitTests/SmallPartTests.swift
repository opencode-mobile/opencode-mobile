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
            let theme = marked(.border, in: base.overriding("splitButton", ["primaryFill": "solid", "secondaryFill": "tonal", "stroke": "none", "separator": "thick"]))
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
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle).overriding("keyValueRow", ["keyColor": "textMuted"])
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
}
