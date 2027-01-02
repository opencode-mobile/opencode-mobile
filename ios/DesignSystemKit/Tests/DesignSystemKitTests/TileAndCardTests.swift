import SwiftUI
import Testing
@testable import DesignSystemKit

/// What Action Tile, Selectable Card, Stat Tile, Feature Item, Meter, Progress Ring, Code Snippet and the layouts took on for an app with
/// components of its own.
@MainActor
struct TileAndCardTests {
    private let base = DSTheme(style: DSLibrary.shared.defaultStyle)
    private var openCode: DSTheme { get throws { try DSTheme(style: #require(DSLibrary.shared.style("opencode"))) } }
    private var block: some View { Color.red.frame(width: 30, height: 10) }

    // MARK: Layout

    @Test func aFadeIsAsTallAsItIsTold() throws {
        #expect(try picture(DSBottomFade(height: 72), width: 40).height == 72)
        #expect(try differ(picture(DSBottomFade(height: 72, strength: .part), width: 40), picture(DSBottomFade(height: 72), width: 40)))
    }

    @Test func linesHaveAGapOfTheirOwn() throws {
        func height(_ gap: DSFlowGap?, _ lineGap: DSFlowGap?) throws -> Int {
            try picture(DSFlowLayout(gap: gap, lineGap: lineGap) { ForEach(0 ..< 4, id: \.self) { _ in block } }, width: 70).height
        }
        #expect(try height(.units(6), .units(3)) == 23)
        #expect(try height(.units(6), nil) == 26)
        #expect(try height(.step(.xs), nil) == 20 + Int(base.space.xs))
    }

    @Test func columnsStayWithinTheirBounds() {
        func count(_ width: CGFloat) -> Int { DSGridLayout(columns: .adaptive, gap: 10, narrowest: 160, minColumns: 2, maxColumns: 4).count(width: width) }
        #expect([0, 200, 499, 500, 670, 2000].map(count) == [2, 2, 2, 3, 4, 4])
    }

    @Test func aPageHasTheWidthOfTheApp() throws {
        for theme in [base, try openCode] {
            let page = try picture(DSReadableColumn(maxWidth: 100) { Color.red.frame(height: 10) }, width: 180, theme: theme)
            #expect(try red(page) == CGRect(x: 40, y: 0, width: 100, height: 10))
        }
    }

    // MARK: Action Tile

    private func tile(_ theme: DSTheme, on: Bool = true, pressed: Bool = false, badge: Bool = false) throws -> CGImage {
        try picture(
            DSActionTile(.bell, label: "Bell", labelMaxLines: 1) {} badge: { if badge { block } }.disabled(!on).dsPreviewState(pressed ? .pressed : nil), width: 180, theme: theme
        )
    }

    @Test func aBadgeStandsInTheCorner() throws {
        let theme = try openCode, place = try red(tile(theme, badge: true)), none = try red(tile(theme))
        #expect(place.maxX == 180 - theme.space.md && place.minY == theme.space.md && none.isNull)
    }

    @Test func aPressedTileChangesItsGround() throws {
        let style = try testStyle(["state": ["press": "scale", "pressScale": 0.97], "components": ["actionTile": ["press": "ground"]]], colors: ["surfacePressed": "#E7E7E7"])
        let theme = DSTheme(style: style), colors = try sRGB(tile(theme, pressed: true)), ground = theme.colorTheme.light[.surfacePressed]
        #expect(abs(colors(90, 12).red - ground.red) < 0.02 && abs(colors(90, 12).blue - ground.blue) < 0.02)
        // It shrinks to 0.97, so nothing is left at its edge.
        #expect(colors(0, 44).red == 0)
    }

    @Test func aQuietDisabledTileKeepsItsGround() throws {
        let theme = try openCode.overriding("actionTile", ["disabledLook": "quiet"])
        let on = try sRGB(tile(theme)), off = try sRGB(tile(theme, on: false)), faded = try sRGB(tile(openCode, on: false))
        #expect(off(90, 12) == on(90, 12))
        #expect(faded(90, 12) != on(90, 12))
        #expect(try differ(tile(theme), tile(theme, on: false)))
    }

    // MARK: Selectable Card

    private func card(_ theme: DSTheme, _ look: DSSelectableCardLook? = nil, isSelected: Bool = true, tag: String? = nil, width: CGFloat = 240) throws -> CGImage {
        try picture(DSSelectableCard("Pier", body: "By the water", tag: tag, isSelected: isSelected, look: look) {} preview: { block }, width: width, theme: theme)
    }

    @Test func aPreviewStandsBelowOrAtTheEnd() throws {
        let theme = try DSTheme(style: openCodeOver(["between": ["selectableCard": ["opencode.option": ["minHeight": 72]]]])), below = try red(card(theme)), end = try red(card(theme, .own("opencode.option")))
        #expect(below.minX == theme.space.md)
        #expect(end.maxX == 240 - theme.space.md && abs(end.midY - 36) < 1)
    }

    @Test func aTagGoesUnderATitleItDoesNotFitBeside() throws {
        let theme = try openCode, tag = "Free this whole weekend"
        #expect(try card(theme, tag: tag, width: 130).height > card(theme, tag: tag, width: 320).height + 10)
    }

    @Test func aRadioIsThereBeforeItIsChosen() throws {
        let theme = try openCode, check = theme.overriding("selectableCard", ["mark": "check"]), radio = theme.overriding("selectableCard", ["mark": "radio"])
        #expect(try differ(card(check, isSelected: false), card(radio, isSelected: false)))
        #expect(try differ(card(radio, isSelected: false), card(radio)))
    }

    // MARK: Numbers

    @Test func aDetailMakesATileTaller() throws {
        func height(_ detail: String?, _ lines: Int? = nil) throws -> Int {
            try picture(DSStatTile(value: "42", label: "Trips", detail: detail, detailMaxLines: lines), width: 120).height
        }
        let long = "Two more than in the week before that one"
        #expect(try height(nil) < height(long, 1))
        #expect(try height(long, 1) < height(long))
    }

    @Test func aRowOfAMeterKeepsItsPlaces() throws {
        for split in ["label", "shares"] {
            let theme = base.overriding("meter", ["rowSplit": split])
            let short = try picture(DSMeter("A", value: 0.5, layout: .row, valueText: "3"), width: 300, theme: theme)
            let long = try picture(DSMeter("A name that is far too long for it", value: 0.5, layout: .row, valueText: "3"), width: 300, theme: theme)
            #expect(short.height == long.height, "\(split)")
        }
    }

    @Test func aRingHasTheSizeAndNoWords() throws {
        #expect(try picture(DSProgressRing(value: 0.4, label: "Copied", diameter: 20)).width == 20)
        #expect(try picture(DSProgressRing(value: 0.4, label: "Copied", diameter: 20)).height == 20)
        let waiting = try picture(DSProgressRing(kind: .indeterminate, diameter: 40, isDecorative: true))
        #expect(try !differ(waiting, picture(DSProgressRing(value: 0.28, diameter: 40, isDecorative: true))))
    }

    @Test func aRingFillsFromWhereItIsTold() throws {
        func ring(_ start: DSProgressRing.Start) throws -> some View { DSProgressRing(value: 0.25, diameter: 40, start: start, isDecorative: true) }
        #expect(try differ(picture(ring(.top)), picture(ring(.bottom))))
        #expect(try !differ(picture(ring(.top).rotationEffect(.degrees(180))), picture(ring(.bottom))))
    }

    @Test func aRingCanBeAsLargeAsItsPlace() throws {
        let own = try picture(DSProgressRing(value: 0.4, diameter: 24, isDecorative: true))
        #expect(try !differ(own, picture(DSProgressRing(value: 0.4, diameter: .infinity, isDecorative: true).frame(width: 24, height: 24))))
    }

    @Test func aNumberCanHaveDigitsOfOneWidth() throws {
        func tile(_ value: String, _ digits: DSStatTile.Digits) throws -> CGImage { try picture(DSStatTile(value: value, label: "", valueDigits: digits), width: 200) }
        #expect(try differ(tile("111", .tabular), tile("111", .auto)))
        #expect(try !differ(picture(DSStatTile(value: "111", label: ""), width: 200), tile("111", .auto)))
    }

    // MARK: Press and disabled

    @Test func aStyleSaysWhereThePressLies() throws {
        #expect(try testStyle(["state": ["pressPlace": "over"]]).state.pressPlace == .over)
        #expect(DSLibrary.shared.styles.allSatisfy { $0.state.pressPlace == nil })
    }

    @Test func aPressLiesOverWhatACardHolds() throws {
        func pressed(_ state: [String: Any]) throws -> CGRect {
            let card = DSSelectableCard("", isSelected: false) {} preview: { block }
            return try red(picture(card.dsPreviewState(.pressed), width: 200, theme: DSTheme(style: testStyle(["state": state.merging(["pressedOverlay": 0.5]) { $1 }]))))
        }
        #expect(try !pressed([:]).isNull && pressed(["pressPlace": "over"]).isNull)
    }

    // MARK: Text

    @Test func codeWrapsOrScrolls() throws {
        let code = "plan --route harbour --by the-old-mill --and back"
        #expect(try picture(DSCodeSnippet(code, copy: .none, lines: .wrap), width: 160).height > picture(DSCodeSnippet(code, copy: .none), width: 160).height)
    }

    @Test func aSyntaxThemeBringsItsColours() throws {
        let colors = DSCodeSnippet.CodeColors(ground: .red)
        let ground = try red(picture(DSCodeSnippet(runs: [.init("plan", color: .blue)], codeColors: colors, copy: .none, lines: .wrap), width: 120))
        #expect(ground.width == 120)
    }

    @Test func aTextStartsAtTheSideOfItsOwnLanguage() throws {
        func item(_ direction: DSFeatureItem.TextDirection) throws -> CGImage {
            try picture(DSFeatureItem(.bell, title: "Harbour", textDirection: direction).environment(\.layoutDirection, .rightToLeft), width: 300)
        }
        #expect(try differ(item(.app), item(.content)))
    }

    // MARK: Style

    @Test func aPlatformHasAPressAndLooksOfItsOwn() throws {
        let theme = try DSTheme(style: openCodeOver(["platforms": ["ios": [
            "components": ["selectableCard": ["press": "system"]], "looks": ["selectableCard": ["opencode.option": ["press": "auto"]]],
        ]]]))
        #expect(theme.state.press == .scale && theme.state.pressedOverlay == 0.16 && theme.motion.pressScale == 0.97)
        #expect(theme.component("selectableCard").option("press") == "system")
        #expect(theme.component("selectableCard", look: DSSelectableCardLook.own("opencode.option")).option("press") == "auto")
    }
}
