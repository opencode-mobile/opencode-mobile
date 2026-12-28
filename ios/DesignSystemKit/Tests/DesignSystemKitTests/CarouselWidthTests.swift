import SwiftUI
import Testing
@testable import DesignSystemKit

@MainActor
struct CarouselWidthTests {
    @Test func aWidthIsNeverMoreThanThePagesContent() {
        #expect(DSCarouselItemWidth.units(280).width(in: 272) == 272 && DSCarouselItemWidth.units(280).width(in: 288) == 280)
        #expect(DSCarouselItemWidth.share(0.5).width(in: 272) == 136 && DSCarouselItemWidth.share(1.2).width(in: 272) == 272)
    }

    /// 320 is an iPhone with Display Zoom and the narrowest part of a split iPad.
    @Test(arguments: [16, 24] as [CGFloat], [DSCarouselKind.peek, .paged])
    func anItemOf280FitsAWindowOf320(margin: CGFloat, kind: DSCarouselKind) async throws {
        var places: [Int: CGRect] = [:]
        let page = DSCarousel(kind: kind, itemWidth: .units(280), count: 3, accessibilityLabel: "Places") { index in
            Color.clear.frame(height: 40).onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { places[index] = $0 }
        }
        // As inside an Edge to Edge, which gives it the whole width.
        .environment(\.dsBleed, margin)
        .frame(width: 320, height: 120).environment(\.dsTheme, DSTheme(style: DSLibrary.shared.defaultStyle))
        let host = NSHostingView(rootView: page)
        let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 320, height: 120), styleMask: [], backing: .buffered, defer: false)
        window.contentView = host
        let content = 320 - margin * 2, width = kind == .paged ? content : min(280, content)
        for _ in 0 ..< 200 where places[0]?.width != width {
            host.layoutSubtreeIfNeeded()
            try await Task.sleep(for: .milliseconds(5))
        }
        let first = try #require(places[0])
        #expect(first.width == width)
        #expect(first.minX == margin && first.maxX <= 320 - margin, "at rest all of it is on the screen")
    }
}
