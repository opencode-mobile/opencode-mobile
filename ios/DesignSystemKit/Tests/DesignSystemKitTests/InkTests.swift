import SwiftUI
import Testing
@testable import DesignSystemKit

/// Words that hint, and a brand colour as ink: what is drawn can be read on what is drawn under it.
@MainActor struct InkTests {
    /// Every style in each of its themes, light and dark.
    private static let themes = DSLibrary.shared.styles.flatMap { style in
        style.themes.flatMap { theme in [false, true].map { DSTheme(style: style, themeID: theme.id, dark: $0) } }
    }

    /// OpenCode draws a shipped app's colours, and `accepted.json` lists where they are hard to read. `check` holds it to that list.
    private static let readable = themes.filter { $0.style.id != "opencode" }

    private func theme(_ style: String, _ id: String, dark: Bool) throws -> DSTheme {
        let style = try #require(DSLibrary.shared.style(style))
        try #require(style.themes.contains { $0.id == id }, "\(style.themes.map(\.id))")
        return DSTheme(style: style, themeID: id, dark: dark)
    }

    // MARK: Placeholders

    /// The strongest contrast of a hint with the fill round it, drawn on a raised Surface. Its words are solid blocks, so that the colour
    /// is that of the ink and not of the edge of a letter.
    private func contrast(_ field: some View, _ theme: DSTheme) throws -> Double {
        let image = try picture(DSSurface(level: .raised) { field.padding(20) }, width: 340, theme: theme), color = try sRGB(image), middle = image.height / 2
        let fill = color(240, middle)
        return (30 ..< 200).map { color($0, middle).contrast(with: fill) }.max() ?? 0
    }

    private static let blocks = "\u{2588}\u{2588}\u{2588}\u{2588}"

    @Test func aHintReadsOnAFieldOnARaisedSurface() throws {
        for theme in try [theme("linear", #require(DSLibrary.shared.style("linear")).themes[0].id, dark: true)] + Self.readable {
            let name = "\(theme.style.id) \(theme.colorTheme.id) \(theme.isDark)", hint = Self.blocks
            #expect(try contrast(DSTextInput(text: .constant(""), placeholder: hint, isReadOnly: true), theme) >= 4.45, "Text Input, \(name)")
            #expect(try contrast(DSSelect([DSInputOption(1, label: "One")], selection: Binding<Int?>.constant(nil), placeholder: hint, accessibilityLabel: "Stop"), theme) >= 4.45, "Select, \(name)")
            // The fields that the system draws take their hint from here.
            let alone = DSTextInput(text: .constant(""), isReadOnly: true).overlay(alignment: .leading) { theme.placeholder(hint, DSFieldLook(input: theme.component("textInput"))).dsTextStyle(theme.type.body).padding(.leading, 16) }
            #expect(try contrast(alone, theme) >= 4.45, "typed in, \(name)")
        }
    }

    @Test func aFaintRowHasWordsThatReadAndAFaintGlyph() throws {
        let usual = try theme("linear", #require(DSLibrary.shared.style("linear")).themes[0].id, dark: true)
        func extent(_ role: DSColorRole) throws -> CGRect {
            let theme = usual.with(colors: usual.colors.replacing([role: .red]), wash: nil)
            return try red(picture(DSListItem(Self.blocks, leading: .icon, tone: .faint, toneOf: .row, leadingContent: { DSIcon(.stop) }), width: 300, theme: theme))
        }
        let words = try extent(.textMuted), glyph = try extent(.textFaint)
        #expect(!words.isNull && !glyph.isNull && glyph.maxX < words.minX, "\(glyph), \(words)")
    }

    // MARK: A brand colour as ink

    @Test func theInkOfACalendarReadsOnAllItStandsOn() throws {
        for theme in Self.readable {
            let tone = theme.component("dateTimePicker").tone("color"), ink = theme.ink(tone, .word, on: theme.withNeutralFill(theme.everyGround))
            #expect(theme.withNeutralFill(theme.everyGround).allSatisfy { theme.ground(ink).contrast(with: $0) >= 4.5 }, "\(theme.style.id) \(theme.colorTheme.id) \(theme.isDark) \(ink)")
        }
        func ink(_ theme: DSTheme) -> DSColorRole { theme.ink(.primary, .word, on: theme.withNeutralFill(theme.everyGround)) }
        #expect(try ink(theme("wise", "everyday", dark: false)) == .accentText && ink(theme("hex", "indigo", dark: true)) == .accentText)
        #expect(try ink(theme("hex", "graphite", dark: false)) == .primary && ink(theme("hex", "graphite", dark: true)) == .primary)
    }

    /// The system's calendar has one tint for today's number, the arrows and the disc of today when it is chosen.
    @Test func theSystemsCalendarStandsOnlyWhereOneTintReads() throws {
        var library: Set<String> = []
        for theme in Self.themes {
            let name = "\(theme.style.id) \(theme.colorTheme.id) \(theme.isDark ? "dark" : "light")", tone = theme.component("dateTimePicker").tone("color")
            let own = theme.calendarContrast(tone == .accent ? .accent : .primary), text = theme.calendarContrast(.accentText)
            if let role = theme.calendarTint(tone) {
                let tint = theme.calendarContrast(role)
                #expect(tint.chosen >= 4.5 && tint.ink >= 4.5, "\(name): \(tint)")
                #expect(tint.least == max(own.least, text.least), "\(name): \(tint) is not the better of \(own) and \(text)")
            } else {
                library.insert(name)
                #expect(max(own.least, text.least) < 4.5, "\(name)")
            }
        }
        #expect(library == [
            "opencode porcelain dark", "opencode linen dark", "opencode signal dark", "opencode hotline dark", "opencode phosphor dark",
            "opencode linen light", "opencode hotline light", "opencode phosphor light", "spotify night dark", "linear standard dark",
        ])
    }

    /// The month the library draws, in every theme: a style can come to need it.
    @Test func allOfTheLibrarysMonthReadsOnEveryGround() {
        for theme in Self.readable {
            let name = "\(theme.style.id) \(theme.colorTheme.id) \(theme.isDark ? "dark" : "light")", tone = theme.component("dateTimePicker").tone("color")
            let fill: DSColorRole = tone == .accent ? .accent : .primary, on: DSColorRole = tone == .accent ? .onAccent : .onPrimary, today = theme.ink(tone, .word, on: theme.withNeutralFill(theme.everyGround))
            #expect(theme.ground(on, on: fill).contrast(with: theme.ground(fill)) >= 4.5, "\(name): the chosen day")
            for ground in theme.everyGround {
                #expect(theme.ground(.text).contrast(with: ground) >= 4.5, "\(name): a day, and an arrow")
                #expect(theme.ground(today).contrast(with: ground) >= 4.5, "\(name): today")
                #expect(theme.ground(.borderControl).contrast(with: ground) >= 3, "\(name): the line round today")
            }
        }
    }

    /// Read from the system's own calendar on a simulator with iOS 27.2.
    @Test func theSystemWritesBlackOnlyOnAVeryLightDay() throws {
        let white = ["#1456F7", "#8BA8FF", "#C4D08A", "#7EB0FF", "#FF5FCA", "#39FF14", "#5E6AD2", "#828FFF", "#1ED760", "#FF895D", "#2B8659", "#BEC4F4", "#95DBB2", "#FAB0B0"]
        let black = ["#E6E7E9", "#C9CEF8", "#9FE870", "#EEF1F3", "#74EFAA", "#FFFFFF", "#A3E5BD", "#FFC0C0"]
        for (hexes, number) in [(white, 1.0), (black, 0)] {
            for hex in hexes { #expect(try #require(DSColorValue(hex: hex)).systemNumber.red == number, "\(hex)") }
        }
    }

    /// The month of a range, the one that the library draws, with one role in red.
    private func month(_ theme: DSTheme, _ role: DSColorRole, _ settings: [String: String], value: Int, end: Int, today: Int) throws -> CGRect {
        func day(_ day: Int) -> DSDay { DSDay(year: 2025, month: 6, day: day) }
        let words = DSDateAndTimePickerWords(previousMonth: "Previous", nextMonth: "Next", month: "Month", year: "Year", today: "today", expanded: "open", collapsed: "closed")
        let picker = DSDateAndTimePicker(value: .constant(day(value)), end: .constant(day(end)), today: day(today), locale: Locale(identifier: "en-GB"), accessibilityLabel: "Days", words: words)
        let settings = ["color": "primary", "rangeFill": "accentSoft"].merging(settings) { $1 }, colors = theme.colors.replacing([.accentText: .blue, .primary: .green, .borderControl: .black, .onAccentSoft: .black].merging([role: .red]) { $1 })
        return try red(picture(picker, width: 360, theme: theme.with(colors: colors, wash: nil).overriding("dateTimePicker", settings)))
    }

    @Test(arguments: [("wise", "everyday", false), ("hex", "indigo", true)])
    func todayIsWrittenInAnInkThatReads(style: String, id: String, dark: Bool) throws {
        let theme = try theme(style, id, dark: dark)
        // June 2025: the 25th is a Wednesday in the last full week, away from the 2nd to the 4th.
        func today(_ role: DSColorRole, _ look: String, today: Int = 25) throws -> CGRect { try month(theme, role, ["today": look], value: 2, end: 4, today: today) }
        let number = try today(.accentText, "text")
        #expect(!number.isNull && number.height < 20, "\(number)")
        #expect(try !today(.primary, "text").intersects(number), "the brand colour is only a fill")
        #expect(try today(.borderControl, "outline").contains(number), "the line round it")
        #expect(try today(.borderStrong, "outline").isNull)
        // In the range it has the ink of the band.
        #expect(try today(.accentText, "text", today: 3).isNull && !today(.onAccentSoft, "text", today: 3).isNull)
        let line = try today(.onAccentSoft, "outline", today: 3), words = try today(.onAccentSoft, "text", today: 3)
        #expect(line.contains(words) && line.height > words.height)
        #expect(try today(.borderControl, "outline", today: 3).isNull)
        // Chosen, it is a chosen day like any other.
        #expect(try today(.accentText, "text", today: 2).isNull)
        // The ring of a chosen day is ink as well.
        #expect(try !month(theme, .accentText, ["selection": "outline"], value: 2, end: 4, today: 25).isNull)
    }

    @Test func aPrimaryTabIsInkThatReadsOnItsBar() throws {
        func drawn(_ role: DSColorRole, _ settings: [String: String], _ labels: DSTabBarLabels, dark: Bool = false) throws -> Bool {
            let usual = try theme("wise", "everyday", dark: dark).overriding("tabBar", ["indicator": "none", "fill": "surface"].merging(settings) { $1 })
            let theme = usual.with(colors: usual.colors.replacing([role: .red]), wash: nil)
            return try !red(picture(DSTabBar([DSTabBarItem(id: 0, glyph: .stop, label: Self.blocks)], selection: .constant(0), labels: labels), width: 200, theme: theme)).isNull
        }
        for settings in [["selectedColor": "primary"], ["selectedColor": "text", "selectedGlyphColor": "primary"]] {
            #expect(try drawn(.accentText, settings, .always) && !drawn(.primary, settings, .always), "\(settings)")
            #expect(try drawn(.primary, settings, .none, dark: true), "\(settings): it reads there")
        }
    }

    @Test(arguments: ["underline", "pill", "none"]) func aPrimaryViewIsInkThatReadsOnEveryGround(indicator: String) throws {
        func drawn(_ role: DSColorRole, dark: Bool) throws -> CGRect {
            let usual = try theme("wise", "everyday", dark: dark).overriding("tabs", ["selectedColor": "primary", "indicator": indicator])
            let theme = usual.with(colors: usual.colors.replacing([role: .red]), wash: nil)
            return try red(picture(DSTabs([DSTabsItem(id: 0, label: Self.blocks)], selection: .constant(0), width: .fill), width: 200, theme: theme))
        }
        #expect(try !drawn(.accentText, dark: false).isNull && drawn(.primary, dark: false).isNull, "neither the word nor its line is the pale brand colour")
        #expect(try !drawn(.primary, dark: true).isNull, "it reads there")
    }

    /// A neutral pill is a ground of its own: a colour may read on the bar and not on that.
    @Test func aNeutralFillCountsAsAGround() {
        for theme in Self.themes {
            for ground in theme.everyGround {
                let role = theme.ink(.primary, .word, on: theme.withNeutralFill([ground])), color = (theme.isDark ? theme.colorTheme.dark : theme.colorTheme.light)
                let pill = color.surfaceSunken.mixed(over: ground)
                #expect(role == .accentText || color.primary.contrast(with: ground) >= 4.5 && color.primary.contrast(with: pill) >= 4.5, "\(theme.style.id)")
            }
        }
    }
}
