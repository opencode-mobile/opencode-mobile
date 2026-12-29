import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Tabs that share the width scroll as soon as one word does not fit its share.
@MainActor
struct TabsFillTests {
    private static let words = ["Diary", "Maps of the coast", "Songs", "Notes"]

    /// The row in a window, and the scroll view it has while it scrolls.
    private func scroll(_ words: [String], width: CGFloat, chosen: String, edge: String = "item") async throws -> (host: NSView, scroll: NSScrollView?) {
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle).overriding("tabs", ["indicator": "underline", "edge": edge])
        let tabs = DSTabs(words.map { DSTabsItem(id: $0, label: $0) }, selection: .constant(chosen), width: .fill)
        let host = NSHostingView(rootView: tabs.frame(width: width).drawnStill(in: theme))
        let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: width, height: 80), styleMask: .borderless, backing: .buffered, defer: false)
        window.contentView = host
        for _ in 0 ..< 20 { host.layoutSubtreeIfNeeded(); await Task.yield() }
        func find(_ view: NSView) -> NSScrollView? { view as? NSScrollView ?? view.subviews.lazy.compactMap(find).first }
        return (window.contentView ?? host, find(host))
    }

    @Test func aWordIsNeverCut() async throws {
        #expect(try await scroll(Self.words, width: 700, chosen: "Diary").scroll == nil, "every word fits its share")
        // All four words fit on the line, but the second one not in a quarter of it.
        let narrow = try await scroll(Self.words, width: 360, chosen: "Diary").scroll
        #expect(narrow != nil)
        #expect(try await scroll(["Diary", "Maps", "Songs", "Notes"], width: 360, chosen: "Diary").scroll == nil)
    }

    @Test func theChosenOneIsInView() async throws {
        let first = try #require(try await scroll(Self.words, width: 200, chosen: "Diary").scroll)
        #expect(first.contentView.bounds.minX == 0)
        let last = try #require(try await scroll(Self.words, width: 200, chosen: "Notes").scroll)
        #expect(last.contentView.bounds.minX > 0)
    }

    @Test func theEndsKeepTheRoomOfAnItem() async throws {
        let item = try #require(try await scroll(Self.words, width: 200, chosen: "Diary").scroll?.documentView?.frame.width)
        let label = try #require(try await scroll(Self.words, width: 200, chosen: "Diary", edge: "label").scroll?.documentView?.frame.width)
        #expect(item == label)
    }

    /// The scroll view a view has in a window.
    private func scroll(in view: some View, width: CGFloat) async throws -> NSScrollView? {
        let host = NSHostingView(rootView: view.frame(width: width))
        let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: width, height: 80), styleMask: .borderless, backing: .buffered, defer: false)
        window.isReleasedWhenClosed = false
        window.contentView = host
        for _ in 0 ..< 20 { host.layoutSubtreeIfNeeded(); await Task.yield() }
        func find(_ view: NSView) -> NSScrollView? { view as? NSScrollView ?? view.subviews.lazy.compactMap(find).first }
        return find(host)
    }

    /// In an Edge to Edge the first words start on the page's text edge and the last ones end on it, also when they are chosen.
    @Test(arguments: [DSTabs<String>.Width.scroll, .fill], ["item", "label"]) func theLastOneEndsOnTheTextEdge(width: DSTabs<String>.Width, edge: String) async throws {
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle).overriding("tabs", ["indicator": "underline", "edge": edge])
        let tabs = DSTabs(Self.words.map { DSTabsItem(id: $0, label: $0) }, selection: .constant("Notes"), width: width)
        let row = try #require(try await scroll(in: tabs.environment(\.dsBleed, 20).drawnStill(in: theme), width: 200))
        #expect(try abs(row.contentView.bounds.maxX - #require(row.documentView).frame.maxX) < 1, "the margin after it is in view")
    }
}
