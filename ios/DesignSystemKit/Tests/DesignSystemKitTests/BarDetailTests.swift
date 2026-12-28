import SwiftUI
import Testing
@testable import DesignSystemKit

/// The finer settings of Top Bar, Tab Bar and Tabs, and what a sheet and a Modal take from them.
@MainActor
struct BarDetailTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
        .overriding("topBar", ["fill": "bg", "actionFill": "ghost", "actionMaterial": "solid", "titleAlign": "start", "rule": "none"])
        .overriding("tabBar", ["container": "docked", "material": "solid", "indicator": "none", "fill": "bg", "stroke": "none"])
        .overriding("tabs", ["indicator": "underline", "rule": "none", "selectedColor": "text", "padX": "lg"])

    private func reds(_ roles: [DSColorRole], _ component: String, _ settings: [String: String]) -> DSTheme {
        theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: roles.map { ($0, Color.red) })), wash: nil).overriding(component, settings)
    }

    private func height(_ view: some View, _ component: String, _ settings: [String: String]) throws -> CGFloat {
        try CGFloat(picture(view, width: 320, theme: theme.overriding(component, settings)).height)
    }

    // MARK: Top Bar

    private let more = DSBarAction(.more, label: "More") {}
    private var mark: some View { Color.red.frame(width: 20, height: 20) }

    @Test func theRoomOverTheRowIsTheBarsOwn() throws {
        for size in DSTopBar.Size.allCases {
            let bar = DSTopBar("Trip", size: size, actions: [more])
            #expect(try height(bar, "topBar", ["topGap": "lg"]) - height(bar, "topBar", [:]) == theme.space.lg)
        }
        let scrolled = DSTopBar("Trip", isScrolled: true)
        #expect(try height(scrolled, "topBar", ["topGap": "lg"]) - height(scrolled, "topBar", [:]) == theme.space.lg)
    }

    @Test func theButtonsOfAMediaHeaderStandAsMuchLower() throws {
        func top(_ gap: String, isScrolled: Bool) throws -> CGFloat {
            let theme = reds([.text], "topBar", ["topGap": gap]).overriding("iconButton", ["secondaryFill": "ghost", "secondaryColor": "text"])
            let header = DSMediaHeader(leading: .back, leadingLabel: "Back", isScrolled: isScrolled) { Color.blue }
            // On a picture everything is drawn in the dark colours, so this looks at the whole difference.
            return try isScrolled ? red(picture(header, width: 300, theme: theme)).minY : CGFloat(differ(picture(header, width: 300, theme: theme), picture(header, width: 300, theme: theme.overriding("topBar", ["topGap": "none"]))) ? 1 : 0)
        }
        #expect(try top("lg", isScrolled: true) - top("none", isScrolled: true) == theme.space.lg)
        #expect(try top("lg", isScrolled: false) == 1 && top("none", isScrolled: false) == 0)
    }

    @Test func theRoomUnderAPartIsTheBarsOwn() throws {
        let bar = DSTopBar("Trip", below: { Color.red.frame(height: 30) })
        #expect(try height(bar, "topBar", ["belowFoot": "none"]) == height(bar, "topBar", [:]) - theme.space.sm)
        let image = try picture(bar, width: 320, theme: theme.overriding("topBar", ["belowFoot": "none"]))
        #expect(try red(image).maxY == CGFloat(image.height), "it ends on the bar's bottom edge")
    }

    @Test func theTextGapStandsAtBothSizes() throws {
        for size in DSTopBar.Size.allCases {
            let bar = DSTopBar("Trip", subtitle: "Three stops", size: size)
            // At the regular size words taller than the row's least height, at the large size words that never fill it.
            let role = size == .regular ? "display" : "micro", settings = ["titleText": role, "subtitleText": role]
            #expect(try height(bar, "topBar", settings.merging(["textGap": "sm"]) { $1 }) - height(bar, "topBar", settings) == theme.space.sm)
        }
    }

    @Test func theSubtitleTakesTheTextColour() throws {
        let theme = reds([.textMuted], "topBar", [:])
        #expect(try !red(picture(DSTopBar("Trip", subtitle: "Three stops"), width: 320, theme: theme)).isNull)
        #expect(try red(picture(DSTopBar("Trip", subtitle: "Three stops"), width: 320, theme: theme.overriding("topBar", ["subtitleColor": "text"]))).isNull)
    }

    @Test(arguments: [("sm", DSSpaceStep.sm), ("md", .md), ("lg", .lg), ("xl", .xl)])
    func actionsStandAsFarApartAsItSays(word: String, step: DSSpaceStep) throws {
        for fill in ["ghost", "tonal"] {
            let bar = DSTopBar(actionsContent: { mark; mark })
            #expect(try red(picture(bar, width: 320, theme: theme.overriding("topBar", ["actionFill": fill, "actionGap": word]))).width == 40 + theme.space[step])
        }
    }

    @Test func theActionGapIsNotThatOfACapsule() throws {
        let bar = DSTopBar(actions: [more, more]), joined = ["actionFill": "tonal", "actionGroup": "joined"]
        func draw(_ more: [String: String]) throws -> CGImage { try picture(bar, width: 320, theme: theme.overriding("topBar", joined.merging(more) { $1 })) }
        #expect(try !differ(draw([:]), draw(["actionGap": "xl"])))
    }

    @Test(arguments: [("md", DSSpaceStep.md), ("lg", .lg)])
    func theTitleStandsAsFarFromWhatLeads(word: String, step: DSSpaceStep) throws {
        // The title moves by what the gap has more than its own `sm`.
        func start(_ gap: String) throws -> CGFloat {
            let theme = reds([.text], "topBar", ["leadingGap": gap])
            return try red(picture(DSTopBar("HHH", leadingContent: { Color.blue.frame(width: 20, height: 20) }), width: 320, theme: theme)).minX
        }
        #expect(try start(word) - start("auto") == theme.space[step] - theme.space.sm)
    }

    @Test func aLargerGlyphIsAThirdLargerThanLarge() throws {
        #expect(DSBarGlyph.extraLarge.length(theme) == theme.size.iconLg * 4 / 3)
        func side(_ glyph: String) throws -> CGFloat {
            try red(picture(DSTopBar(leading: .back, leadingLabel: "Back"), width: 320, theme: reds([.text], "topBar", ["actionGlyph": glyph, "backGlyph": "chevron"]))).height
        }
        #expect(try side("iconXl") > side("iconLg") * 1.2)
    }

    // MARK: Modal and Bottom Sheet

    @Test func aModalHasARoomOverItsRowOnlyUnderTheStatusBar() throws {
        func changes(_ cover: String) throws -> Bool {
            let modal = DSModal("Trip", leadingLabel: "Close") { Color.clear }.environment(\.dsOverlayPhase, .still).frame(height: 400)
            let theme = theme.overriding("modal", ["cover": cover])
            return try differ(picture(modal, width: 300, theme: theme), picture(modal, width: 300, theme: theme.overriding("topBar", ["topGap": "lg"])))
        }
        #expect(try changes("full") && !changes("card"))
    }

    @Test func aModalSizesItsTitle() throws {
        let modal = DSModal("Trip", leadingLabel: "Close") { Color.clear }.environment(\.dsOverlayPhase, .still).frame(height: 400)
        let small = theme.overriding("topBar", ["titleText": "caption"])
        func draw(_ word: String, _ theme: DSTheme) throws -> CGImage { try picture(modal, width: 300, theme: theme.overriding("modal", ["titleText": word])) }
        #expect(try differ(draw("heading", small), draw("auto", small)))
        #expect(try !differ(draw("heading", small), draw("auto", theme.overriding("topBar", ["titleText": "heading"]))))
        #expect(try differ(draw("heading", small), draw("label", small)) && differ(draw("bodyStrong", small), draw("label", small)))
    }

    // MARK: Tab Bar

    private func bar(_ selected: Int = 0, labels: DSTabBarLabels = .always) -> some View {
        DSTabBar([DSTabBarItem(id: 0, glyph: .home, label: "Everything"), DSTabBarItem(id: 1, glyph: .user, label: "Profile")], selection: .constant(selected), labels: labels)
    }

    @Test func aTabBarIsAsTallAsItSays() throws {
        #expect(try height(bar(labels: .none), "tabBar", [:]) == theme.size.row)
        #expect(try height(bar(labels: .none), "tabBar", ["height": "touch"]) == theme.size.touch)
    }

    @Test func aLowItemStandsAtTheFootOfAsTallABar() throws {
        func place(_ word: String, _ labels: DSTabBarLabels) throws -> CGRect {
            try red(picture(bar(labels: labels), width: 320, theme: reds([.text, .textMuted], "tabBar", ["itemPlace": word, "height": "controlLg", "text": "micro"])))
        }
        let row = theme.overriding("tabBar", ["text": "micro"])
        let low = try picture(bar(), width: 320, theme: row.overriding("tabBar", ["itemPlace": "low"])), center = try picture(bar(), width: 320, theme: row)
        #expect(low.height == center.height)
        #expect(try place("low", .always).minY >= place("center", .always).minY)
        #expect(try place("low", .none) == place("center", .none), "without labels all stand in the middle")
        #expect(try differ(low, center))
    }

    @Test func aRestingLabelHasItsOwnRoleAndNothingMoves() throws {
        func size(_ selected: Int, _ rest: String) throws -> CGSize {
            let image = try picture(bar(selected).fixedSize(), theme: theme.overriding("tabBar", ["text": "caption", "restText": rest]))
            return CGSize(width: image.width, height: image.height)
        }
        for word in ["same", "labelSmall", "caption", "micro"] { #expect(try size(0, word) == size(1, word), "\(word)") }
        #expect(try differ(
            picture(bar(), width: 320, theme: theme.overriding("tabBar", ["text": "body", "restText": "labelSmall"])),
            picture(bar(), width: 320, theme: theme.overriding("tabBar", ["text": "body"]))
        ))
    }

    @Test func onlyTheSelectedGlyphTakesTheBrandColour() throws {
        func extent(_ indicator: String, _ labels: DSTabBarLabels) throws -> CGRect {
            try red(picture(bar(labels: labels), width: 320, theme: reds([.primary], "tabBar", ["indicator": indicator, "selectedGlyphColor": "primary", "selectedColor": "text"])))
        }
        let glyph = try extent("none", .none)
        #expect(!glyph.isNull && glyph.maxX < 160)
        #expect(try extent("none", .always).height == glyph.height, "the label keeps its colour")
        #expect(try !extent("bar", .always).isNull && extent("pill", .always).isNull && extent("block", .always).isNull)
    }

    // MARK: Tabs

    private func tabs(_ width: DSTabsWidth = .fill, icon: DSGlyph? = nil) -> some View {
        DSTabs([DSTabsItem(id: 0, label: "HHH", trailingIcon: icon), DSTabsItem(id: 1, label: "HH")], selection: .constant(0), width: width)
    }

    private func line(_ settings: [String: String], icon: DSGlyph? = nil) throws -> CGRect {
        // Only the line: the words are in the same colour, so they are made very small in height by looking at the last rows.
        let image = try picture(tabs(icon: icon), width: 300, theme: reds([.text], "tabs", settings)), thick = Int(theme.stroke.thick)
        return try red(#require(image.cropping(to: CGRect(x: 0, y: image.height - thick, width: image.width, height: thick))))
    }

    @Test func theLineIsAsWideAsTheItemOrItsWords() throws {
        #expect(try line([:]).width == 150)
        let words = try line(["indicatorWidth": "label"]), marked = try line(["indicatorWidth": "label"], icon: .filter)
        #expect(words.width < 60 && abs(words.midX - 75) <= 1)
        #expect(marked.width == words.width && marked.minX < words.minX, "an icon is left out")
    }

    @Test func aLowerItemTakesLessOfThePage() throws {
        #expect(try height(tabs(), "tabs", [:]) == theme.size.touch)
        for indicator in ["underline", "pill", "none"] {
            #expect(try height(tabs(), "tabs", ["indicator": indicator, "itemHeight": "controlSm"]) == theme.size.controlSm)
        }
        #expect(try height(tabs(.scroll), "tabs", ["itemHeight": "controlMd"]) == theme.size.controlMd)
    }

    /// The renderer does not draw what scrolls, but it has its size.
    @Test func theWordsStandOnTheTextEdge() throws {
        func width(_ settings: [String: String]) throws -> CGFloat { try CGFloat(picture(tabs(.scroll).fixedSize(), theme: theme.overriding("tabs", settings)).width) }
        let pad = theme.space.lg
        #expect(try width(["edge": "label"]) == width([:]) - 2 * pad)
        #expect(try width(["edge": "label", "indicator": "none", "gap": "md"]) == width(["gap": "none"]) - 2 * pad + theme.space.md)
        #expect(try width(["edge": "label", "indicator": "pill"]) == width(["indicator": "pill"]))
        #expect(try height(tabs(), "tabs", ["edge": "label"]) == theme.size.touch)
        #expect(try !differ(picture(tabs(), width: 300, theme: theme), picture(tabs(), width: 300, theme: theme.overriding("tabs", ["edge": "label"]))), "not where they fill the width")
    }

    @Test func aPillHasItsOwnFillAndCorners() throws {
        let pill = ["indicator": "pill"], theme = reds([.bgSubtle], "tabs", pill)
        #expect(try red(picture(tabs(), width: 300, theme: theme)).isNull)
        #expect(try !red(picture(tabs(), width: 300, theme: theme.overriding("tabs", ["pillFill": "subtle"]))).isNull)
        #expect(try red(picture(tabs(), width: 300, theme: theme.overriding("tabs", ["pillFill": "subtle", "selectedColor": "accent"]))).isNull)
        #expect(try differ(picture(tabs(), width: 300, theme: theme), picture(tabs(), width: 300, theme: theme.overriding("tabs", ["pillRadius": "sm"]))))
    }

    @Test func withoutAnIndicatorOnlyTheColourTells() throws {
        #expect(try line(["indicator": "none"]).isNull)
        #expect(try !red(picture(tabs(), width: 300, theme: reds([.text], "tabs", ["indicator": "none"]))).isNull)
    }
}
