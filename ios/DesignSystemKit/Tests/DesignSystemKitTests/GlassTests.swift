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
        // What opens over it starts with a theme of its own.
        #expect(!DSTheme(style: theme.onGlass.style, dark: true).isOnGlass)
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
        let box = DSBox(theme.fill(.raised, stroke: 3), radius: 12), menu = theme.component("menu")
        #expect(box.glass(true, of: menu).glassFill?.color == theme.colors.surfaceRaised)
        #expect(box.glass(true, of: menu).glassFill?.opacity == 0.8 && box.glass(true, of: theme.component("fab")).glassFill?.opacity == 0.6)
        #expect(box.glass(false, of: menu).glassFill == nil && box.glass(false, of: menu).fill.background == theme.colors.surfaceRaised)
    }

    /// Every component that can be glass is named here, so a new one has to choose.
    @Test func barsAndButtonsShowMoreOfThePageThanWhatHoldsText() {
        let strengths = [
            "tabBar": 0.6, "floatingDock": 0.6, "toolbar": 0.6, "fab": 0.6, "topBar": 0.6,
            "miniPlayer": 0.8, "snackbar": 0.8, "menu": 0.8, "contextMenu": 0.8, "popover": 0.8, "bottomSheet": 0.8,
        ]
        let canBeGlass = DSLibrary.shared.catalog.components.map(\.id).filter { id in
            theme.component(id).settings.contains { ["material", "actionMaterial"].contains($0.key) }
        }
        #expect(Set(canBeGlass) == Set(strengths.keys))
        for (id, strength) in strengths { #expect(theme.component(id).glassFillOpacity == strength, "\(id)") }
    }

    @Test func theLayerOnTheGlassIsTheFillAndLetsTheRestThrough() throws {
        // Over black, a white fill shows as much as it covers.
        let fill = try #require(DSGlassFill(.white, of: theme.component("tabBar")))
        let layer = DSSeeThroughFill(fill: fill, shape: Rectangle()).frame(width: 20, height: 20)
        let white = try picture(layer.background(.black), theme: theme)
        let expected = try picture(Color(white: 0.6).frame(width: 20, height: 20), theme: theme)
        #expect(try !differ(white, expected))
    }

    @Test func aBoxOfGlassHasNothingOfItsOwnAndKeepsItsRoom() {
        let box = DSBox(theme.fill(.raised, stroke: 3), radius: 12, elevation: theme.elevation.mid), menu = theme.component("menu"), glass = box.glass(true, of: menu)
        #expect(glass.isGlass && glass.fill.background == nil && glass.fill.border == nil && glass.elevation.isNone)
        #expect(glass.fill.borderWidth == 3 && glass.radius == 12 && glass.fill.content == box.fill.content)
        #expect(!box.glass(false, of: menu).isGlass)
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

    @Test func emptyFieldsKeepTheirLineOnGlass() throws {
        let glass = theme.onGlass
        for (name, view) in [
            ("checkbox", AnyView(DSCheckbox("Done", isChecked: .constant(false)))),
            ("field", AnyView(DSTextInput(text: .constant("")))),
        ] {
            let onGlass = glass.with(colors: glass.colors.replacing([.border: .red, .borderStrong: .red]), isOnGlass: true)
            #expect(try differ(picture(view, width: 200, theme: glass), picture(view, width: 200, theme: onGlass)), "\(name)")
        }
    }

    @Test func coloursStayAsTheyAreOnGlass() {
        let glass = theme.onGlass
        for (fill, tone) in [(DSFill.solid, DSTone.accent), (.soft, .neutral), (.tonal, .accent), (.tonal, .danger)] {
            #expect(glass.fill(fill, tone: tone, stroke: 1).background == theme.fill(fill, tone: tone, stroke: 1).background)
            #expect(glass.fill(fill, tone: tone, stroke: 1).border != nil || fill == .soft)
        }
    }
}
