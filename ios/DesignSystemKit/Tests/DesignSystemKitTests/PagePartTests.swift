import SwiftUI
import Testing
@testable import DesignSystemKit

/// Page Section, the band of a Section Header, and Clamped Content.
@MainActor
struct PagePartTests {
    /// Its sunken surface lets nothing through, so a role in red is red on the page.
    private let theme = DSTheme(style: DSLibrary.shared.style("hex") ?? DSLibrary.shared.defaultStyle)

    /// A page with a margin of 20.
    private func page(_ part: some View, _ theme: DSTheme? = nil) throws -> CGImage {
        try picture(part.padding(.horizontal, 20).environment(\.dsScreenMargin, 20), width: 200, theme: theme ?? self.theme)
    }

    private func reds(_ role: DSColorRole) -> DSTheme { theme.with(colors: theme.colors.replacing([role: .red]), wash: nil) }

    // MARK: Page Section

    @Test func aSectionReachesTheEdgesAndItsContentDoesNot() throws {
        let theme = try DSTheme(style: openCodeWithItsLines()).overriding("pageSection", ["padY": "xl"]), pad = theme.space.xl
        let section = DSPageSection { Color.red.frame(height: 10) }
        #expect(try red(page(section, theme)) == CGRect(x: 20, y: pad, width: 160, height: 10))
        #expect(try page(section, theme).height == Int(10 + 2 * pad))
        // As on the page itself.
        #expect(try red(page(DSPageSection { DSEdgeToEdge { Color.red.frame(height: 10) } }, theme)).width == 200)
        let header = DSPageSection(header: DSSectionHeader("Harbour")) { Color.red.frame(height: 10) }
        let title = try page(DSSectionHeader("Harbour"), theme).height
        #expect(try red(page(header, theme)).minY == pad + CGFloat(title) + theme.space.sm)
    }

    @Test(arguments: [(DSPageSectionGround.sunken, DSColorRole.surfaceSunken), (.surface, .surface), (.subtle, .bgSubtle), (.raised, .surfaceRaised)])
    func eachGroundHasItsColour(ground: DSPageSectionGround, role: DSColorRole) throws {
        #expect(try red(page(DSPageSection(ground: ground) { Color.clear.frame(height: 10) }, reds(role))).width == 200)
    }

    @Test(arguments: [("padY", "none", "xl"), ("radius", "none", "lg"), ("stroke", "none", "thick")])
    func everySettingOfASectionDraws(key: String, one: String, two: String) throws {
        let pictures = try [one, two].map { try page(DSPageSection { Color.clear.frame(height: 40) }, theme.overriding("pageSection", [key: $0])) }
        #expect(try differ(pictures[0], pictures[1]))
        let styled = try DSTheme(style: testStyle(["looks": ["pageSection": ["tight": [key: two]]], "components": ["pageSection": [key: one]]]))
        #expect(try differ(page(DSPageSection(look: .tight) { Color.clear.frame(height: 40) }, styled), page(DSPageSection { Color.clear.frame(height: 40) }, styled)))
    }

    // MARK: Band

    @Test func aBandRunsToTheEdgesAndItsWordsStay() throws {
        let sunken = reds(.surfaceSunken), band = sunken.overriding("sectionHeader", ["band": "sunken", "rule": "none"])
        #expect(try red(page(DSSectionHeader("Harbour"), sunken)).isNull)
        let place = try red(page(DSSectionHeader("Harbour"), band))
        #expect(place.minX == 0 && place.width == 200)
        #expect(try page(DSSectionHeader("Harbour"), band).height == page(DSSectionHeader("Harbour"), sunken).height + Int(2 * (theme.space.sm - theme.space.xs)))
        // Words that are red now, and not the band.
        func words(_ band: String) throws -> CGRect {
            try red(page(DSSectionHeader("Harbour"), reds(.textMuted).overriding("sectionHeader", ["band": band, "color": "textMuted", "text": "heading"])))
        }
        #expect(try words("sunken").minX == words("none").minX && !words("none").isNull)
        // Elsewhere it fills what it stands in.
        #expect(try red(picture(DSSectionHeader("Harbour"), width: 120, theme: band)).width == 120)
    }

    // MARK: Clamped Content

    private func clamped(_ content: CGFloat, height: DSClampedContentHeight = .short, less: String? = nil, isOpen: Bool = false) throws -> CGImage {
        try picture(
            DSClampedContent(height: height, moreLabel: "More", lessLabel: less, isExpanded: .constant(isOpen)) { Color.red.frame(height: content) },
            width: 200, theme: theme.overriding("clampedContent", ["cut": "plain"])
        )
    }

    @Test func contentThatIsALittleTallerShowsWhole() throws {
        let touch = theme.size.touch, button = theme.space.xs + theme.component("button").size("heightCompact")
        #expect(try clamped(20).height == 20)
        #expect(try clamped(touch * 2.5).height == Int(touch * 2.5))
        #expect(try clamped(touch * 2.5 + 2).height == Int(touch * 2 + button))
        #expect(try clamped(1000, height: .regular).height == Int(touch * 4 + button))
        #expect(try clamped(1000, height: .tall).height == Int(touch * 8 + button))
        #expect(try red(clamped(1000)).height == touch * 2, "nothing shows under the cut")
    }

    @Test func itOpensAndItsButtonGoesWithoutALabel() throws {
        let button = Int(theme.space.xs + theme.component("button").size("heightCompact"))
        #expect(try clamped(1000, isOpen: true).height == 1000)
        #expect(try clamped(1000, less: "Less", isOpen: true).height == 1000 + button)
        #expect(try red(clamped(1000, isOpen: true)).height == 1000)
    }

    @Test func aPlainCutEndsWithAWholeLine() {
        #expect(DSClamp.end(of: [24, 48, 72, 96], most: 88) == 72)
        #expect(DSClamp.end(of: [24, 48, 88], most: 88) == 88)
        #expect(DSClamp.end(of: [120], most: 88) == 88 && DSClamp.end(of: [], most: 88) == 88)
    }

    @Test(arguments: [("cut", "fade", "plain"), ("align", "start", "center")])
    func everySettingOfAClampDraws(key: String, one: String, two: String) throws {
        let pictures = try [one, two].map {
            try picture(DSClampedContent(moreLabel: "More") { Color.red.frame(height: 400) }, width: 200, theme: theme.overriding("clampedContent", [key: $0]))
        }
        #expect(try differ(pictures[0], pictures[1]))
    }
}
