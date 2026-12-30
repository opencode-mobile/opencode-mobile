import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// A Bottom Fade in the page of a Screen Scaffold, the words round a Link, and a screen's own button in a Top Bar.
@MainActor
struct PageFadeTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func reds(_ roles: DSColorRole...) -> DSTheme {
        theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: roles.map { ($0, Color.red) })), wash: nil)
    }

    /// What a window shows of a page, 300 by 400: a drawing leaves out what scrolls.
    private func shown(_ page: some View, _ theme: DSTheme) throws -> CGRect {
        let host = NSHostingView(rootView: page.frame(width: 300, height: 400).drawnStill(in: theme))
        host.frame = CGRect(x: 0, y: 0, width: 300, height: 400)
        let window = NSWindow(contentRect: host.frame, styleMask: .borderless, backing: .buffered, defer: false)
        window.contentView = host
        for _ in 0 ..< 3 {
            host.layoutSubtreeIfNeeded()
            RunLoop.main.run(until: Date(timeIntervalSinceNow: 0.02))
        }
        let image = try #require(host.bitmapImageRepForCachingDisplay(in: host.bounds))
        host.cacheDisplay(in: host.bounds, to: image)
        let scale = CGFloat(image.pixelsWide) / 300, place = try red(#require(image.cgImage))
        return place.isNull ? place : place.applying(CGAffineTransform(scaleX: 1 / scale, y: 1 / scale))
    }

    // MARK: Bottom Fade

    @Test func aFadeInALongPageStandsAtTheFootOfTheScreen() throws {
        let theme = reds(.bg), height = theme.component("bottomFade").space("height")
        func page(_ hasFade: Bool) -> some View {
            DSScreenScaffold {
                ZStack(alignment: .bottom) {
                    Color.blue.frame(height: 2000)
                    if hasFade { DSBottomFade() }
                }
                .padding(.horizontal, -100)
            }
        }
        // The page is red round the blue, which starts under its top space.
        let top = try shown(page(false), theme)
        #expect(top.maxY < 100, "\(top)")
        let faded = try shown(page(true), theme)
        #expect(faded.maxY == 400 && height > 0, "\(faded)")
    }

    @Test func aFadeOutsideAPageIsDrawnWhereItStands() throws {
        let image = try picture(Color.blue.frame(height: 200).overlay(alignment: .bottom) { DSBottomFade() }, width: 100, theme: reds(.bg))
        #expect(try red(image).maxY == 200)
    }

    // MARK: Link

    @Test func theToneOfASentenceColoursTheWordsAndNotTheLink() throws {
        func words(_ tone: DSText.Tone, _ theme: DSTheme) throws -> CGRect {
            try red(picture(DSLink("harbour", placement: .inline, before: "To the ", after: " now", sentenceTone: tone) {}, theme: theme))
        }
        let muted = reds(.textMuted), all = try picture(DSLink("harbour", placement: .inline, before: "To the ", after: " now") {}, theme: theme).width
        #expect(try words(.default, muted).isNull)
        let place = try words(.muted, muted)
        #expect(place.minX < 4 && place.maxX > CGFloat(all) - 4, "the words on both sides: \(place)")
        // The link in the middle keeps its colour: with it red as well, more is red.
        let link = try words(.muted, reds(.accentText, .link))
        #expect(link.minX > 20 && link.maxX < CGFloat(all) - 20, "only the link: \(link)")
    }

    // MARK: Top Bar

    @Test func aButtonInTheLeadingPlaceIsDrawnLikeTheBarsOwn() throws {
        let theme = reds(.text).overriding("topBar", ["actionGlyph": "iconMd"])
        func place(_ bar: DSTopBar) throws -> CGRect { try red(picture(bar.padding(.horizontal, 20), width: 300, theme: theme)) }
        let own = try place(DSTopBar(leadingContent: { DSIconButton(.close, accessibilityLabel: "Close", emphasis: .tertiary, size: .compact) {} }))
        #expect(try own == place(DSTopBar(leading: .close, leadingLabel: "Close")) && !own.isNull, "\(own)")
    }
}
