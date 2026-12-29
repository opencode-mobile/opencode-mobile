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
        // Without padding, so that both lie in the same place.
        for theme in try [theme("linear"), theme("wise", "green")].map({ $0.overriding("surface", ["pad": "none"]) }) {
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
            // Larger text than there is room for draws as large as there is room.
            func grown(_ growth: CGFloat) throws -> CGImage { try picture(DSAvatar(words, size: size).environment(\.dsTextFit, growth), theme: theme) }
            #expect(try !differ(grown(3), grown(5)), "\(words)")
        }
        #expect(DSAvatar.fit(1) == 0.6 && DSAvatar.fit(2) == 0.45 && DSAvatar.fit(3) == 0.36 && DSAvatar.fit(4) == 0.3)
    }

    /// The renderer of these tests does not grow anything with the text size, so the text is made as much larger here. The glyph
    /// stays small, which leaves less room than there is on a device.
    @Test(arguments: ["docked", "floating"], ["none", "pill"])
    func aCountStaysInsideTheTabBarAtTheLargestTextSize(container: String, indicator: String) throws {
        let base = try theme("opencode", dark: false).overriding("tabBar", ["container": container, "indicator": indicator, "fill": "surface", "stroke": "none", "badgeTone": "danger"])
        let theme = base.with(colors: base.colors.replacing([.danger: .red]), wash: nil), above: CGFloat = 60
        for labels in [DSTabBarLabels.always, .none] {
            func badge(_ growth: CGFloat) throws -> CGRect {
                let bar = DSTabBar([DSTabBarItem(id: 0, glyph: .home, label: "A"), DSTabBarItem(id: 1, glyph: .chart, label: "B", badge: 3)], selection: .constant(0), labels: labels)
                return try red(picture(bar.dynamicTypeSize(.accessibility5).environment(\.dsTextFit, growth).padding(.top, above), width: 300, theme: theme))
            }
            let usual = try badge(1), large = try badge(2.6)
            #expect(large.minY >= above, "\(labels)")
            #expect(large.minY < above + 1, "\(labels): it takes all the room there is")
            // An edge between two pixels counts as one more.
            #expect(large.height >= usual.height - 1, "\(labels): never smaller than at the usual text size")
            if labels == .none { #expect(large.height > usual.height, "it grows") }
        }
    }

    /// A dot is much lower than a count, so its lower edge is higher up the glyph.
    @Test func aDotIsOnTheCornerOfItsGlyph() throws {
        let base = try theme("opencode", dark: false).overriding("tabBar", ["badgeTone": "danger"]).overriding("navigationRail", ["badgeTone": "danger"])
        let theme = base.with(colors: base.colors.replacing([.danger: .red]), wash: nil)
        func up(_ view: (DSTabBarBadge) -> some View) throws -> CGFloat {
            try red(picture(view(1), width: 300, theme: theme)).maxY - red(picture(view(.dot(accessibilityLabel: "New")), width: 300, theme: theme)).maxY
        }
        func items(_ badge: DSTabBarBadge) -> [DSTabBarItem<Int>] { [DSTabBarItem(id: 0, glyph: .home, label: "A"), DSTabBarItem(id: 1, glyph: .chart, label: "B", badge: badge)] }
        #expect(try abs(up { DSTabBar(items($0), selection: .constant(0)) } - theme.size.iconMd * 0.25) <= 1)
        #expect(DSCornerBadge(icon: 20, above: 0, beside: 2, gap: 2, isCount: false).place(CGSize(width: 9, height: 9), in: 60).down == 2)
        #expect(DSCornerBadge(icon: 20, above: 0, beside: 2, gap: 2).place(CGSize(width: 9, height: 9), in: 60).down == 0)
    }

    @Test func aCountShrinksToItsRoomAndThenMovesDown() {
        func fit(_ height: CGFloat, _ bottom: CGFloat) -> [CGFloat] {
            let fit = DSBadgeFit(height: height, usual: 20, bottom: bottom)
            return [fit.scale, fit.drop]
        }
        #expect(fit(20, 30) == [1, 0] && fit(20, 20) == [1, 0])
        #expect(fit(40, 30) == [0.75, 0], "the largest size that fits")
        #expect(fit(40, 16) == [0.5, 4], "not smaller than at the usual text size")
        #expect(fit(16, 12) == [1, 4], "with text smaller than usual")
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
