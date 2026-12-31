import SwiftUI
import Testing
@testable import DesignSystemKit

/// "When it is drawn" in the spec's section on glass, a test for each line, and what stands inside. How glass looks is the
/// system's; these tests run without it.
@MainActor
struct GlassTests {
    private let theme = DSTheme(style: DSLibrary.shared.style("linear") ?? DSLibrary.shared.defaultStyle, dark: true)

    private func isGlass(_ id: String, _ settings: [String: String], isInPlace: Bool = true, in room: DSGlassRoom = DSGlassRoom()) -> Bool {
        theme.overriding(id, settings).component(id).isGlass(id == "topBar" ? "actionMaterial" : "material", isInPlace: isInPlace, in: room)
    }

    @Test func onlyWhenItsSettingSaysSo() {
        #expect(isGlass("menu", ["material": "glass"]))
        #expect(!isGlass("menu", ["material": "solid"]))
        #expect(!isGlass("menu", [:]), "solid is the default")
        #expect(theme.overriding("menu", ["material": "glass"]).component("contextMenu").isGlass("material", in: DSGlassRoom()), "from Menu")
    }

    @Test(arguments: [
        ("fab", "color", ["surface"], ["accent", "primary"]), ("snackbar", "fill", ["surface"], ["inverse"]),
        ("miniPlayer", "fill", ["raised", "surface", "sunken"], ["inverse"]), ("floatingDock", "fill", ["surface"], ["inverse"]),
        ("tabBar", "fill", ["surface", "bg"], ["fade"]), ("topBar", "actionFill", ["tonal"], ["ghost"]),
    ])
    func onlyWithTheSettingsItNeeds(id: String, key: String, good: [String], bad: [String]) {
        let glass = id == "topBar" ? "actionMaterial" : "material"
        for value in good { #expect(isGlass(id, [glass: "glass", key: value]), "\(id).\(key): \(value)") }
        for value in bad { #expect(!isGlass(id, [glass: "glass", key: value]), "\(id).\(key): \(value)") }
    }

    @Test func aToolbarInThePageIsNeverGlass() {
        #expect(isGlass("toolbar", ["material": "glass"]))
        #expect(!isGlass("toolbar", ["material": "glass"], isInPlace: false))
    }

    @Test func notInsideAnotherGlassSurface() {
        #expect(!isGlass("menu", ["material": "glass"], in: DSGlassRoom(isOnGlass: true)))
        #expect(theme.onGlass.isOnGlass && !theme.isOnGlass)
    }

    /// A Menu opened from a glass bar is not inside that bar.
    @Test func whatIsPresentedByItselfStartsAfresh() throws {
        let away = theme.onGlass.offGlass
        #expect(!away.isOnGlass && DSColorRole.allCases.allSatisfy { away.colors[$0] == theme.colors[$0] })
        let anchor = Color.clear.frame(width: 60, height: 40)
        func opened(_ theme: DSTheme) throws -> CGImage {
            try picture(anchor.modifier(DSOverlayPresenter(isPresented: .constant(true), speed: .quick) { ThemeProbe() }).drawnStill(in: theme))
        }
        #expect(try differ(opened(theme), picture(anchor)), "it is open")
        #expect(try !differ(opened(theme), opened(theme.onGlass)))
    }

    private struct ThemeProbe: View {
        @Environment(\.dsTheme) private var theme
        var body: some View { theme.isOnGlass ? Color.red : theme.colors.surfaceRaised }
    }

    /// A floating bar with it draws as `bg`, and is still not glass.
    @Test func aFadeIsNeverGlassWhateverItsContainer() {
        for container in ["docked", "floating"] { #expect(!isGlass("tabBar", ["material": "glass", "container": container, "fill": "fade"]), "\(container)") }
    }

    /// Where the spec's own file refuses it, for the component as a whole and on this platform only.
    @Test func notWhereItCouldNotBeRead() throws {
        let wise = try #require(DSLibrary.shared.style("wise"))
        func draws(_ id: String, dark: Bool, theme: String = "green") -> Bool {
            let key = id == "topBar" ? "actionMaterial" : "material"
            let theme = DSTheme(style: wise, themeID: theme, dark: dark).overriding(id, [key: "glass", "actionFill": "tonal"].filter { $0.key == key || id == "topBar" })
            return theme.component(id).isGlass(key, in: DSGlassRoom())
        }
        #expect(!draws("menu", dark: true) && draws("menu", dark: false))
        #expect(!draws("topBar", dark: true) && !draws("topBar", dark: false))
        #expect(DSTheme(style: wise, themeID: "green", dark: true).refusesGlass("floatingDock"))
        for other in wise.themes where other.id != "green" { #expect(draws("menu", dark: true, theme: other.id), "\(other.id)") }
        #expect(!theme.refusesGlass("menu"))
    }

    @Test func notWhenAPersonWantsLessTransparencyOrMoreContrast() {
        #expect(!isGlass("menu", ["material": "glass"], in: DSGlassRoom(reducesTransparency: true)))
        #expect(!isGlass("menu", ["material": "glass"], in: DSGlassRoom(increasesContrast: true)))
    }

    @Test func notOnASystemWithoutIt() {
        #expect(!isGlass("menu", ["material": "glass"], in: DSGlassRoom(canDraw: false)))
    }

    @Test func aSettingThatDoesNotWorkCountsAsItsDefault() {
        let fab = theme.overriding("fab", ["material": "glass", "color": "accent"]).component("fab")
        #expect(fab.option("material") == "solid")
        #expect(fab.settings.first { $0.key == "material" }?.source == .default)
    }

    // MARK: Drawing

    @Test func theFallbackIsTheComponentAsWithSolid() throws {
        let theme = theme.overriding("menu", ["stroke": "thick", "elevation": "mid"])
        let menu = DSMenu([[.plain("Rename") {}]]).padding(40)
        #expect(try !differ(picture(menu, theme: theme), picture(menu, theme: theme.overriding("menu", ["material": "glass"]))))
    }

    @Test func aBoxOfGlassKeepsItsFillForTheLayerOnTheGlass() {
        let box = DSBox(theme.fill(.raised, stroke: 3), radius: 12)
        #expect(box.glass(true, holds: .words).glassFill?.color == theme.colors.surfaceRaised)
        #expect(box.glass(false, holds: .words).glassFill == nil && box.glass(false, holds: .words).fill.background == theme.colors.surfaceRaised)
    }

    /// The numbers of the spec, which `tool.mjs check` calculates with.
    @Test func whatASurfaceHoldsDecidesItsStrength() {
        #expect(DSGlassContent.glyphs.fillOpacity == 0.65 && DSGlassContent.words.fillOpacity == 0.84)
        let box = DSBox(theme.fill(.raised), radius: 12)
        #expect(box.glass(true, holds: .glyphs).glassFill?.opacity == 0.65 && box.glass(true, holds: .words).glassFill?.opacity == 0.84)
        #expect(DSGlassContent.glyphsOnRaised.fillOpacity == 0.7)
    }

    @Test func aToolbarKnowsWhetherThereAreWordsInIt() throws {
        func holdsWords(_ view: some View) throws -> Bool {
            var found = false
            let probe = view.backgroundPreferenceValue(DSHoldsWords.self) { hasWords in
                let _ = found = hasWords
                Color.clear
            }
            _ = try picture(probe, width: 320, theme: theme)
            return found
        }
        let icon = DSIconButton(.more, accessibilityLabel: "More") {}
        #expect(try !holdsWords(HStack { icon; icon }))
        #expect(try !holdsWords(HStack { icon; DSBadge(kind: .count, count: 3) }), "a Badge has a fill of its own")
        #expect(try holdsWords(HStack { icon; DSButton("Save") {} }))
        #expect(try holdsWords(DSIconButton(.more, accessibilityLabel: "More", label: .below) {}))
    }

    // MARK: Colours

    @Test func wordsOnGlassAreTextAndOnlyADestructiveGlyphBesideItsWordKeepsItsColour() {
        let glass = theme.onGlass
        for role in [DSColorRole.text, .textMuted, .textSubtle, .accentText, .primary, .success, .warning, .dangerText, .info] {
            #expect(role.onGlass(.word) == .text, "\(role)")
            #expect(role.onGlass(.glyph) == .text, "\(role)")
            #expect(role.onGlass(.glyphBesideItsWord) == (role == .dangerText ? .dangerText : .text), "\(role)")
            #expect(glass.content(role, .word) == theme.colors.text && theme.content(role, .word) == theme.colors[role], "\(role)")
        }
        for role in [DSColorRole.textMuted, .textSubtle, .accentText] { #expect(glass.colors[role] == theme.colors.text, "\(role)") }
    }

    @Test func whatHasAFillOfItsOwnKeepsItsColoursOnGlass() {
        let glass = theme.onGlass
        for role in [DSColorRole.primary, .onPrimary, .accent, .onAccent, .accentSoft, .onAccentSoft, .danger, .onDanger, .dangerSoft, .surfaceInverse, .textInverse] {
            #expect(glass.colors[role] == theme.colors[role], "\(role)")
        }
        for tone in DSStatusLabel.Tone.allCases { #expect(glass.marker(tone) == theme.marker(tone), "the dot of \(tone)") }
        #expect(DSSelectionColors(.accent, theme: glass).bar == theme.colors.accentText && DSSelectionColors(.accent, theme: glass).line == theme.colors.text)
    }

    /// Drawn on glass, a word looks the same whatever role it has on a solid surface.
    @Test func everyToneOfWordsLooksTheSameOnGlass() throws {
        func words(_ view: some View) throws -> CGImage { try picture(view.drawnStill(in: theme.onGlass)) }
        let plain = try words(DSText("Harbour"))
        for tone in [DSText.Tone.muted, .subtle, .accent, .danger] { #expect(try !differ(plain, words(DSText("Harbour", tone: tone))), "\(tone)") }
        #expect(try !differ(words(DSIcon(.trash)), words(DSIcon(.trash, tone: .danger))))
    }

    /// Which drawings have something red in them, on glass and off it.
    @Test func aRedGlyphOnGlassHasItsWordBesideIt() throws {
        // Its painted red, as of an outline, is too pale to count here.
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle, dark: true).overriding("button", ["dangerFill": "outline"]).overriding("floatingDock", ["material": "solid"]).overriding("topBar", ["actionFill": "tonal", "actionMaterial": "glass"])
        let reds = theme.with(colors: theme.colors.replacing([.dangerText: .red]), wash: nil).overriding("iconButton", ["dangerFill": "ghost"])
        func isRed(_ view: some View, on theme: DSTheme) throws -> Bool { try !red(picture(view.environment(\.dsDrawsGlass, true), width: 300, theme: theme)).isNull }
        let action = DSBarAction(.trash, label: "Delete", emphasis: .danger) {}
        struct MenuRow: View {
            let item: DSMenu.Item
            @Environment(\.dsTheme) private var theme
            var body: some View { DSMenu([[item]]).row(item, theme.component("menu"), theme) }
        }
        let cases: [(String, Bool, AnyView)] = [
            ("menu item", true, AnyView(MenuRow(item: .danger("Delete", glyph: .trash) {}))),
            ("button", true, AnyView(DSButton("Delete", emphasis: .danger, leadingIcon: .trash) {})),
            ("labelled icon button", true, AnyView(DSIconButton(.trash, accessibilityLabel: "Delete", emphasis: .danger, label: .below) {})),
            ("icon button", false, AnyView(DSIconButton(.trash, accessibilityLabel: "Delete", emphasis: .danger) {})),
            ("floating dock", false, AnyView(DSFloatingDock([action]))),
            ("icon", false, AnyView(DSIcon(.trash, tone: .danger))),
            ("text", false, AnyView(DSText("Delete", tone: .danger))),
            ("menu item without a glyph", false, AnyView(MenuRow(item: .danger("Delete") {}))),
            ("button without a glyph", false, AnyView(DSButton("Delete", emphasis: .danger) {})),
        ]
        for (name, keepsRed, view) in cases {
            #expect(try isRed(view, on: reds), "\(name) off glass")
            #expect(try isRed(view, on: reds.onGlass) == keepsRed, "\(name) on glass")
        }
        // The shapes round the buttons of a Top Bar are the glass, and the bar is not.
        let bar = DSTopBar("Trip", actions: [action])
        #expect(try !isRed(bar, on: reds))
        #expect(try isRed(bar, on: reds.overriding("topBar", ["actionMaterial": "solid"])))
    }

    /// Nothing of the glass shows through a field, and what is in it does not stand on glass.
    @Test func aFieldKeepsItsOwnFillAndColoursOnGlass() throws {
        for kind in ["filled", "outlined", "underlined"] {
            var settings = theme
            for id in ["textInput", "textArea", "searchField", "select"] { settings = settings.overriding(id, ["field": kind]) }
            func looks(_ view: some View, over ground: Color, on theme: DSTheme) throws -> CGImage {
                try picture(view.drawnStill(in: theme).padding(8).background(ground), width: 300, theme: settings)
            }
            let options = ["a", "b"].map { DSInputOption($0, label: $0) }
            let fields: [(String, AnyView)] = [
                ("text input", AnyView(DSTextInput(text: .constant(""), placeholder: "Name"))),
                ("text area", AnyView(DSTextArea(text: .constant(""), placeholder: "Notes"))),
                ("search field", AnyView(DSSearchField(text: .constant(""), placeholder: "Search", clearLabel: "Clear"))),
                ("select", AnyView(DSSelect(options, selection: .constant(nil), placeholder: "Choose"))),
                ("code input", AnyView(DSCodeInput(value: .constant("12"), length: .four))),
                ("input chips", AnyView(DSInputChips(tokens: .constant([DSInputToken("Ada")]), placeholder: "Add") { $0 })),
            ]
            for (name, field) in fields {
                let solid = try looks(field, over: theme.colors.bg, on: settings)
                #expect(try !differ(solid, looks(field, over: theme.colors.bg, on: settings.onGlass)), "\(name), \(kind)")
            }
        }
    }

    @Test func redWordsHaveARedOfTheirOwn() throws {
        let two = try DSTheme(style: testStyle([:], colors: ["danger": "#CB321C", "dangerText": "#A02010"]))
        #expect(two.colors.dangerText != two.colors.danger)
        #expect(two.text(.danger) == two.colors.dangerText && two.onSoft(.danger) == two.colors.dangerText)
        #expect(two.solid(.danger) == two.colors.danger && two.marker(.danger) == two.colors.danger)
        #expect(two.fill(.outline, tone: .danger).border == two.colors.danger)
        // A theme that names none has one red.
        #expect(theme.colors.dangerText == theme.colors.danger)
    }

    @Test func theLayerOnTheGlassIsTheFillAndLetsTheRestThrough() throws {
        // Over black, a white fill shows as much as it covers.
        let fill = try #require(DSGlassFill(.white, holds: .glyphs))
        let layer = DSSeeThroughFill(fill: fill, shape: Rectangle()).frame(width: 20, height: 20)
        let white = try picture(layer.background(.black), theme: theme)
        let expected = try picture(Color(white: 0.65).frame(width: 20, height: 20), theme: theme)
        #expect(try !differ(white, expected))
    }

    @Test func aBoxOfGlassHasNothingOfItsOwnAndKeepsItsRoom() {
        let box = DSBox(theme.fill(.raised, stroke: 3), radius: 12, elevation: theme.elevation.mid), glass = box.glass(true, holds: .words)
        #expect(glass.isGlass && glass.fill.background == nil && glass.fill.border == nil && glass.elevation.isNone)
        #expect(glass.fill.borderWidth == 3 && glass.radius == 12 && glass.fill.content == box.fill.content)
        #expect(!box.glass(false, holds: .words).isGlass)
    }

    @Test func aNeutralFillOnGlassIsAWashWithoutALine() {
        let glass = theme.onGlass, wash = theme.colors.text.opacity(0.06)
        for fill in [DSFill.tonal, .surface, .raised, .sunken] {
            let look = glass.fill(fill, stroke: 1)
            #expect(look.background == wash && look.border == nil && look.content == theme.colors.text, "\(fill)")
        }
        #expect(DSSelectionColors(.text, theme: glass).pill.background == theme.colors.text.opacity(0.12))
        #expect(DSSelectionColors(.text, theme: theme).pill.background == theme.colors.surfaceSunken)
    }

    @Test func aDisabledSurfaceOfGlassDimsWhatStandsOnItOnce() throws {
        func square(_ dims: Bool...) throws -> CGImage {
            let view = dims.reduce(AnyView(Color.red.frame(width: 20, height: 20))) { AnyView($0.dsDimsWhenDisabled($1)) }
            return try picture(view.disabled(true), theme: theme)
        }
        // The content, then the surface: solid is dimmed as a whole, glass only in its content.
        #expect(try !differ(square(false, true), square(true, false)))
        #expect(try !differ(square(true), square(true, false)))
        #expect(try differ(square(false), square(true)))
    }

    /// The same pixels as off glass, whatever lies behind: with a fill that is see-through too.
    @Test(arguments: [false, true])
    func aCheckboxAndARadioKeepTheirFillAndLineOnGlass(dark: Bool) throws {
        for style in DSLibrary.shared.styles {
            let theme = DSTheme(style: style, dark: dark)
            func mark(_ view: some View, on theme: DSTheme, over ground: Color) throws -> CGImage {
                // Without the words, which are `text` on glass, and with room for the edge.
                try picture(view.drawnStill(in: theme).frame(width: 60, alignment: .leading).clipped().background(ground), width: 60, theme: theme)
            }
            let boxes: [(String, AnyView)] = [
                ("checkbox", AnyView(DSCheckbox("", isChecked: .constant(false)))),
                ("radio", AnyView(DSRadioGroup([DSInputOption("a", label: "")], selection: .constant(nil), accessibilityLabel: "Sort"))),
                // Its ground does not change when it is chosen.
                ("chosen radio", AnyView(DSRadioGroup([DSInputOption("a", label: "")], selection: .constant("a"), accessibilityLabel: "Sort"))),
            ]
            for (name, box) in boxes {
                #expect(try !differ(mark(box, on: theme, over: theme.colors.bg), mark(box, on: theme.onGlass, over: theme.colors.bg)), "\(style.id) \(name)")
            }
        }
        let clear = DSBox(theme.fill(.surface), radius: 4)
        #expect(clear.solid(in: theme.onGlass).ground == theme.colors.bg && clear.solid(in: theme).ground == nil)
    }

    // MARK: Washes do not add up

    /// The colour in the middle of a view that stands on glass of one colour.
    private func middle(_ view: some View, on theme: DSTheme) throws -> [Double] {
        let image = try picture(view.frame(width: 60, height: 60).drawnStill(in: theme).background(theme.marks.surfaceRaised), theme: theme)
        let context = try #require(CGContext(
            data: nil, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        context.draw(image, in: CGRect(x: -image.width / 2, y: -image.height / 2, width: image.width, height: image.height))
        let data = try #require(context.data).assumingMemoryBound(to: UInt8.self)
        return (0 ..< 3).map { Double(data[$0]) }
    }

    private func isClose(_ one: [Double], _ two: [Double]) -> Bool { zip(one, two).allSatisfy { abs($0 - $1) <= 2 } }

    /// The page of the reviewer's examples: a dark theme with a light `text`.
    private var phosphor: DSTheme { DSTheme(style: DSLibrary.shared.defaultStyle, themeID: "phosphor", dark: true) }

    @Test func threeNeutralFillsInEachOtherOnGlassAreOneWash() throws {
        #expect(phosphor.colorTheme.id == "phosphor")
        let clear = Color.clear.frame(width: 60, height: 60), glass = phosphor.onGlass
        let one = try middle(clear.background(phosphor.colors.text.opacity(0.06)), on: glass)
        #expect(try isClose(one, middle(DSSurface { clear }, on: glass)))
        #expect(try isClose(one, middle(DSSurface { DSSurface(level: .raised) { DSSurface(level: .sunken) { clear } } }, on: glass)))
        #expect(try !isClose(one, middle(clear, on: glass)))
    }

    /// A glass Popover with a neutral Surface, and Tabs with a neutral pill in it.
    @Test func aSelectedPillInANeutralSurfaceOnGlassIsTheStrongestWash() throws {
        let clear = Color.clear.frame(width: 60, height: 60), glass = phosphor.onGlass
        struct Pill: View {
            @Environment(\.dsTheme) private var theme
            var body: some View { Color.clear.frame(width: 60, height: 60).dsBox(DSBox(DSSelectionColors(.text, theme: theme).pill, radius: 0)) }
        }
        let most = try middle(clear.background(phosphor.colors.text.opacity(0.12)), on: glass)
        #expect(try isClose(most, middle(Pill(), on: glass)))
        #expect(try isClose(most, middle(DSSurface { Pill() }, on: glass)))
        #expect(DSGlassWash.plain.adding(.plain) == 0 && DSGlassWash.most.adding(.most) == 0 && DSGlassWash.most.adding(.plain) == 0)
        #expect(abs(DSGlassWash.plain.adding(.most) - 0.0638) < 0.0001)
    }

    /// A wash made outside a neutral fill, as by a Segmented Control for its segments, is as strong as it has to be inside it.
    @Test func aFillMadeOutsideItsPlaceStillDoesNotAddUp() {
        let glass = theme.onGlass, inside = glass.inside(DSBox(glass.fill(.sunken), radius: 0))
        #expect(inside.wash == .plain)
        #expect(inside.settled(DSBox(glass.fill(.raised), radius: 0)).fill.background == theme.colors.text.opacity(0))
        #expect(inside.settled(DSBox(glass.selected(glass.fill(.raised)), radius: 0)).fill.background == inside.selectedWash)
        #expect(inside.inside(DSBox(glass.selected(glass.fill(.raised)), radius: 0)).wash == .most)
    }

    @Test func whatHasAFillOfItsOwnOnGlassStartsAgain() {
        let glass = theme.onGlass
        for fill in [DSFill.solid, .soft, .inverse] { #expect(!glass.inside(DSBox(glass.fill(fill), radius: 0)).isOnGlass, "\(fill)") }
        #expect(!glass.inside(DSBox(glass.offGlass.fill(.surface), radius: 0).solid(in: glass)).isOnGlass, "a field")
        #expect(glass.inside(DSBox(glass.fill(.ghost), radius: 0)).wash == DSGlassWash.none)
        #expect(!theme.inside(DSBox(theme.fill(.raised), radius: 0), isPressed: true).isOnGlass, "nothing changes off glass")
    }

    /// A pressed Menu item, whatever the style's own press is, and something pressed on a wash.
    @Test func aPressOnGlassIsTheStrongestWash() throws {
        for style in DSLibrary.shared.styles {
            let theme = DSTheme(style: style, dark: true), glass = theme.onGlass, clear = Color.clear.frame(width: 60, height: 60)
            func pressed(_ fill: DSFillStyle) throws -> [Double] {
                try middle(clear.modifier(DSBoxModifier(box: DSBox(fill, radius: 0), isPressed: true, scales: false)), on: glass)
            }
            let most = try middle(clear.background(theme.colors.text.opacity(0.12)), on: glass)
            for (name, fill) in [("no fill", glass.fill(.ghost)), ("a wash", glass.fill(.tonal)), ("selected", glass.selected(glass.fill(.tonal)))] {
                #expect(try isClose(most, pressed(fill)), "\(style.id), \(name)")
            }
            #expect(glass.inside(DSBox(glass.fill(.ghost), radius: 0), isPressed: true).wash == .most)
        }
    }

    /// The fill of a Toolbar can be changed by whoever uses it, so a component is refused whole.
    @Test func aToolbarWithAnotherFillIsRefusedToo() throws {
        let wise = try #require(DSLibrary.shared.style("wise"))
        for fill in ["bg", "surface"] {
            let style = DSTheme(style: wise, themeID: "green", dark: true).overriding("toolbar", ["material": "glass", "fill": fill]).component("toolbar")
            #expect(!style.isGlass("material", in: DSGlassRoom()), "\(fill)")
        }
    }

    // MARK: A cue besides the ink

    private func bar(_ selected: Int, _ labels: DSTabBarLabels, _ theme: DSTheme) throws -> CGImage {
        // A `more` has no solid drawing.
        let items = [DSTabBarItem(id: 0, glyph: .home, label: "Home"), DSTabBarItem(id: 1, glyph: .more, label: "More"), DSTabBarItem(id: 2, glyph: .bell, label: "News")]
        return try picture(DSTabBar(items, selection: .constant(selected), labels: labels), width: 300, theme: theme)
    }

    @Test(arguments: ["docked", "floating"])
    func theSelectedTabOnGlassIsToldByAShape(container: String) throws {
        for id in ["opencode", "hex"] {
            let style = try #require(DSLibrary.shared.style(id))
            let theme = DSTheme(style: style, dark: true).overriding("tabBar", ["indicator": "none", "fill": "surface", "container": container, "selectedGlyph": "outline", "restWeight": "same"])
            for labels in [DSTabBarLabels.always, .none] {
                let bars = try (0 ..< 3).map { try bar($0, labels, theme.onGlass) }
                #expect(try differ(bars[0], bars[1]) && differ(bars[1], bars[2]), "\(id), \(labels): it moves with the selection")
            }
        }
    }

    /// The bar as on glass over `backing`, with the see-through fill that lies on the glass.
    private func bar(_ glyph: DSGlyph, _ labels: DSTabBarLabels, _ theme: DSTheme, over backing: Color) throws -> (Int, Int) -> DSColorValue {
        let items = [DSTabBarItem(id: 0, glyph: .bell, label: "News"), DSTabBarItem(id: 1, glyph: glyph, label: " ")], colors = theme.offGlass.colors
        let fill = colors.bg.overlay(colors.surface).compositingGroup().opacity(DSGlassContent.glyphs.fillOpacity)
        let image = try picture(DSTabBar(items, selection: .constant(1), labels: labels).frame(height: 80).background { ZStack { backing; fill } }, width: 300, theme: theme)
        try #require(image.height == 80)
        return try sRGB(image)
    }

    /// The contrast of the line under the selected glyph with the wash beside it and with the rest of the bar. Nil when there is none.
    private func line(_ glyph: DSGlyph, _ labels: DSTabBarLabels, _ theme: DSTheme, over backing: Color) throws -> (wash: Double, bar: Double)? {
        // The items of a pill have a gap, so the glyph is a little off the middle of its half.
        let color = try bar(glyph, labels, theme, over: backing), half = Int(theme.size.iconSm / 2) - 4, below = labels == .none ? 40 + Int(theme.size.iconMd / 2 + theme.space.xxs) : 0
        for y in below ..< 78 {
            let row = (225 - half ... 225 + half).map { color($0, y) }, wash = color(225 + half + 12, y)
            if row.allSatisfy({ $0.contrast(with: wash) > 1.5 }) { return (row.map { $0.contrast(with: wash) }.min()!, row.map { $0.contrast(with: color(75 + half + 12, y)) }.min()!) }
        }
        return nil
    }

    @Test(arguments: [false, true], ["none", "pill"])
    func aSelectedGlyphThatLooksAsAtRestHasALineUnderIt(isDark: Bool, indicator: String) throws {
        for id in ["opencode", "hex"] {
            let usual = try DSTheme(style: #require(DSLibrary.shared.style(id)), dark: isDark)
                .overriding("tabBar", ["indicator": indicator, "selectedColor": "text", "selectedGlyph": "solid", "container": "docked", "stroke": "none"])
            for backing in [Color.white, .black] {
                // A `more` has no solid drawing.
let line = try #require(try line(.more, .none, usual.onGlass, over: backing), "\(id), \(backing)")
                #expect(line.wash >= 3 && line.bar >= 3, "\(id), \(backing): \(line)")
                #expect(try self.line(.home, .none, usual.onGlass, over: backing) == nil, "its solid drawing tells it")
                #expect(try self.line(.more, .always, usual.onGlass, over: backing) == nil, "its label tells it")
                #expect(try self.line(.more, .none, usual, over: backing) == nil, "not on glass")
            }
            let accent = usual.overriding("tabBar", ["indicator": "pill", "selectedColor": "accent"])
            #expect(try self.line(.more, .none, accent.onGlass, over: .white) == nil, "its pill has a colour")
        }
    }

    @Test func aRowAndAChipSelectedByTheirInkGetAWashOnGlass() throws {
        let theme = theme.overriding("listItem", ["selected": "text"]).overriding("treeRow", ["selected": "text"])
            .overriding("chips", ["selectedFill": "outline", "fill": "outline"])
        func isTold(_ view: (Bool) -> some View) throws -> Bool { try differ(picture(view(true), width: 240, theme: theme.onGlass), picture(view(false), width: 240, theme: theme.onGlass)) }
        #expect(try isTold { DSListItem("Harbour", isSelected: $0) {} })
        #expect(try isTold { DSTreeRow("Harbour", kind: .leaf, isSelected: $0, words: DSTreeWords(expanded: "", collapsed: "") { _, _, _ in "" }) })
        #expect(theme.onGlass.chipBox(theme.onGlass.component("chips"), isSelected: true).fill.background == theme.onGlass.selectedWash)
        #expect(theme.chipBox(theme.component("chips"), isSelected: true).fill.background == nil, "off glass it is as before")
        #expect(theme.selectedByInk(theme.fill(.ghost)).background == nil)
    }

    @Test func aLinkOnGlassIsAlwaysUnderlined() throws {
        let theme = theme.overriding("link", ["underline": "none"]), always = theme.overriding("link", ["underline": "always"])
        for (name, link) in [
            ("standalone", DSLink("Harbour") {}), ("quiet", DSLink("Harbour", emphasis: .quiet) {}),
            ("inline", DSLink("Harbour", placement: .inline, before: "To the ", after: ".") {}),
        ] {
            #expect(try differ(picture(link, theme: theme), picture(link, theme: always)) == (name != "quiet"), "\(name) off glass")
            let plain = try picture(link, theme: theme), glass = try picture(link, theme: theme.onGlass)
            #expect(try differ(plain, glass), "\(name)")
            #expect(try !differ(glass, picture(link, theme: always.onGlass)), "\(name)")
        }
        #expect(DSInlineLinkLook(theme.onGlass).isUnderlined && !DSInlineLinkLook(theme).isUnderlined)
    }

    @Test func coloursStayAsTheyAreOnGlass() {
        let glass = theme.onGlass
        for (fill, tone) in [(DSFill.solid, DSTone.accent), (.soft, .neutral), (.tonal, .accent), (.tonal, .danger)] {
            #expect(glass.fill(fill, tone: tone, stroke: 1).background == theme.fill(fill, tone: tone, stroke: 1).background)
            #expect(glass.fill(fill, tone: tone, stroke: 1).border != nil || fill == .soft)
        }
    }
}
