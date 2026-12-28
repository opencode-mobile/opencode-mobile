import SwiftUI
import Testing
@testable import DesignSystemKit

/// Media Header, and the subtitle and the second rule of a Top Bar.
@MainActor
struct MediaHeaderTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func header(
        _ title: String? = "Walks", avatar: DSAvatar? = nil, height: DSMediaHeaderHeight = .regular, place: DSMediaHeaderTitlePlace = .over,
        look: DSMediaHeaderLook? = nil, isScrolled: Bool = false
    ) -> some View {
        DSMediaHeader(
            title, subtitle: "Twelve routes", avatar: avatar, height: height, titlePlace: place, leading: .back, leadingLabel: "Back",
            actions: [DSBarAction(.share, label: "Share") {}], look: look, isScrolled: isScrolled
        ) { Color.blue }
    }

    @Test func eachHeightFollowsTheWidth() {
        func length(_ height: DSMediaHeaderHeight, _ width: CGFloat, window: CGFloat = 0, isWide: Bool = false) -> CGFloat {
            DSMediaFrame(height: height, window: window, isWide: isWide).length(width)
        }
        #expect(length(.regular, 380) == 380 && length(.regular, 500) == 400)
        #expect(length(.short, 400) == 224 && length(.tall, 400) == 500)
        #expect(length(.tall, 400, window: 700) == 420 && length(.regular, 380, window: 500) == 300)
        #expect(DSMediaHeaderHeight.allCases.allSatisfy { length($0, 900, window: 1000, isWide: true) == 320 })
    }

    @Test func itReachesTheEdgesOfThePage() throws {
        let page = header(nil).environment(\.dsScreenMargin, 20).padding(.horizontal, 20)
        #expect(try picture(page, width: 300).height == 300)
        let part = DSMediaHeader { Color.red }.environment(\.dsScreenMargin, 20).padding(.horizontal, 20)
        #expect(try red(picture(part, width: 300)) == CGRect(x: 0, y: 0, width: 300, height: 300))
        // An Image fills it, whatever its own ratio is.
        let image = DSMediaHeader(height: .short) { DSImage(.failed, ratio: .tall) }
        #expect(try picture(image, width: 300).height == 168)
    }

    @Test func aTitleUnderItIsOnThePage() throws {
        #expect(try picture(header(), width: 300).height == 300)
        #expect(try picture(header(place: .under), width: 300).height > 300)
        let long = "The long way round the lighthouse and home by the old canal with a stop at the mill"
        #expect(try picture(header(long, height: .short), width: 300).height > 168, "too many words move out")
        // Half of the avatar is over the picture.
        let plain = try picture(header(place: .under), width: 300).height, marked = try picture(header(avatar: DSAvatar("WS", size: .large), place: .under), width: 300).height
        #expect(CGFloat(marked - plain) == theme.size.controlLg / 2 + theme.space.sm - theme.space.lg)
    }

    @Test(arguments: [("titleText", "body", "title"), ("subtitleText", "caption", "heading"), ("pageRadius", "none", "xl"), ("titleAlign", "start", "center"),
                      ("subtitlePlace", "below", "above"), ("foot", "edge", "page")])
    func everySettingDraws(key: String, one: String, two: String) throws {
        let pictures = try [one, two].map { try picture(header(), width: 300, theme: theme.overriding("mediaHeader", [key: $0])) }
        #expect(try differ(pictures[0], pictures[1]))
        let styled = try DSTheme(style: testStyle(["looks": ["mediaHeader": ["small": [key: two]]], "components": ["mediaHeader": [key: one]]]))
        #expect(try differ(picture(header(look: .small), width: 300, theme: styled), picture(header(), width: 300, theme: styled)))
    }

    @Test func theBarHasItsFillOnceScrolled() throws {
        let reds = theme.with(colors: theme.colors.replacing([.bg: .red]), wash: nil).overriding("topBar", ["fill": "bg"])
        #expect(try red(picture(header(isScrolled: true), width: 300, theme: reds)).minY == 0)
        #expect(try red(picture(header(), width: 300, theme: reds)).isNull)
    }

    @Test func noShadeIsLeftWhenTheWordsHaveMovedOut() throws {
        // A shade over red is not red any more.
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle).with(colors: theme.colors.replacing([.bg: .red]), wash: nil)
        let words = Array(repeating: "The long way round the lighthouse", count: 8).joined(separator: " ")
        let image = try picture(DSMediaHeader(words, height: .short) { Color.blue }.background(Color.red), width: 300, theme: theme)
        #expect(image.height > 168 + 100)
        #expect(try red(image).minY == 168)
    }

    @Test func thePictureRunsOutIntoThePage() throws {
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle).with(colors: theme.colors.replacing([.bg: .red]), wash: nil).overriding("mediaHeader", ["foot": "page"])
        let page = DSMediaHeader(height: .short) { Color.blue }
        // Only the end of it is the page's colour, and a round edge takes its place.
        let end = try red(picture(page, width: 300, theme: theme))
        #expect(end.maxY == 168 && end.minY > 168 - theme.space.xxl && end.width == 300)
        let round = theme.overriding("mediaHeader", ["pageRadius": "lg"])
        #expect(try !differ(picture(page, width: 300, theme: round), picture(page, width: 300, theme: round.overriding("mediaHeader", ["foot": "edge"]))))
    }

    // MARK: Top Bar

    private func bar(_ settings: [String: String], size: DSTopBar.Size = .regular) throws -> CGImage {
        try picture(DSTopBar("Harbour", subtitle: "Playing next", size: size, isScrolled: size == .regular), width: 300, theme: theme.overriding("topBar", settings))
    }

    @Test func theSubtitleStandsAboveTheRegularTitle() throws {
        #expect(try differ(bar(["subtitlePlace": "above"]), bar([:])))
        #expect(try bar(["subtitlePlace": "above"]).height == bar([:]).height)
        #expect(try !differ(bar(["subtitlePlace": "above"], size: .large), bar([:], size: .large)))
        #expect(try differ(bar(["subtitleText": "label"]), bar([:])))
        #expect(try differ(bar(["subtitleText": "label"], size: .large), bar([:], size: .large)))
    }

    @Test func theRuleIsDrawnAboveToo() throws {
        let thick = theme.stroke.thick
        #expect(try bar(["rule": "thick", "ruleAbove": "true"]).height == bar(["rule": "thick"]).height + Int(thick))
        #expect(try !differ(bar(["rule": "none", "ruleAbove": "true"]), bar(["rule": "none"])))
    }
}
