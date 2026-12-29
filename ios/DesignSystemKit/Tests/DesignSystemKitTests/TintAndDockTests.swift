import SwiftUI
import Testing
@testable import DesignSystemKit

/// A tint from a picture on a Mini Player and a Media Header, the glyphs and long words of that header, and the Floating Dock.
@MainActor
struct TintAndDockTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
    private let red = DSColorValue(hex: "#FF0000")!

    private func painted(_ roles: [DSColorRole: Color]) -> DSTheme { theme.with(colors: theme.colors.replacing(roles), wash: nil) }

    // MARK: The ground of a tint

    @Test func aTintIsAsStrongAsItsWordsAllow() throws {
        for style in DSLibrary.shared.styles {
            for dark in [false, true] {
                let theme = DSTheme(style: style, dark: dark), values = dark ? theme.colorTheme.dark : theme.colorTheme.light
                for hex in ["#FF0000", "#476B67", "#808080", "#FFFFFF", "#000000"] {
                    let tint = try #require(DSColorValue(hex: hex)), ground = theme.tinted(tint, inks: [.init(role: .text, opacity: 0.8)])
                    let page = values.bg.mixed(over: try #require(DSColorValue(hex: "#FFFFFF")))
                    #expect(values.text.mixed(0.8, over: ground).contrast(with: ground) >= 4.5 || ground.hex == page.hex, "\(style.id) \(hex)")
                    // The step before it did not do.
                    let steps = (1 ... 10).reversed().map { tint.mixed(Double($0) / 10, over: page) }
                    if let index = steps.firstIndex(where: { $0.hex == ground.hex }), index > 0, steps[index - 1].hex != ground.hex {
                        #expect(values.text.mixed(0.8, over: steps[index - 1]).contrast(with: steps[index - 1]) < 4.5, "\(style.id) \(hex)")
                    }
                }
            }
        }
    }

    @Test func aColourThatWordsCanStandOnStaysAsItIs() throws {
        let page = theme.colorTheme.light.bg
        #expect(theme.tinted(page, inks: [.init(role: .text)]).hex.uppercased() == page.hex.uppercased())
        #expect(red.contrast(with: red) == 1)
        #expect(try abs(#require(DSColorValue(hex: "#000000")).contrast(with: #require(DSColorValue(hex: "#FFFFFF"))) - 21) < 0.001)
        // A shade over any picture asks for more than the tint alone.
        let grey = try #require(DSColorValue(hex: "#A0A0A0")), alone = theme.tinted(grey, inks: [.init(role: .text)]), shaded = theme.tinted(grey, inks: [.init(role: .text)], shaded: [.init(role: .text)])
        #expect(shaded.contrast(with: page) <= alone.contrast(with: page))
    }

    // MARK: Mini Player

    private func player(_ tint: DSColorValue? = nil, tone: DSMiniPlayerAction.Tone = .default) -> some View {
        DSMiniPlayer("Night Ferry", subtitle: "Low Tide Club", source: .sample(.six), actions: [DSMiniPlayerAction(.plusCircle, label: "Saved", tone: tone) {}], tint: tint) {}
    }

    @Test func aTintTakesThePlaceOfAnyFill() throws {
        let tint = try #require(DSColorValue(hex: "#FFC9C9"))
        for fill in ["raised", "inverse"] {
            let one = theme.overriding("miniPlayer", ["fill": fill, "elevation": "none"])
            #expect(try differ(picture(player(tint), width: 320, theme: one), picture(player(), width: 320, theme: one)))
        }
        // Whatever the style fills it with, it looks the same.
        func drawn(_ fill: String) throws -> CGImage { try picture(player(tint), width: 320, theme: theme.overriding("miniPlayer", ["fill": fill, "elevation": "none"])) }
        #expect(try !differ(drawn("raised"), drawn("inverse")))
    }

    @Test func anActionThatIsOnHasTheAccent() throws {
        func accent(_ tone: DSMiniPlayerAction.Tone, _ fill: String, _ tint: DSColorValue? = nil) throws -> Bool {
            let theme = painted([.accentText: .red]).overriding("miniPlayer", ["fill": fill, "material": "solid"]), other = painted([.accentText: .green]).overriding("miniPlayer", ["fill": fill, "material": "solid"])
            return try differ(picture(player(tint, tone: tone), width: 320, theme: theme), picture(player(tint, tone: tone), width: 320, theme: other))
        }
        #expect(try accent(.accent, "raised") && !accent(.default, "raised"))
        #expect(try !accent(.accent, "inverse"), "nothing vouches for it there")
        #expect(try accent(.accent, "inverse", DSColorValue(hex: "#EEEEEE")))
    }

    // MARK: Media Header

    private func header(_ title: String? = nil, tint: DSColorValue? = nil, place: DSMediaHeaderTitlePlace = .over, height: DSMediaHeaderHeight = .short) -> some View {
        DSMediaHeader(title, height: height, titlePlace: place, tint: tint) { Color.blue }
    }

    @Test func thePictureRunsOutIntoTheTintAndThatIntoThePage() throws {
        let light = theme.overriding("mediaHeader", ["foot": "page", "pageRadius": "none"])
        func draw(_ tint: DSColorValue?, _ theme: DSTheme) throws -> CGImage { try picture(header(tint: tint).padding(.bottom, 200).background(Color.white), width: 300, theme: theme) }
        let tint = try #require(DSColorValue(hex: "#C9FFC9")), plain = try draw(nil, light), tinted = try draw(tint, light)
        #expect(try differ(plain, tinted))
        func part(_ image: CGImage, _ rows: Range<Int>) throws -> CGImage { try picture(Image(decorative: #require(image.cropping(to: CGRect(x: 0, y: rows.lowerBound, width: image.width, height: rows.count))), scale: 1)) }
        let end = 168 + Int(theme.size.touch) * 3
        // From where the picture starts to run out to three times `touch` under it.
        #expect(try !differ(part(plain, 0 ..< 168 - Int(theme.space.xxl)), part(tinted, 0 ..< 168 - Int(theme.space.xxl))))
        #expect(try differ(part(plain, 168 ..< 200), part(tinted, 168 ..< 200)))
        #expect(try differ(part(plain, end - 30 ..< end - 10), part(tinted, end - 30 ..< end - 10)))
        #expect(try !differ(part(plain, end ..< plain.height), part(tinted, end ..< tinted.height)))
        // With an edge at its foot a tint does nothing, nor with round corners.
        for settings in [["foot": "edge"], ["pageRadius": "lg"]] {
            let other = light.overriding("mediaHeader", settings)
            #expect(try !differ(draw(nil, other), draw(tint, other)))
        }
    }

    /// README: "When the words have moved out under the picture, a tint still starts at the picture's own bottom edge".
    @Test func aTintStartsAtThePictureWhereverTheWordsAre() throws {
        let light = theme.overriding("mediaHeader", ["foot": "page", "pageRadius": "none"]), tint = try #require(DSColorValue(hex: "#C9FFC9"))
        let long = Array(repeating: "The long way round the lighthouse", count: 8).joined(separator: " ")
        for (title, place) in [(long, DSMediaHeaderTitlePlace.over), ("Walks", .under)] {
            func draw(_ tint: DSColorValue?) throws -> CGImage {
                let image = try picture(header(title, tint: tint, place: place).background(Color.white), width: 300, theme: light)
                #expect(image.height > 168, "the words are under it")
                // The first rows under the picture, beside the words.
                return try picture(Image(decorative: #require(image.cropping(to: CGRect(x: 0, y: 169, width: 8, height: 6))), scale: 1))
            }
            #expect(try differ(draw(tint), draw(nil)), "\(place)")
            // It is at its strongest there.
            let ground = light.tinted(tint, inks: [.init(role: .text), .init(role: .textMuted)], shaded: [.init(role: .text)]).color
            let image = try draw(tint), full = try picture(ground.frame(width: 8, height: 6))
            let pixels = try [image, full].map { try Array(#require($0.dataProvider?.data) as Data) }
            #expect(zip(pixels[0], pixels[1]).allSatisfy { abs(Int($0) - Int($1)) < 16 }, "\(place)")
        }
    }

    /// README: "A word of the title or the subtitle that is wider than the page breaks inside".
    @Test func aWordWiderThanThePageBreaksInside() throws {
        let word = "Weekendausflugsplanungswochenende", theme = painted([.text: .red]).overriding("mediaHeader", ["titleText": "display"])
        for place in DSMediaHeaderTitlePlace.allCases {
            let page = DSMediaHeader(word, height: .tall, titlePlace: place) { Color.blue }.environment(\.colorScheme, .light)
            let image = try picture(page.padding(.horizontal, 40).background(Color.white), width: 280, theme: place == .under ? theme : theme.overriding("mediaHeader", ["foot": "page", "pageRadius": "none"]))
            let extent = try DesignSystemKitTests.red(image), line = theme.type.display.lineHeight
            #expect(extent.minX >= 40 && extent.maxX <= 240, "\(place): inside the page, \(extent)")
            #expect(extent.height > line * 1.5, "\(place): on more than one line and not cut, \(extent)")
        }
    }

    @Test func theGlyphsOnThePictureHaveTheirOwnSize() throws {
        func draw(_ glyph: String, isScrolled: Bool = false, bar: String = "auto") throws -> CGImage {
            let header = DSMediaHeader("Walks", leading: .back, leadingLabel: "Back", isScrolled: isScrolled) { Color.blue }
            return try picture(header, width: 300, theme: theme.overriding("mediaHeader", ["actionGlyph": glyph]).overriding("topBar", ["actionGlyph": bar]))
        }
        #expect(try differ(draw("auto"), draw("iconMd")) && differ(draw("iconMd"), draw("iconLg")))
        #expect(try !differ(draw("auto", isScrolled: true), draw("iconLg", isScrolled: true)), "the bar keeps the Top Bar's")
        #expect(try !differ(draw("auto"), draw("auto", bar: "iconLg")), "and the picture does not take that")
    }

    // MARK: Floating Dock

    private var dock: DSFloatingDock {
        DSFloatingDock([DSBarAction(.list, label: "List") {}, DSBarAction(.plus, label: "Add", emphasis: .primary) {}, DSBarAction(.bell, label: "Notifications") {}])
    }
    private func docked(_ settings: [String: String]) -> DSTheme { theme.overriding("floatingDock", ["material": "solid", "elevation": "none", "stroke": "none"].merging(settings) { $1 }) }

    @Test func aDockFillsItsPlaceAndStandsInOnAPage() throws {
        let reds = painted([.surface: .red]).overriding("floatingDock", ["material": "solid", "fill": "surface", "elevation": "none", "stroke": "none", "radius": "none"])
        for labels in ["none", "below"] {
            let fill = reds.overriding("floatingDock", ["width": "fill", "labels": labels]), hug = reds.overriding("floatingDock", ["labels": labels])
            #expect(try DesignSystemKitTests.red(picture(dock, width: 390, theme: fill)).width == 390, "\(labels)")
            #expect(try DesignSystemKitTests.red(picture(dock, width: 390, theme: hug)).width < 380, "\(labels)")
            let padX = theme.component("screenScaffold").space("padX")
            let page = DSScreenScaffold { Color.clear } floatingCenter: { dock }.frame(height: 400)
            let place = try DesignSystemKitTests.red(picture(page, width: 390, theme: fill))
            #expect(place.minX == 2 * padX && place.maxX == 390 - 2 * padX, "\(labels)")
        }
    }

    @Test func aLabelledDockDrawsItsActionsAlike() throws {
        func dock(_ emphasis: DSIconButton.Emphasis) -> DSFloatingDock { DSFloatingDock([DSBarAction(.list, label: "List") {}, DSBarAction(.plus, label: "Add", emphasis: emphasis) {}]) }
        func draw(_ emphasis: DSIconButton.Emphasis, _ labels: String) throws -> CGImage { try picture(dock(emphasis), theme: docked(["labels": labels])) }
        #expect(try differ(draw(.primary, "none"), draw(.tertiary, "none")))
        #expect(try !differ(draw(.primary, "below"), draw(.tertiary, "below")))
        #expect(try CGFloat(draw(.primary, "below").height) == theme.size.touch + 2 * theme.space.xs)
        // It is solid, whatever the style says.
        #expect(theme.overriding("floatingDock", ["material": "glass", "labels": "below", "fill": "surface"]).component("floatingDock").option("material") == "solid")
        #expect(DSDockRow.share(natural: [20, 60], room: nil, gap: 8, fills: false) == 60)
        #expect(DSDockRow.share(natural: [20, 60], room: 88, gap: 8, fills: false) == 40)
        #expect(DSDockRow.share(natural: [20, 60], room: 208, gap: 8, fills: false) == 60 && DSDockRow.share(natural: [20, 60], room: 208, gap: 8, fills: true) == 100)
    }

    /// README: a label breaks between words only and takes two lines at most. When one does not fit so, none is drawn.
    @Test func aDockShowsAllOfItsLabelsOrNone() throws {
        func draw(_ labels: [String], _ width: CGFloat?, fit: CGFloat = 1, _ setting: String = "fill") throws -> CGImage {
            let dock = DSFloatingDock(labels.map { DSBarAction(.list, label: $0) {} })
            return try picture(dock.environment(\.dsTextFit, fit), width: width, theme: docked(["labels": "below", "width": setting]))
        }
        /// Whether words are drawn: without them docks with other words look the same.
        func hasWords(_ labels: [String], _ width: CGFloat?, fit: CGFloat = 1, _ setting: String = "fill") throws -> Bool {
            try differ(draw(labels, width, fit: fit, setting), draw(labels.map { String($0.reversed()) }, width, fit: fit, setting))
        }
        let one = ["List", "Notifications", "Add"], two = ["List", "Saved places", "Add"], three = ["List", "All of the saved places near here", "Add"]
        let line = try draw(["List", "Search", "Add"], 390).height
        #expect(try hasWords(one, 390) && !hasWords(one, 200), "a word does not break inside")
        #expect(try hasWords(two, 200) && draw(two, 200).height > line, "two lines")
        #expect(try hasWords(two, 390) && draw(two, 390).height == line, "where there is room, one")
        #expect(try !hasWords(three, 260), "nor does it take a third line")
        #expect(try CGFloat(draw(one, 200).height) == theme.size.touch + 2 * theme.space.xs, "the glyphs keep their targets")
        // Larger text takes the labels away, and more room brings them back.
        #expect(try !hasWords(two, 200, fit: 2) && hasWords(two, 390, fit: 2))
        // One that hugs has them on one line while there is room for that.
        #expect(try hasWords(two, nil, "hug") && draw(two, nil, "hug").height == line && !hasWords(one, 180, "hug"))
        #expect("Saved places".dsWaysOnTwoLines == [["Saved places"], ["Saved", "places"]])
    }

    @Test func aPrimaryDockSwapsItsPrimaryAction() throws {
        let theme = painted([.primary: .blue, .onPrimary: .red]).overriding("floatingDock", ["fill": "primary", "material": "solid", "elevation": "none", "stroke": "none", "radius": "none"])
        let plain = DSFloatingDock([DSBarAction(.list, label: "List") {}]), primary = DSFloatingDock([DSBarAction(.list, label: "List", emphasis: .primary) {}])
        let glyph = try DesignSystemKitTests.red(picture(plain, theme: theme)), shape = try DesignSystemKitTests.red(picture(primary, theme: theme))
        #expect(!glyph.isNull && glyph.width <= theme.size.iconSm)
        #expect(shape.width == theme.component("iconButton").size("sizeCompact"))
    }
}
