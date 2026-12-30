import AppKit
@testable import DesignSystemKit
import SwiftUI
import Testing

/// The item a Carousel stands at stays at the start of the row when the width changes, in both directions of reading.
@MainActor
struct CarouselPlaceTests {
    @Observable final class Place {
        var width: CGFloat = 360
        /// Where the row is said to stand: the Carousel goes there when its width changes.
        var current = 0
        var items: [Int: CGRect] = [:]
    }

    private struct Page: View {
        @Bindable var place: Place

        var body: some View {
            DSCarousel(kind: .peek, itemWidth: .share(0.6), count: 6, current: $place.current, accessibilityLabel: "Walks") { index in
                Color.red.frame(height: 40).onGeometryChange(for: CGRect.self) { $0.frame(in: .named("page")) } action: { place.items[index] = $0 }
            }
            .frame(width: place.width).coordinateSpace(.named("page"))
        }
    }

    @Test(arguments: [LayoutDirection.leftToRight, .rightToLeft]) func itStaysWhenTheWidthChanges(direction: LayoutDirection) async throws {
        let place = Place(), theme = DSTheme(style: DSLibrary.shared.defaultStyle)
        let host = NSHostingView(rootView: Page(place: place).environment(\.layoutDirection, direction).drawnStill(in: theme))
        let window = NSWindow(contentRect: CGRect(x: -4000, y: -4000, width: 400, height: 100), styleMask: .borderless, backing: .buffered, defer: false)
        window.isReleasedWhenClosed = false
        window.contentView = host
        window.orderFrontRegardless()
        defer { window.close() }
        /// Waits until it is so, for as long as the row may take to come to rest.
        func reaches(_ isSo: () -> Bool) async throws -> Bool {
            for _ in 0 ..< 300 {
                host.layoutSubtreeIfNeeded()
                if isSo() { return true }
                try await Task.sleep(for: .milliseconds(10))
            }
            return false
        }
        func stands(_ index: Int) -> Bool {
            guard let item = place.items[index] else { return false }
            return abs(direction == .rightToLeft ? place.width - item.maxX : item.minX) < 2
        }
        #expect(try await reaches { stands(0) })
        // For half a second after a change of size, also the first one, it holds on to the place it had then.
        try await Task.sleep(for: .milliseconds(700))
        place.current = 2
        place.width = 260
        #expect(try await reaches { (place.items[2]?.width ?? 360) < 200 && stands(2) }, "\(place.items)")
        #expect(place.current == 2)
    }
}
