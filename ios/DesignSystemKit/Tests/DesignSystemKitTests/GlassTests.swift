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
            try picture(anchor.modifier(DSOverlayPresenter(isPresented: .constant(true), speed: .quick) { ThemeProbe() }).environment(\.dsTheme, theme))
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
        func words(_ view: some View) throws -> CGImage { try picture(view.environment(\.dsTheme, theme.onGlass)) }
        let plain = try words(DSText("Harbour"))
        for tone in [DSText.Tone.muted, .subtle, .accent, .danger] { #expect(try !differ(plain, words(DSText("Harbour", tone: tone))), "\(tone)") }
        #expect(try !differ(words(DSIcon(.trash)), words(DSIcon(.trash, tone: .danger))))
    }

    /// Which drawings have something red in them, on glass and off it.
    @Test func aRedGlyphOnGlassHasItsWordBesideIt() throws {
        // Its painted red, as of an outline, is too pale to count here.
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle, dark: true).overriding("button", ["dangerFill": "outline"]).overriding("floatingDock", ["material": "solid"]).overriding("topBar", ["actionFill": "tonal", "actionMaterial": "glass"])
        let reds = theme.with(colors: theme.colors.replacing([.dangerText: .red]), isOnGlass: false)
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
                try picture(view.environment(\.dsTheme, theme).padding(8).background(ground), width: 300, theme: settings)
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
        let opencode = DSTheme(style: DSLibrary.shared.defaultStyle, dark: true)
        #expect(opencode.colors.dangerText != opencode.colors.danger)
        #expect(opencode.text(.danger) == opencode.colors.dangerText && opencode.onSoft(.danger) == opencode.colors.dangerText)
        #expect(opencode.solid(.danger) == opencode.colors.danger && opencode.marker(.danger) == opencode.colors.danger)
        #expect(opencode.fill(.outline, tone: .danger).border == opencode.colors.danger)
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
                try picture(view.environment(\.dsTheme, theme).frame(width: 60, alignment: .leading).clipped().background(ground), width: 60, theme: theme)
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

    @Test func coloursStayAsTheyAreOnGlass() {
        let glass = theme.onGlass
        for (fill, tone) in [(DSFill.solid, DSTone.accent), (.soft, .neutral), (.tonal, .accent), (.tonal, .danger)] {
            #expect(glass.fill(fill, tone: tone, stroke: 1).background == theme.fill(fill, tone: tone, stroke: 1).background)
            #expect(glass.fill(fill, tone: tone, stroke: 1).border != nil || fill == .soft)
        }
    }
}
