import CoreGraphics
import DesignSystemKit
import Foundation
import SwiftUI
import Testing
@testable import PlaygroundCore

@MainActor
struct CompareChoiceTests {
    private let styles = ["opencode", "hex", "linear", "spotify", "wise"]

    @Test func startsWithTheCurrentStyleAndTheNext() {
        let choice = CompareChoice(current: "hex", styles: styles)
        #expect([choice.a, choice.b] == ["hex", "linear"] && choice.shown == .a)
        #expect(CompareChoice(current: "wise", styles: styles).b == "opencode")
    }

    @Test func choosingTheOtherSwapsTheTwo() {
        var choice = CompareChoice(current: "opencode", styles: styles)
        choice.choose("hex", for: .a)
        #expect([choice.a, choice.b] == ["hex", "opencode"])
        choice.choose("hex", for: .b)
        #expect([choice.a, choice.b] == ["opencode", "hex"])
        choice.choose("wise", for: .b)
        #expect([choice.a, choice.b] == ["opencode", "wise"])
    }

    @Test func showsBothOnlyWhereThereIsRoom() {
        var choice = CompareChoice(current: "opencode", styles: styles)
        choice.shown = .b
        #expect(choice.sides == [.b])
        choice.isWide = true
        #expect(choice.sides == [.a, .b])
    }

    @Test func stepsGoRoundTheEndAndPassOverTheOtherSide() {
        var choice = CompareChoice(current: "opencode", styles: styles)
        func steps(_ side: CompareChoice.Side, by step: Int, _ count: Int) -> [String] {
            (0 ..< count).map { _ in
                choice.step(side, by: step)
                return choice.style(of: side)
            }
        }
        #expect(steps(.a, by: 1, 4) == ["linear", "spotify", "wise", "opencode"])
        #expect(steps(.a, by: -1, 4) == ["wise", "spotify", "linear", "opencode"])
        #expect(steps(.b, by: -1, 2) == ["wise", "spotify"])
        #expect(choice.a == "opencode")
    }

    private func text(_ choice: CompareChoice) -> String { choice.store.value(at: "email", initial: "") }

    /// A and B are one page, whatever styles they are and however wide it is.
    @Test func whatWasDoneStaysUntilSomethingElseIsCompared() {
        var choice = CompareChoice(current: "opencode", styles: styles)
        choice.store.set("typed", at: "email")
        choice.shown = .b
        choice.choose("wise", for: .b)
        choice.step(.a, by: 1)
        choice.isWide = true
        choice.isWide = false
        #expect(text(choice) == "typed")
        choice.subject = "button"
        #expect(text(choice).isEmpty)
    }

    /// Switching on a narrow page keeps the views, and so the cursor. Side by side there are two sets.
    @Test func aNarrowPageDrawsBothWithTheSameViews() {
        var choice = CompareChoice(current: "opencode", styles: styles)
        let views = choice.views(of: .a)
        choice.shown = .b
        #expect(choice.views(of: .b) == views && choice.views(of: .a) != views)
        choice.isWide = true
        #expect(choice.views(of: .b) == views && Set(choice.sides.map(choice.views)).count == 2)
        choice.shown = .a
        #expect(choice.views(of: .b) == views)
    }

    @Test func theSideThatWasTouchedIsKnown() {
        let store = SpecimenStore()
        store.set("typed", at: "email", by: 1)
        #expect(store.hand == 1)
    }

    /// Also a range whose end is still to be chosen.
    @Test func daysAndTimesStayAcrossTheTwoForms() {
        let first = DSDay(year: 2025, month: 6, day: 14), chosen = DSDay(year: 2025, month: 7, day: 2), nine = DSTime(hour: 9, minute: 30), late = DSTime(hour: 21, minute: 5)
        for end in [chosen, nil] {
            var choice = CompareChoice(current: "opencode", styles: styles)
            choice.store.set(chosen, at: "day")
            choice.store.set(end, at: "end")
            choice.store.set(late, at: "time")
            for _ in 0 ..< 2 {
                choice.isWide.toggle()
                #expect(choice.store.value(at: "day", initial: first) == chosen)
                #expect(choice.store.value(at: "end", initial: DSDay?.some(first)) == end)
                #expect(choice.store.value(at: "time", initial: nine) == late)
            }
        }
    }
}

@MainActor
struct ScreenListTests {
    private func model(_ values: [String: String] = [:], in name: String = "screens-\(UUID())", keeps: Bool = false) throws -> PlaygroundModel {
        let defaults = try #require(UserDefaults(suiteName: name))
        defer { if !keeps { defaults.removePersistentDomain(forName: name) } }
        for (key, value) in values { defaults.set(value, forKey: key) }
        return PlaygroundModel(arguments: defaults)
    }

    @Test func noScreenOfTheListIsForTheWebAlone() throws {
        let screens = try ScreenList().groups.flatMap(\.screens)
        // The rest are in the playground's own `DrawnScreen`, which screens.test.mjs reads.
        #expect(Set(SampleScreen.allCases.map(\.rawValue)).isSubset(of: screens.filter { !$0.isWebOnly }.map(\.id)))
        #expect(Set(screens.map(\.id)).count == screens.count)
    }

    @Test func genericIsFirstAndStylesWithoutScreensHaveNoGroup() throws {
        let file = Data("""
        { "screens": [
          { "id": "w", "title": "W", "group": "wise", "webOnly": true }, { "id": "a", "title": "A", "group": "generic" },
          { "id": "h1", "title": "H", "group": "hex" }, { "id": "h2", "title": "H", "group": "hex", "webOnly": true }, { "id": "h3", "title": "H", "group": "hex", "webOnly": true }
        ] }
        """.utf8)
        let groups = try ScreenList(file, styles: [("hex", "Hex"), ("linear", "Linear"), ("wise", "Wise")]).groups
        #expect(groups.map(\.id) == ["generic", "hex", "wise"])
        #expect(groups.map(\.spoken) == ["Generic, 1 screen", "Hex, 3 screens", "Wise, 1 screen"])
        #expect(groups.map(\.webOnlyNote) == [nil, "2 more screens are drawn on the web only", "These screens are drawn on the web only."])
    }

    @Test func aScreenForTheWebAloneThatIsDrawnHereIsListedAndOpens() throws {
        let id = "refBoltChoose", name = "drawn-\(UUID())", defaults = try #require(UserDefaults(suiteName: name))
        defer { defaults.removePersistentDomain(forName: name) }
        defaults.set("screen:\(id)", forKey: "dsPage")
        let drawn = PlaygroundModel(arguments: defaults, drawnScreens: [id])
        #expect(drawn.page == .screen(id) && drawn.screens.screen(id)?.isWebOnly == false)
        #expect(drawn.screens.screen("refZalandoItem")?.isWebOnly == true)
    }

    @Test func theGroupsFollowTheStyles() throws {
        let library = DSLibrary.shared, groups = try ScreenList().groups.map(\.id)
        #expect(groups.first == "generic")
        #expect(Array(groups.dropFirst()) == library.styles.map(\.id).filter(groups.contains))
    }

    @Test func choosingAGroupChoosesItsStyleInItsLastTheme() throws {
        let model = try model(["dsStyle": "hex", "dsMode": "dark"]), hex = model.style
        #expect(model.screenGroup.id == "generic")
        model.choose(theme: hex.themes[1].id, of: hex)
        model.choose(screenGroup: "spotify")
        #expect(model.style.id == "spotify" && model.screenGroup.id == "spotify" && model.isDark == true)
        model.select(hex)
        #expect(model.screenGroup.id == "spotify", "the Style control leaves the group")
        model.choose(screenGroup: "spotify")
        #expect(model.style.id == "spotify", "choosing it again brings the style back")
        model.choose(screenGroup: "hex")
        #expect(model.themeID == hex.themes[1].id)
        model.choose(screenGroup: "generic")
        #expect(model.style.id == "hex" && model.screenGroup.id == "generic")
    }

    @Test func aRestartKeepsTheGroupAndTheStyle() throws {
        let name = "screens-restart-\(UUID())"
        defer { UserDefaults(suiteName: name)?.removePersistentDomain(forName: name) }
        let first = try model(in: name, keeps: true), wise = try #require(first.library.style("wise"))
        first.choose(screenGroup: "linear")
        first.select(wise)
        first.choose(theme: wise.themes[1].id, of: wise)
        let second = try model(in: name, keeps: true)
        #expect(second.screenGroup.id == "linear" && second.style.id == "wise" && second.themeID == wise.themes[1].id)
    }

    @Test func openingAScreenByItsNameShowsItsGroupNext() throws {
        let opened = try model(["dsPage": "screen:refWise", "dsStyle": "hex"])
        #expect(opened.page == .screen("refWise") && opened.screenGroup.id == "wise" && opened.style.id == "hex")
        let web = try model(["dsPage": "screen:refBoltRide", "dsStyle": "hex"])
        #expect(web.page == nil && web.area == .screens && web.screenGroup.id == "bolt" && web.style.id == "hex")
        #expect(try model(["dsPage": "screens:bolt"]).style.id == "bolt")
    }
}

struct ComponentSearchTests {
    private let catalog = DSLibrary.shared.catalog

    private func search(_ query: String) -> ComponentSearch { ComponentSearch(query, in: catalog) { $0 != "treeRow" && $0 != "textArea" } }

    @Test func listsBuiltComponentsByGroupAndPlannedOnesApart() {
        let all = search("  ")
        #expect(all.sections.map(\.group.id) == catalog.groups.map(\.id))
        #expect(!all.sections.flatMap(\.components).contains { $0.id == "treeRow" })
        #expect(all.planned.map(\.id) == ["textArea", "treeRow"])
    }

    @Test func findsTitlesWithoutCaseOrOuterSpaces() {
        let found = search(" BUTTON ")
        #expect(found.sections.map(\.group.id) == ["actions"])
        #expect(found.sections[0].components.map(\.id).prefix(2) == ["button", "iconButton"])
        #expect(found.planned.isEmpty)
    }

    @Test func plannedComponentsAreNotSearched() {
        #expect(search("tree row").isEmpty)
        #expect(search("zzz").isEmpty)
    }
}

struct SpecimenPlanTests {
    private func plan(_ id: String, usualState: String? = nil) throws -> SpecimenPlan {
        try SpecimenPlan(#require(DSLibrary.shared.catalog.component(id)), usualState: usualState)
    }

    @Test func hasABlockForEachVariantInTheOrderOfTheFile() throws {
        let button = try plan("button")
        #expect(button.variants.map(\.title) == ["emphasis", "size", "width", "words"])
        #expect(button.variants[0].items.map(\.caption) == ["primary", "secondary", "tertiary", "danger"])
        #expect(button.variants[1].items[1].props == SpecimenProps(variants: ["emphasis": "primary", "size": "compact", "width": "hug", "words": "shown"], state: "enabled"))
    }

    @Test func statesUseTheDefaultVariant() throws {
        let states = try plan("button").states
        #expect(states.map(\.caption) == ["enabled", "pressed", "focused", "disabled", "loading"])
        #expect(states.allSatisfy { $0.props["emphasis"] == "primary" })
    }

    @Test func aComponentWithoutVariantsShowsOneSpecimen() throws {
        let stepper = try plan("stepper")
        #expect(stepper.variants.map(\.items.count) == [1])
        #expect(stepper.variants[0].title == nil)
        #expect(stepper.variants[0].items[0].caption == "default")
    }

    @Test func variantsCanUseAnotherStateThanTheFirst() throws {
        let image = try plan("image", usualState: "loaded")
        #expect(image.variants[0].items[0].props.state == "loaded")
        #expect(image.states.map(\.props.state) == ["loading", "loaded", "failed"])
    }
}

struct ScrollKeeperTests {
    @Test func keepsTheSamePartAtTheTop() {
        let old: [String: CGFloat] = ["a": 0, "b": 100, "c": 200], new: [String: CGFloat] = ["a": 0, "b": 150, "c": 350]
        #expect(ScrollKeeper.offset(100, from: old, to: new) == 150)
        #expect(ScrollKeeper.offset(150, from: old, to: new) == 250)
        #expect(ScrollKeeper.offset(230, from: old, to: new) == 380)
        #expect(ScrollKeeper.offset(0, from: old, to: new) == 0)
    }

    @Test func aRowThatWrapsStartsAtItsFirstPart() {
        let old: [String: CGFloat] = ["a": 0, "b": 100, "c": 100, "d": 200]
        let new: [String: CGFloat] = ["a": 0, "b": 100, "c": 160, "d": 300]
        #expect(ScrollKeeper.offset(100, from: old, to: new) == 100)
        #expect(ScrollKeeper.offset(150, from: old, to: new) == 200)
    }

    @Test func partsThatCameOrWentAreLeftOut() {
        #expect(ScrollKeeper.offset(120, from: ["a": 0, "gone": 100], to: ["a": 40, "came": 90]) == 160)
        #expect(ScrollKeeper.offset(120, from: [:], to: [:]) == 120)
    }
}

struct ColorFactsTests {
    private func color(_ hex: String) throws -> DSColorValue { try #require(DSColorValue(hex: hex)) }

    @Test func writesTheValueInCapitals() throws {
        #expect(try ColorFacts.hex(color("#0a1b2c")) == "#0A1B2C")
    }

    @Test func contrastIsCutAndNotRounded() throws {
        #expect(try ColorFacts.contrast(color("#000000"), color("#FFFFFF")) == "21.0 : 1")
        #expect(try ColorFacts.contrast(color("#FFFFFF"), color("#777777")) == "4.4 : 1") // 4.48
        #expect(try ColorFacts.contrast(color("#123456"), color("#123456")) == "1.0 : 1")
    }
}

@MainActor
struct PlaygroundModelTests {
    private func model(_ values: [String: String] = [:]) throws -> PlaygroundModel {
        let name = "PlaygroundModelTests.\(UUID())"
        let defaults = try #require(UserDefaults(suiteName: name))
        defer { defaults.removePersistentDomain(forName: name) }
        for (key, value) in values { defaults.set(value, forKey: key) }
        return PlaygroundModel(arguments: defaults)
    }

    @Test func styleThemeAndModeKeepTheScreenAndItsOverlay() throws {
        let model = try model(["dsPage": "screen:overlays"])
        model.pick(overlay: "menu")
        let identity = model.screenIdentity, run = model.overlayRun
        for style in model.library.styles {
            model.select(style)
            model.choose(theme: style.themes.last!.id, of: style)
            model.switchMode(from: model.isDark ?? false)
            #expect(model.screenIdentity == identity)
            #expect(model.overlay == "menu")
            #expect(model.overlayRun == run)
            #expect(model.page == .screen("overlays"))
        }
    }

    @Test func resetAndLeavingStartTheScreenAfresh() throws {
        let model = try model(["dsPage": "screen:overlays:dialog"])
        #expect(model.overlay == "dialog")
        let first = model.screenIdentity
        model.pick(overlay: "menu")
        model.reset()
        #expect(model.overlay == "dialog")
        let second = model.screenIdentity
        #expect(second != first)
        model.open(page: nil)
        model.open(page: .screen("overlays"))
        #expect(model.screenIdentity != second)
    }

    @Test func pickingTheSameOverlayOpensItAgain() throws {
        let model = try model(["dsPage": "screen:overlays"])
        model.pick(overlay: "menu")
        let run = model.overlayRun
        model.pick(overlay: "menu")
        #expect(model.overlayRun != run)
    }

    @Test func theStyleControlChangesOnlyA() throws {
        let model = try model(["dsStyle": "opencode"])
        let linear = try #require(model.library.style("linear"))
        let other = model.compare.b
        model.select(linear)
        #expect([model.compare.a, model.compare.b] == ["linear", other])
        model.compare.choose("wise", for: .a)
        #expect(model.style.id == "linear")
    }

    @Test func aThemeTheStyleDoesNotHaveGivesWayToItsFirst() throws {
        let model = try model(["dsStyle": "hex", "dsTheme": "indigo"])
        let linear = try #require(model.library.style("linear"))
        model.select(linear)
        #expect(model.themeID == linear.themes[0].id)
    }

    @Test func readsThePageToOpen() throws {
        #expect(try model(["dsPage": "button@2"]).page == .component("button"))
        #expect(try model(["dsPage": "button@2"]).startScreenful == 2)
        let compare = try model(["dsPage": "compare:slider:b"])
        #expect(compare.area == .compare)
        #expect(compare.compare.subject == "slider")
        #expect(compare.compare.shown == .b)
        #expect(try model(["dsPage": "compare:overview"]).compare.subject == nil)
        #expect(try model(["dsPage": "foundations"]).area == .foundations)
    }
}

@MainActor
struct ThemeMemoryTests {
    private func model(_ values: [String: String] = [:]) throws -> PlaygroundModel {
        let name = "themes-\(UUID().uuidString)"
        let defaults = try #require(UserDefaults(suiteName: name))
        defer { defaults.removePersistentDomain(forName: name) }
        for (key, value) in values { defaults.set(value, forKey: key) }
        return PlaygroundModel(arguments: defaults)
    }

    @Test func eachStyleRemembersItsTheme() throws {
        let model = try model(["dsStyle": "hex"])
        let hex = model.style, other = try #require(model.library.style("opencode"))
        #expect(hex.themes.count > 1 && other.themes.count > 1)
        let last = hex.themes[hex.themes.count - 1].id, second = other.themes[1].id
        #expect(model.themeID == hex.themes[0].id)
        model.choose(theme: last, of: hex)
        model.select(other)
        #expect(model.themeID == other.themes[0].id)
        model.choose(theme: second, of: other)
        model.select(hex)
        #expect(model.themeID == last)
        #expect(model.themeID(of: other) == second)
    }

    @Test func aThemeOfAnotherStyleIsNotTaken() throws {
        let model = try model(["dsStyle": "hex", "dsTheme": "none"])
        let first = model.style.themes[0].id
        #expect(model.themeID == first)
        model.choose(theme: "none", of: model.style)
        #expect(model.themeID == first)
    }

    @Test func choosingAThemeInCompareKeepsTheCurrentStyle() throws {
        let model = try model(["dsStyle": "wise"]), hex = try #require(model.library.style("hex"))
        model.choose(theme: hex.themes[1].id, of: hex)
        #expect(model.style.id == "wise")
        #expect(model.themeID(of: hex) == hex.themes[1].id)
    }

    @Test func turningThePageKeepsStyleThemeAndMode() throws {
        let model = try model(["dsPage": "button", "dsStyle": "hex", "dsMode": "dark"])
        let theme = model.style.themes[1].id
        model.choose(theme: theme, of: model.style)
        model.turn(to: "chips")
        #expect(model.page == .component("chips"))
        #expect(model.lastComponent == "chips")
        #expect(model.style.id == "hex" && model.themeID == theme && model.isDark == true)
        model.open(page: nil)
        #expect(model.lastComponent == "chips", "the list shows where one was")
        model.turn(to: "button")
        #expect(model.page == nil, "a page that settles late does not come back")
    }
}

@MainActor
struct ComponentOrderTests {
    private let order = ComponentOrder(ids: ["a", "b", "c", "d"])

    @Test func isTheListWhateverIsSearched() {
        let catalog = DSLibrary.shared.catalog, left = "chips"
        let order = ComponentOrder(ComponentSearch("", in: catalog) { $0 != left })
        #expect(order.ids == catalog.groups.flatMap { group in catalog.components.filter { $0.group == group.id && $0.id != left }.map(\.id) })
        #expect(order.place(of: left) == nil)
    }

    @Test func onlyTheNeighboursAreKept() {
        #expect(order.kept(around: "a") == ["a", "b"])
        #expect(order.kept(around: "c") == ["b", "c", "d"])
        #expect(order.kept(around: "d") == ["c", "d"])
    }

    @Test func aPageCountsOnceMostOfItShows() {
        #expect([-90, 0, 49, 51, 149, 300, 500].map { order.id(at: $0, width: 100, isRightToLeft: false) } == ["a", "a", "a", "b", "b", "d", "d"])
        #expect(order.id(at: 0, width: 0, isRightToLeft: false) == nil)
    }

    @Test(arguments: [false, true])
    func placesAndPagesAgreeInBothDirections(isRightToLeft: Bool) {
        for (place, id) in order.ids.enumerated() {
            #expect(order.id(at: order.start(of: place, width: 320, isRightToLeft: isRightToLeft), width: 320, isRightToLeft: isRightToLeft) == id)
        }
        #expect(order.start(of: 0, width: 320, isRightToLeft: isRightToLeft) == (isRightToLeft ? 960 : 0))
    }
}

/// The playground's own parts look the same whatever style is chosen.
@MainActor
struct ToolLookTests {
    private struct Parts: View {
        var body: some View {
            VStack(alignment: .leading) {
                ForEach(Array(ToolType.allCases.enumerated()), id: \.offset) { Text("Harbour").tool($1) }
                ForEach(ToolColor.allCases, id: \.self) { Rectangle().fill($0).frame(height: 8) }
                ToolButton("Dark", glyph: .moon) {}
                ToolTabs([ToolChoice(id: "a", name: "Variants"), ToolChoice(id: "b", name: "States")], current: "a") { _ in }
                ToolStyleTrack(
                    styles: [ToolChoice(id: "a", name: "One"), ToolChoice(id: "b", name: "Two")], chosen: "a",
                    themes: [ToolChoice(id: "c", name: "Day"), ToolChoice(id: "d", name: "Night")], theme: "c", form: .rows, chooseStyle: { _ in }, chooseTheme: { _ in }
                )
            }
            .frame(width: 340)
            .background(ToolColor.page)
        }
    }

    private func picture(_ style: DSStyle, dark: Bool) throws -> Data {
        let view = Parts().dsTheme(style: style, themeID: style.themes.last?.id, dark: dark).environment(\.colorScheme, dark ? .dark : .light)
        return try #require(ImageRenderer(content: view).cgImage?.dataProvider?.data) as Data
    }

    /// The system draws the same edge one colour level up or down from one time to the next.
    private func differ(_ first: Data, _ second: Data) -> Bool {
        first.count != second.count || zip(first, second).contains { abs(Int($0) - Int($1)) > 1 }
    }

    @Test(arguments: [false, true])
    func nothingComesFromTheStyle(dark: Bool) throws {
        let first = try picture(DSLibrary.shared.defaultStyle, dark: dark)
        for style in DSLibrary.shared.styles { #expect(try !differ(first, picture(style, dark: dark)), "\(style.id)") }
        #expect(try differ(first, picture(DSLibrary.shared.defaultStyle, dark: !dark)))
    }

    @Test(arguments: [false, true])
    func wordsReadOnThePageAndOnEveryStage(dark: Bool) {
        for color in [ToolColor.text, .muted, .faint, .danger] {
            #expect(ColorFacts.ratio(color.value(isDark: dark), ToolColor.page.value(isDark: dark)) >= 4.5, "\(color)")
        }
        for style in DSLibrary.shared.styles {
            for theme in style.themes {
                let page = DSTheme(style: style, themeID: theme.id, dark: dark)
                let ground = (dark ? page.colorTheme.dark : page.colorTheme.light)[.bg]
                #expect(ColorFacts.ratio(ToolColor.muted.value(isDark: dark), ground) >= 4.5, "a caption on \(style.id) \(theme.id)")
            }
        }
    }
}

struct AmountMaskTests {
    @Test func aMaskedAmountIsNeverShown() {
        var mask = AmountMask()
        #expect(mask.shown("€128.40") == "€128.40")
        mask.isOn = true
        #expect(["128.40 EUR", "€128.40", "€0.00"].map(mask.shown) == ["••••", "••••", "••••"])
        mask.isOn = false
        #expect(mask.shown("€0.00") == "€0.00")
    }
}

struct ScreenContentTests {
    @Test func walksSortByTheirNumbersAndDays() {
        #expect(WalkLog.sorted(by: 1, isDescending: true).first?.name == "Morning walk")
        #expect(WalkLog.sorted(by: 1, isDescending: false).first?.name == "North beach")
        #expect(WalkLog.sorted(by: 2, isDescending: true).first?.name == "Long way home")
        #expect(WalkLog.sorted(by: 3, isDescending: false).first?.name == "Market round")
        #expect(WalkLog.sorted(by: 0, isDescending: false).allSatisfy { $0.cells.count == WalkLog.columns.count })
    }

    @Test func aWalkSaysItsTimeInHours() {
        let walks = WalkLog.sorted(by: 0, isDescending: false)
        #expect(walks.first { $0.name == "Hill path" }?.cells == ["Hill path", "9 Jun", "5.1 km", "1 h 20 min", "128 m", "3.8 km/h"])
        #expect(walks.first { $0.name == "Lighthouse road" }?.cells[3] == "2 h")
        #expect(WalkLog.total == "16 walks, 77.0 km")
    }

    @Test func thePlanSaysWhenItStarts() {
        #expect(PlanWords.start(DSDay(year: 2025, month: 6, day: 14), DSTime(hour: 9, minute: 30)) == "Sat 14 June, 09:30")
    }

    @Test func theMarkdownSamplesAreRead() throws {
        let all = try MarkdownSamples.all.get()
        #expect(!all.isEmpty)
        #expect(all.values.allSatisfy { !$0.blocks.isEmpty })
        let sample = Data(#"{"a":{"document":{"blocks":[{"type":"paragraph","inlines":[{"type":"strong","children":[{"type":"link","destination":"d","children":[{"type":"text","text":"tide table"}]}]}]},{"type":"later","text":"kept"}]}}}"#.utf8)
        let document = try #require(MarkdownSamples.decode(sample)["a"])
        #expect(document.blocks.last == .paragraph([.text("kept")]))
        #expect(MarkdownSamples.label(of: "d", in: document) == "tide table")
        #expect(MarkdownSamples.label(of: "other", in: document) == "other")
    }

    @Test func aSampleThatIsMissingSaysSoInItsOwnPlace() {
        #expect(throws: MarkdownSamples.Missing(reason: "The spec has no sample \"none\".")) { try MarkdownSamples.named("none").get() }
        let unread = MarkdownSamples.named("guide", in: .failure(CocoaError(.fileNoSuchFile)))
        guard case let .failure(missing) = unread else { Issue.record("It has no samples to draw"); return }
        #expect(missing.reason.hasPrefix("The samples cannot be read"))
    }
}

@MainActor
struct ScrollOnceTests {
    /// One scroll for each part, inside the layout that moved them, hung pages of the playground when a phone was turned.
    @Test func aPageMovesOnceForAllItsParts() async {
        let once = ScrollOnce()
        var now: CGFloat = 100, wanted: CGFloat? = 0, scrolls: [CGFloat] = []
        func layOut(_ places: [CGFloat?]) async {
            for place in places {
                wanted = place
                once.ask { wanted.map { (now, $0) } } scroll: { scrolls.append($0); now = $0 }
            }
            #expect(!scrolls.contains { $0 == places.last }, "not inside the layout")
            for _ in 0 ..< 5 { await Task.yield() }
        }
        await layOut((1 ... 60).map { 100 + CGFloat($0) })
        #expect(scrolls == [160], "to where the last part says")
        await layOut([170, 180])
        #expect(scrolls == [160, 180], "and again after another layout")
        scrolls = []
        await layOut([300, 180.2])
        await layOut([nil])
        #expect(scrolls.isEmpty, "nothing to move")
    }
}
