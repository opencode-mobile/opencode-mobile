import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// "What is chosen stays in view": Tabs and Chips that scroll, when their width changes.
@MainActor
struct ChosenInViewTests {
    enum Row: CaseIterable { case tabs, chips, manyChips }

    private static let words = ["Quiet", "Near water", "Garden", "Workshop", "Late", "Under trees"]

    @MainActor private final class Page {
        let row: Row
        let host: NSHostingView<AnyView>
        let window: NSWindow

        init(_ row: Row, width: CGFloat) async {
            self.row = row
            host = NSHostingView(rootView: Self.view(row, width))
            window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 600, height: 80), styleMask: .borderless, backing: .buffered, defer: false)
            window.isReleasedWhenClosed = false
            window.contentView = host
            await settle()
        }

        private static func view(_ row: Row, _ width: CGFloat) -> AnyView {
            let view = switch row {
            case .tabs: AnyView(DSTabs(words.map { DSTabsItem(id: $0, label: $0) }, selection: .constant("Garden")))
            case .chips: AnyView(DSChips(words.map { DSInputOption($0) }, selection: .constant(String?.some("Garden")), accessibilityLabel: "Filters"))
            case .manyChips: AnyView(DSChips(words.map { DSInputOption($0) }, selection: .constant(Set(["Garden", "Under trees"])), accessibilityLabel: "Filters"))
            }
            return AnyView(view.frame(width: width).drawnStill(in: DSTheme(style: DSLibrary.shared.defaultStyle)))
        }

        func settle() async { for _ in 0 ..< 30 { host.layoutSubtreeIfNeeded(); await Task.yield() } }

        func resize(_ width: CGFloat) async {
            host.rootView = Self.view(row, width)
            await settle()
        }

        var scroll: NSScrollView {
            get throws {
                func find(_ view: NSView) -> NSScrollView? { view as? NSScrollView ?? view.subviews.lazy.compactMap(find).first }
                return try #require(find(host))
            }
        }

        func offset() throws -> CGFloat { try scroll.contentView.bounds.minX }

        func scroll(to x: CGFloat) async throws {
            let scroll = try scroll
            scroll.contentView.scroll(to: CGPoint(x: x, y: 0))
            scroll.reflectScrolledClipView(scroll.contentView)
            await settle()
        }
    }

    @Test(arguments: Row.allCases) func itComesBackIntoView(_ row: Row) async throws {
        let page = await Page(row, width: 340)
        #expect(try page.offset() == 0, "it was in view")
        await page.resize(170)
        #expect(try page.offset() > 20)
        // By the least that shows it: not as far as the last one, which is chosen too but was not in view.
        #expect(try page.offset() < page.scroll.documentView!.frame.width - 170 - 40)
    }

    @Test(arguments: Row.allCases) func itStaysAwayWhenAPersonScrolledAway(_ row: Row) async throws {
        let page = await Page(row, width: 170)
        let end = try page.scroll.documentView!.frame.width - page.scroll.contentView.bounds.width
        // The last one of `manyChips` is chosen as well: just before the end it is cut, and Garden is gone.
        let place = row == .manyChips ? end - 30 : end
        try await page.scroll(to: place)
        await page.resize(180)
        let now = try page.offset()
        #expect(abs(now - place) <= 11, "\(now) of \(place)")
    }
}
