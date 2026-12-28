import SwiftUI
import Testing
@testable import DesignSystemKit

/// The parts of a List Item: how large they are, where they stand and what colour they have.
@MainActor
struct RowPartTests {
    private func made(_ settings: [String: String] = [:], _ red: [DSColorRole] = []) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(["components": ["listItem": settings, "image": ["radius": "full"]]]))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    private func marked(_ row: some View, _ theme: DSTheme, width: CGFloat = 300, growth: CGFloat = 1) throws -> (red: CGRect, size: CGSize) {
        let image = try picture(row.environment(\.dsTextFit, growth), width: width, theme: theme)
        return try (red(image), CGSize(width: image.width, height: image.height))
    }

    // MARK: The leading part

    @Test func picturesAtTheStartComeInThreeSizes() throws {
        let theme = try made([:], [.surfaceSunken])
        func picture(_ size: DSListItemLeadingSize, fit: DSImage.Fit = .cover) throws -> CGRect {
            try marked(DSListItem("Pier", leading: .avatar, leadingSize: size, action: nil) { DSImage(.loading, fit: fit) }, theme).red
        }
        #expect(try picture(.regular).size == CGSize(width: theme.size.controlLg, height: theme.size.controlLg))
        #expect(try picture(.large).size == CGSize(width: 64, height: 64))
        #expect(try picture(.wide).size == CGSize(width: 80, height: theme.size.controlLg))
        #expect(try picture(.wide, fit: .contain).isNull && !picture(.large, fit: .contain).isNull, "no fill behind a wide picture that shows whole")
        // An Avatar is as tall as a picture there, and the words of both rows start at one line.
        let avatar = try DSTheme(style: testStyle(["components": ["avatar": ["fill": "tonal"]]])), sunken = avatar.with(colors: avatar.colors.replacing([.surfaceSunken: .red]), wash: nil)
        for (size, side) in [(DSListItemLeadingSize.large, 64.0), (.wide, avatar.size.controlLg)] {
            #expect(try marked(DSListItem("Pier", leading: .avatar, leadingSize: size, action: nil) { DSAvatar("RO") }, sunken).red.height == side)
        }
    }

    @Test func wordsStartAtOneLineInAColumn() throws {
        func words(_ settings: [String: String], _ side: CGFloat) throws -> CGFloat {
            try marked(DSListItem("Pier", leading: .icon, action: nil) { Color.blue.frame(width: side, height: 10) }, made(settings, [.text])).red.minX
        }
        #expect(try words([:], 10) == words([:], 30) - 20)
        #expect(try words(["leadingColumn": "controlLg"], 10) == words(["leadingColumn": "controlLg"], 30))
        #expect(try words(["leadingColumn": "controlSm"], 60) == words([:], 60), "a wider part keeps its width")
        func bare(_ settings: [String: String]) throws -> CGFloat { try marked(DSListItem("Pier"), made(settings, [.text])).red.minX }
        #expect(try bare(["leadingColumn": "controlLg"]) == bare([:]), "an empty place takes none")
    }

    @Test func aSolidContainerIsPrimaryWithCornersOfItsOwn() throws {
        func row(_ settings: [String: String], selected: Bool = false) -> some View { DSListItem("Pier", leading: .icon, isSelected: selected, action: nil) { DSIcon(.pin) } }
        for radius in ["none", "full"] {
            let theme = try made(["iconContainer": "solid", "iconRadius": radius], [.primary, .onPrimary])
            #expect(try marked(row([:]), theme).red.size == CGSize(width: theme.size.controlMd, height: theme.size.controlMd))
        }
        for container in ["tonal", "outline", "solid"] {
            let pictures = try ["none", "full"].map { try picture(row([:]), width: 300, theme: made(["iconContainer": container, "iconRadius": $0])) }
            #expect(try differ(pictures[0], pictures[1]), "\(container)")
        }
    }

    @Test func theLeadingGlyphHasASizeAndAColour() throws {
        func glyph(_ settings: [String: String], _ red: DSColorRole) throws -> CGRect {
            try marked(DSListItem("", leading: .icon, action: nil) { DSIcon(.stop) }, made(settings, [red])).red
        }
        let sizes = try ["iconSm", "iconMd", "iconLg"].map { try glyph(["leadingGlyph": $0], .textMuted).width }
        #expect(sizes[0] < sizes[1] && sizes[1] < sizes[2], "\(sizes)")
        for (word, role) in [("text", DSColorRole.text), ("textMuted", .textMuted), ("accent", .accentText)] {
            #expect(try !glyph(["leadingColor": word], role).isNull, "\(word)")
        }
        #expect(try glyph(["leadingColor": "accent", "iconContainer": "tonal"], .accentText).isNull, "a container decides")
    }

    // MARK: The trailing part

    @Test func theTrailingPartStandsWhereTheSettingSays() throws {
        func row(_ align: String, lines: DSListItemLines, isControl: Bool, side: CGFloat = 20) throws -> (red: CGRect, size: CGSize) {
            try marked(DSListItem("Pier", subtitle: "Along the river and back over the old bridge, before the shops open and the paths fill up.", lines: lines,
                                  trailing: isControl ? .control : .badge, trailingContent: { Color.red.frame(width: side, height: side) }), made(["trailingAlign": align]))
        }
        let theme = try made(), line = theme.component("listItem").space("padY") + theme.component("listItem").text("titleText").lineHeight / 2
        for isControl in [true, false] {
            for lines in DSListItemLines.allCases where lines != .one {
                let title = try row("title", lines: lines, isControl: isControl), center = try row("center", lines: lines, isControl: isControl)
                #expect(abs(title.red.midY - line) <= 1.5, "\(lines), \(isControl): \(title)")
                #expect(abs(center.red.midY - center.size.height / 2) <= 1, "\(lines), \(isControl): \(center)")
                let auto = try row("auto", lines: lines, isControl: isControl)
                #expect(auto.size == title.size && auto.size == center.size, "the row does not grow")
            }
            // One that is taller than the line and the padding pushes the title down and stays inside the row.
            let tall = try row("title", lines: .three, isControl: isControl, side: 60)
            #expect(tall.red.minY >= 0 && tall.red.height == 60 && tall.red.minY <= 1, "\(tall)")
        }
    }

    @Test func aPictureAtTheEndIsSquare() throws {
        for (word, side) in [("controlSm", DSSizeStep.controlSm), ("controlLg", .controlLg)] {
            let theme = try made(["trailingPicture": word], [.surfaceSunken])
            for trailing in [DSListItemTrailing.badge, .control] {
                let row = DSListItem("Pier", trailing: trailing, trailingContent: { DSImage(.loading, ratio: .wide) })
                #expect(try marked(row, theme).red.size == CGSize(width: theme.size[side], height: theme.size[side]))
            }
        }
    }

    @Test func theChevronHasASizeAndAColour() throws {
        func chevron(_ settings: [String: String], _ red: DSColorRole) throws -> CGRect { try marked(DSListItem("", trailing: .chevron), made(settings, [red])).red }
        let sizes = try ["iconSm", "iconMd", "iconLg"].map { try chevron(["chevronSize": $0], .textMuted).height }
        #expect(sizes[0] < sizes[1] && sizes[1] < sizes[2])
        // A small one is too thin for a red of its own at one pixel per point.
        #expect(try !chevron(["chevronSize": "iconLg", "chevronColor": "text"], .text).isNull && !chevron(["chevronSize": "iconLg", "chevronColor": "accent"], .accentText).isNull)
    }

    // MARK: Tone

    @Test func aToneColoursTheTitleOrTheRow() throws {
        func image(_ tone: DSListItemTone, _ of: DSListItemToneOf, _ red: DSColorRole, selected: String? = nil) throws -> CGRect {
            let row = DSListItem("Pier", subtitle: "Far", lines: .two, leading: .icon, trailing: .chevron, tone: tone, toneOf: of, isSelected: selected != nil, action: nil) { DSIcon(.pin) }
            return try marked(row, made(["chevronSize": "iconLg"].merging(selected.map { ["selected": $0] } ?? [:]) { $1 }, [red])).red
        }
        for (tone, role) in [(DSListItemTone.accent, DSColorRole.accentText), (.danger, .dangerText)] {
            let title = try image(tone, .title, role), row = try image(tone, .row, role)
            #expect(title.minX > row.minX && title.maxX < 200 && row.maxX > 250, "\(tone): \(title), \(row)")
            #expect(try image(tone, .row, role, selected: "tonal").isNull, "the fill decides")
            #expect(try !image(tone, .row, role, selected: "outline").isNull)
        }
        #expect(try image(.muted, .title, .text).isNull, "nothing in `text` is left")
        #expect(try image(.danger, .row, .textMuted).maxX < 200, "the subtitle stays muted")
        #expect(try image(.danger, .title, .accentText, selected: "text").minX < 100, "a title that is selected by its ink")
    }

    @Test func onGlassOnlyADestructiveGlyphKeepsItsColour() throws {
        let theme = try made([:], [.dangerText])
        let row = DSListItem("Pier", leading: .icon, trailing: .chevron, tone: .danger, toneOf: .row, action: nil) { DSIcon(.trash) }
        let red = try marked(row.dsOnGlass(true), theme).red
        #expect(!red.isNull && red.maxX < 60, "\(red)")
    }
}
