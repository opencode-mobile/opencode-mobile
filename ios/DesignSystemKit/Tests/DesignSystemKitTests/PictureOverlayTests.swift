import SwiftUI
import Testing
@testable import DesignSystemKit

/// Picture Overlay, the dots over a Carousel, and what stands over a picture or a page.
@MainActor
struct PictureOverlayTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    /// A picture without anything red in it.
    private var hills: some View { Color.blue.frame(height: 200) }
    private var mark: some View { Color.red.frame(width: 20, height: 10) }

    private func overlay(_ view: some View, _ theme: DSTheme? = nil) throws -> CGImage { try picture(view, width: 200, theme: theme ?? self.theme) }

    // MARK: Places

    @Test func aCornerIsPadFromItsEdges() throws {
        let theme = theme.overriding("pictureOverlay", ["pad": "lg"]), pad = theme.space.lg
        #expect(try red(overlay(DSPictureOverlay { hills } topStart: { mark }, theme)) == CGRect(x: pad, y: pad, width: 20, height: 10))
        #expect(try red(overlay(DSPictureOverlay { hills } topEnd: { mark }, theme)) == CGRect(x: 180 - pad, y: pad, width: 20, height: 10))
        #expect(try red(overlay(DSPictureOverlay { hills } bottomStart: { mark }, theme)) == CGRect(x: pad, y: 190 - pad, width: 20, height: 10))
        #expect(try red(overlay(DSPictureOverlay { hills } bottomEnd: { mark }, theme)) == CGRect(x: 180 - pad, y: 190 - pad, width: 20, height: 10))
        let mirrored = DSPictureOverlay { hills } topStart: { mark }.environment(\.layoutDirection, .rightToLeft)
        #expect(try red(overlay(mirrored, theme)).minX == 180 - pad)
        let two = DSPictureOverlay { hills } topStart: { mark; mark }
        #expect(try red(overlay(two, theme)).width == 40 + theme.space.xs)
    }

    @Test func cornersThatWouldTouchKeepToTheirHalf() {
        #expect(DSPicturePlaces.cornerWidths(start: 40, end: 40, room: 200, gap: 8) == [200, 200])
        #expect(DSPicturePlaces.cornerWidths(start: 150, end: 60, room: 200, gap: 8) == [132, 60])
        #expect(DSPicturePlaces.cornerWidths(start: 150, end: 160, room: 200, gap: 8) == [96, 96])
        #expect(DSPicturePlaces.cornerWidths(start: 190, end: 0, room: 200, gap: 8) == [200, 200])
        #expect(DSPicturePlaces.cornerWidths(start: 40, end: 40, between: 60, room: 200, gap: 8) == [62, 62])
    }

    @Test func wordsMoveOutWhenTheyTakeTooMuch() {
        func places(_ words: CGFloat, own: CGFloat = 12, other: CGFloat = 0, atTop: Bool = false) -> DSPicturePlaces {
            DSPicturePlaces(height: 200, words: words, own: own, other: other, gap: 8, atTop: atTop)
        }
        #expect(!places(120).areUnder && places(121).areUnder)
        #expect(!places(100, own: 50, other: 50).areUnder && places(101, own: 50, other: 50).areUnder)
        #expect(places(40).words == 148 && places(40).shade == 60)
        #expect(places(40, atTop: true).words == 12)
    }

    @Test func wordsUnderThePictureMakeItTaller() throws {
        let long = "The long way round the lighthouse and home by the old canal, with a stop at the mill, another one at the bakery and a last one where the ferry used to land"
        #expect(try overlay(DSPictureOverlay(title: "The hut") { hills }).height == 200)
        #expect(try overlay(DSPictureOverlay(title: long) { hills }).height > 200)
        // In the page's own colours, which are dark words in light mode.
        let light = DSTheme(style: DSLibrary.shared.defaultStyle), muted = light.with(colors: light.colors.replacing([.textMuted: .red]), wash: nil)
        #expect(try red(overlay(DSPictureOverlay(title: long, caption: "Four hours") { hills }, muted)).minY > 200)
    }

    @Test func dotsStandOnTheWordsOrOnAPill() throws {
        func dots(_ title: String?) throws -> CGImage {
            try overlay(DSPictureOverlay(title: title, indicator: DSPageIndicator(count: 3, current: 2, accessibilityLabel: "")) { hills })
        }
        #expect(try differ(dots(nil), dots("The hut")))
        #expect(try dots(nil).height == 200)
    }

    // MARK: Drawing

    @Test(arguments: [("pad", "sm", "xl"), ("shade", "fade", "block"), ("titleText", "body", "title"), ("captionText", "caption", "body")])
    func everySettingDraws(key: String, one: String, two: String) throws {
        let pictures = try [one, two].map {
            try overlay(DSPictureOverlay(title: "The hut", caption: "Two hours") { hills }, theme.overriding("pictureOverlay", [key: $0]))
        }
        #expect(try differ(pictures[0], pictures[1]))
    }

    @Test func everyVariantDraws() throws {
        func draw(_ mode: DSPictureOverlayMode, _ place: DSPictureOverlayWordsPlace) throws -> CGImage {
            try overlay(DSPictureOverlay(mode: mode, wordsPlace: place, title: "The hut") { hills })
        }
        #expect(try differ(draw(.dark, .bottom), draw(.theme, .bottom)))
        #expect(try differ(draw(.dark, .bottom), draw(.dark, .top)))
        let dark = DSTheme(style: DSLibrary.shared.defaultStyle, dark: true)
        #expect(try !differ(
            overlay(DSPictureOverlay(mode: .dark, title: "The hut") { hills }, dark), overlay(DSPictureOverlay(mode: .theme, title: "The hut") { hills }, dark)
        ))
    }

    @Test func dotsOverACarouselTakeNoRoom() throws {
        func row(_ kind: DSCarouselKind, _ indicator: DSCarouselIndicator) throws -> CGImage {
            try overlay(DSCarousel(kind: kind, indicator: indicator, count: 3, accessibilityLabel: "Places") { _ in Color.blue.frame(height: 100) })
        }
        #expect(try row(.paged, .below).height > row(.paged, .over).height)
        #expect(try !differ(row(.peek, .below), row(.peek, .over)))
    }

    // MARK: Over a page or a picture

    @Test func nothingShowsThroughWhatLiesOverIt() throws {
        for style in DSLibrary.shared.styles {
            for isDark in [false, true] {
                let theme = DSTheme(style: style, dark: isDark)
                for fill in DSFill.allCases {
                    let box = DSBox(theme.fill(fill), radius: 0)
                    for over in [DSOver.page, .picture] {
                        let drawn = box.over(over, in: theme)
                        let opacity = drawn.fill.background?.resolve(in: EnvironmentValues()).opacity ?? 0
                        #expect(drawn.ground != nil || opacity == 1, "\(style.id) \(fill)")
                    }
                }
            }
        }
        var bare = DSBox(theme.fill(.ghost), radius: 0)
        bare.isBare = true
        #expect(bare.over(.page, in: theme).fill.background == nil && bare.over(.picture, in: theme).fill.background != nil)
        let glass = DSBox(theme.fill(.surface), radius: 0).glass(true, holds: .glyphs)
        #expect(glass.over(.page, in: theme).isGlass && glass.over(.page, in: theme).fill.background == nil)
    }

    @Test func aButtonOnAPictureHasTheLook() throws {
        let theme = try DSTheme(style: testStyle(["looks": ["iconButton": ["onPicture": ["secondaryFill": "inverse"]]]]))
        func button(_ look: DSIconButtonLook?) throws -> CGImage {
            try overlay(DSPictureOverlay { hills } topEnd: { DSIconButton(.heart, accessibilityLabel: "Save", look: look) {} }, theme)
        }
        #expect(try !differ(button(nil), button(.onPicture)))
        #expect(try differ(button(nil), button(.quiet)))
    }
}
