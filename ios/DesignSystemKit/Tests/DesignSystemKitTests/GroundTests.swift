import SwiftUI
import Testing
@testable import DesignSystemKit

/// "A see-through ground" in the spec, and the line of an empty control.
@MainActor
struct GroundTests {
    private func theme(_ style: String, _ id: String? = nil, dark: Bool = true) throws -> DSTheme {
        try DSTheme(style: #require(DSLibrary.shared.style(style)), themeID: id, dark: dark)
    }

    private struct Sunken: View {
        var body: some View { DSSurface(level: .sunken) { DSSectionHeader("Harbour").padding(12) } }
    }

    /// In Linear dark and in Wise's Green dark `surfaceSunken` lets something through.
    @Test func aSunkenSurfaceInARaisedOneHasTheColourItHasOnThePage() throws {
        for theme in try [theme("linear"), theme("wise", "green")] {
            #expect(theme.grounds.colors.surfaceSunken != theme.colors.surfaceSunken, "\(theme.style.id): the case is there")
            func inner(_ level: DSSurfaceLevel) throws -> CGImage {
                // Its corners show what is round it, so they are left out.
                try picture(DSSurface(level: level) { Sunken() }.background(theme.colors.bg).frame(width: 200, height: 36).padding(-6).clipped(), theme: theme)
            }
            let onThePage = try picture(Sunken().background(theme.colors.bg).frame(width: 200, height: 36).padding(-6).clipped(), theme: theme)
            for level in [DSSurfaceLevel.base, .raised, .sunken] { #expect(try !differ(onThePage, inner(level)), "\(theme.style.id), \(level)") }
        }
    }

    @Test func aSeeThroughRoleOverThePageIsOpaque() throws {
        let linear = try theme("linear"), color = linear.grounds.colors.surfaceSunken.resolve(in: EnvironmentValues())
        #expect(color.opacity == 1)
        // #FFFFFF14 over #121314 or so: as on the web.
        let values = linear.colorTheme.dark, top = values.surfaceSunken, under = values.bg
        #expect(abs(Double(color.red) - (top.red * top.alpha + under.red * (1 - top.alpha))) < 0.004)
        #expect(linear.grounds.colors.surface == linear.colors.surface, "what is opaque stays")
    }

    @Test func aControlKeepsItsSeeThroughFill() throws {
        let linear = try theme("linear")
        #expect(linear.fill(.tonal).background == linear.colors.surfaceSunken && linear.fill(.sunken).background == linear.colors.surfaceSunken)
        #expect(linear.onGlass.grounds.fill(.sunken).background == linear.onGlass.colors.surfaceSunken, "on glass a ground is a wash")
    }

    @Test func aThemeWithoutALineForControlsUsesItsStrongLine() throws {
        #expect(try theme("zalando").colors.borderControl == theme("zalando").colors.borderStrong)
        #expect(try theme("linear").colors.borderControl != theme("linear").colors.borderStrong)
    }

    /// What looks different once the role has another colour draws with it.
    @Test func theLineOfAnEmptyControlIsItsOwnRole() throws {
        let base = try theme("linear")
        func drawsWithIt(_ view: some View, _ change: (DSTheme) -> DSTheme = { $0 }) throws -> Bool {
            let theme = change(base), other = theme.with(colors: base.colors.replacing([.borderControl: .red]), wash: nil)
            return try differ(picture(view, width: 240, theme: theme), picture(view, width: 240, theme: other))
        }
        #expect(try drawsWithIt(DSCheckbox("", isChecked: .constant(false))))
        #expect(try !drawsWithIt(DSCheckbox("", isChecked: .constant(true))))
        let options = [DSInputOption("a", label: "")]
        #expect(try drawsWithIt(DSRadioGroup(options, selection: .constant(nil), accessibilityLabel: "Sort")))
        #expect(try !drawsWithIt(DSRadioGroup(options, selection: .constant("a"), accessibilityLabel: "Sort")))
        for (kind, isLined) in [("outlined", true), ("underlined", true), ("filled", false)] {
            func fields(_ theme: DSTheme) -> DSTheme { ["textInput", "searchField", "codeInput"].reduce(theme) { $0.overriding($1, ["field": kind]) } }
            #expect(try drawsWithIt(DSTextInput(text: .constant(""), placeholder: "Name"), fields) == isLined, "\(kind)")
            #expect(try drawsWithIt(DSSearchField(text: .constant(""), placeholder: "Search", clearLabel: "Clear"), fields) == isLined, "\(kind)")
            #expect(try drawsWithIt(DSCodeInput(value: .constant(""), length: .four), fields) == isLined, "\(kind)")
        }
        #expect(try !drawsWithIt(DSButton("Save", emphasis: .secondary) {}) { $0.overriding("button", ["secondaryFill": "outline"]) }, "a Button keeps the strong line")
    }

    // MARK: Room for words

    @Test func initialsStayInsideAnAvatarThatDoesNotGrow() throws {
        let theme = try theme("opencode", dark: false)
        for (words, size) in [("W", DSAvatar.Size.tiny), ("WM", .small), ("WMW", .medium)] {
            func avatar(_ text: DynamicTypeSize) throws -> CGImage { try picture(DSAvatar(words, size: size).dynamicTypeSize(text), theme: theme) }
            #expect(try avatar(.accessibility5).width == avatar(.large).width, "\(words)")
        }
        #expect(DSAvatar.fit(1) == 0.6 && DSAvatar.fit(2) == 0.45 && DSAvatar.fit(3) == 0.36 && DSAvatar.fit(4) == 0.3)
    }

    @Test func aTabBarWithoutRoomKeepsOnlyTheSelectedLabel() {
        let places = DSTabPlaces(spacing: 0)
        #expect(places.widths([nil, nil, nil, nil], in: 400) == [100, 100, 100, 100])
        #expect(places.widths([44, nil, 66, 44], in: 400) == [44, 246, 66, 44])
        // In almost no room the selected one still has its share.
        #expect(places.widths([44, nil, 44, 44], in: 100)[1] == 25)
    }

    @Test func aTabBarDropsItsLabelsOnlyWhenOneDoesNotFit() throws {
        let theme = try theme("opencode", dark: false).overriding("tabBar", ["container": "docked", "indicator": "none"])
        func bar(_ labels: DSTabBarLabels, _ width: CGFloat) throws -> CGImage {
            let items = ["Home", "Everything here", "Payments"].enumerated().map { DSTabBarItem(id: $0, glyph: .home, label: $1) }
            return try picture(DSTabBar(items, selection: .constant(1), labels: labels), width: width, theme: theme)
        }
        #expect(try differ(bar(.always, 420), bar(.selected, 420)))
        #expect(try !differ(bar(.always, 210), bar(.selected, 210)))
    }
}
