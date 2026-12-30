import SwiftUI
import Testing
@testable import DesignSystemKit

/// List Item: the tones, the third line and the gaps that came with the recreated screens.
@MainActor
struct RowToneTests {
    private func made(_ settings: [String: String] = [:], _ red: [DSColorRole] = []) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(["components": ["listItem": settings]]))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    private func marked(_ view: some View, _ theme: DSTheme) throws -> (red: CGRect, height: CGFloat) {
        let image = try picture(view, width: 300, theme: theme)
        return try (red(image), CGFloat(image.height))
    }

    @Test func aRowMayBeFaintOrALink() throws {
        for (tone, role) in [(DSListItemTone.faint, DSColorRole.textMuted), (.link, .link)] {
            let theme = try made([:], [role])
            #expect(try !marked(DSListItem("Add a date", tone: tone), theme).red.isNull, "\(tone)")
            #expect(try marked(DSListItem("Add a date"), theme).red.isNull)
            #expect(try marked(DSListItem("Add a date", tone: tone).dsOnGlass(true), theme).red.isNull, "\(tone) on glass")
        }
    }

    @Test func aWholeRowTakesTheTone() throws {
        let theme = try made([:], [.link])
        func reach(_ of: DSListItemToneOf) throws -> CGRect {
            try marked(DSListItem("Ask", subtitle: "Somebody answers", meta: "Today", lines: .two, trailing: .value, tone: .link, toneOf: of, trailingContent: { Text("HHH") }), theme).red
        }
        let title = try reach(.title), row = try reach(.row), whole = try reach(.whole)
        #expect(row.maxX > title.maxX && abs(row.maxX - whole.maxX) < 1, "\(title), \(row), \(whole)")
        #expect(whole.maxY > row.maxY + 10, "the words under the title too")
    }

    @Test func metaIsALineOfItsOwn() throws {
        let theme = try made(["minHeight": "controlSm"])
        func height(_ subtitle: String?, _ meta: String?) throws -> CGFloat { try marked(DSListItem("Choir", subtitle: subtitle, meta: meta, lines: .two), theme).height }
        let one = try height("Pier", nil), both = try height("Pier", "Today")
        #expect(both > one)
        #expect(try height(nil, "Today") == one, "in the place of a subtitle")
        #expect(try height("Pier", String(repeating: "forty minutes ago ", count: 8)) == both, "one line")
    }

    @Test func theGapUnderATitleGrowsTheRowOnlyWhenItMust() throws {
        func height(_ gap: String, _ least: String) throws -> CGFloat {
            try marked(DSListItem("Choir", subtitle: "Pier", lines: .two), made(["textGap": gap, "minHeight": least, "padY": "none"])).height
        }
        let theme = try made()
        #expect(try height("md", "controlSm") - height("none", "controlSm") <= theme.space.md)
        #expect(try height("xl", "controlSm") > height("none", "controlSm"))
        #expect(try height("xxs", "row") == height("none", "row"))
    }

    @Test func theGapAfterTheLeadingPart() throws {
        func start(_ gap: String, _ leading: DSListItemLeading) throws -> CGFloat {
            try marked(DSListItem("Choir", leading: leading, tone: .link, leadingContent: { DSIcon(.bell) }), made(["leadingGap": gap], [.link])).red.minX
        }
        let theme = try made(), usual = try start("auto", .icon)
        #expect(try abs(start("sm", .icon) - usual - (theme.space.sm - theme.space.md)) <= 1)
        #expect(try abs(start("lg", .icon) - usual - (theme.space.lg - theme.space.md)) <= 1)
        #expect(try start("lg", .none) == start("auto", .none), "nothing before the words")
    }

    @Test func aGlyphMayBeFaintAndAChevronLarger() throws {
        let icon = DSListItem("Choir", leading: .icon, leadingContent: { DSIcon(.stop) }), chevron = DSListItem("Choir", trailing: .chevron)
        #expect(try !marked(icon, made(["leadingColor": "textFaint"], [.textFaint])).red.isNull && marked(icon, made([:], [.textFaint])).red.isNull)
        // Its line is too thin for a clean colour.
        #expect(try differ(picture(chevron, theme: made(["chevronColor": "textFaint"], [.textFaint])), picture(chevron, theme: made([:], [.textFaint]))))
        let large = try made(["chevronSize": "iconXl"]), theme = try made(["chevronSize": "iconLg"])
        #expect(large.component("listItem").glyphSize("chevronSize") == theme.size.iconLg * 4 / 3)
        #expect(try differ(picture(chevron, theme: large), picture(chevron, theme: theme)))
    }
}
