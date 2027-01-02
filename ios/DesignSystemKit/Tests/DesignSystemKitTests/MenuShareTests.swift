#if os(macOS)
    import AppKit
    import SwiftUI
    import Testing
    @testable import DesignSystemKit

    /// `menu.tallestShare` and `menu.endInset`: how tall a menu gets before it scrolls.
    @MainActor
    struct MenuShareTests {
        private static let window = CGSize(width: 400, height: 800)

        private final class Seen { var frame = CGRect.zero }

        /// OpenCode's menu with `between` in the place of what the style itself says of a menu's height.
        private func theme(_ between: [String: Any] = [:]) throws -> DSTheme {
            let unsaid: [String: Any] = ["tallestShare": NSNull(), "endInset": NSNull()]
            return try DSTheme(style: openCodeOver(["between": ["menu": unsaid.merging(between) { $1 }]]))
        }

        private func button(_ y: CGFloat) -> CGRect { CGRect(x: 40, y: y, width: 120, height: 40) }

        /// Where a menu of `count` items is, for a button of 40 points at `y`.
        private func frame(_ theme: DSTheme, _ y: CGFloat, count: Int = 40, width: Bool = false, bars: CGFloat = 0) throws -> CGRect {
            try frame(DSMenu.layout(theme, anchor: button(y), window: Self.window.height + bars, matchesAnchorWidth: width), theme, count: count)
        }

        private func frame(_ layout: AnyLayout, _ theme: DSTheme, count: Int) throws -> CGRect {
            let seen = Seen(), items = (0 ..< count).map { DSMenu.Item.plain("Stop \($0)") {} }
            let view = layout {
                DSMenu([items], onDismiss: {}).background {
                    GeometryReader { place in
                        let _ = seen.frame = place.frame(in: .global)
                        Color.clear
                    }
                }
            }
            let host = NSHostingView(rootView: view.frame(width: Self.window.width, height: Self.window.height).ignoresSafeArea().drawnStill(in: theme))
            host.frame = CGRect(origin: .zero, size: Self.window)
            host.layoutSubtreeIfNeeded()
            return try #require(seen.frame.height > 0 ? seen.frame : nil)
        }

        @Test func aStyleThatSaysNothingKeepsSixTenths() throws {
            let theme = try theme(), menu = theme.component("menu")
            // The style these tests start from, or a value of OpenCode's own would answer for a style without one.
            #expect(menu.between("tallestShare") == nil && menu.between("endInset") == nil && menu.option("tallest") == "share")
            #expect(DSMenuLimit(theme, window: 800) == nil)
            #expect(try frame(theme, 40).height == 480)
            // As before, over its own button where no side has that much.
            #expect(try frame(theme, 380).intersects(button(380)))
        }

        /// The style as it ships: four fifths of the whole window, and 4 from its edge.
        @Test func openCodesMenuTakesFourFifths() throws {
            let theme = try DSTheme(style: openCodeOver([:]))
            #expect(DSMenuLimit(theme, window: 800) == DSMenuLimit(try self.theme(["tallestShare": 0.8, "endInset": 4]), window: 800))
            #expect(try frame(theme, 40).height == 640)
            #expect(try frame(theme, 20, bars: 96).height == 896 * 0.8)
            #expect(try frame(theme, 300).maxY == 796, "below its button, where it has less room than that")
        }

        @Test func theShareIsTheStyles() throws {
            #expect(try frame(theme(["tallestShare": 0.8]), 40).height == 640)
            #expect(try frame(theme(["tallestShare": 0.5]), 40).height == 400)
            let short = try frame(theme(), 40, count: 3)
            #expect(try frame(theme(["tallestShare": 0.8]), 40, count: 3) == short, "a short menu is as tall as its items")
        }

        /// The menu stands between the system's bars, here of 96 points together.
        @Test func aShareIsOfTheWholeWindowAndTheUsualOneOfWhatTheBarsLeave() throws {
            #expect(try frame(theme(["tallestShare": 0.5]), 20, bars: 96).height == 448)
            #expect(try frame(theme(["tallestShare": 0.6]), 20, bars: 96).height == 896 * 0.6)
            #expect(try frame(theme(), 20, bars: 96).height == 480)
            // Its side has less than nine tenths of the window.
            #expect(try frame(theme(["tallestShare": 0.9, "endInset": 10]), 20, bars: 96).height == 800 - 60 - theme().space.xs - 10)
        }

        /// Everywhere on the screen, and the menu keeps the inset from the edge it grows towards.
        @Test(arguments: [0, 4, 24] as [CGFloat]) func itStopsAtItsSideAndNeverCoversItsButton(inset: CGFloat) throws {
            let theme = try theme(["tallestShare": 0.8, "endInset": inset]), gap = theme.space.xs
            for y in stride(from: CGFloat(20), through: 740, by: 60) {
                let frame = try frame(theme, y), above = y - gap - inset, below = 800 - (y + 40) - gap - inset
                #expect(!frame.intersects(button(y)), "\(y): \(frame)")
                #expect(abs(frame.height - min(640, max(above, below))) < 0.01, "\(y): \(frame)")
                #expect(frame.minY >= inset - 0.01 && frame.maxY <= 800 - inset + 0.01, "\(y): \(frame)")
            }
        }

        @Test func nearTheBottomItOpensAbove() throws {
            let theme = try theme(["tallestShare": 0.8]), long = try frame(theme, 740), short = try frame(theme, 740, count: 3)
            #expect(long.height == 640 && long.maxY == 740 - theme.space.xs)
            #expect(short.maxY == 740 - theme.space.xs)
            #expect(try frame(theme, 400, count: 3).minY == 440 + theme.space.xs, "below where it fits")
        }

        /// The items of a menu that is cut are still all there.
        @Test func whatDoesNotFitScrolls() async throws {
            let theme = try theme(["tallestShare": 0.8]), items = (0 ..< 40).map { DSMenu.Item.plain("Stop \($0)") {} }, layout = DSMenu.layout(theme, anchor: button(40), window: Self.window.height)
            let host = NSHostingView(rootView: layout { DSMenu([items], onDismiss: {}) }.frame(width: 400, height: 800).drawnStill(in: theme))
            let window = NSWindow(contentRect: CGRect(origin: .zero, size: Self.window), styleMask: .borderless, backing: .buffered, defer: false)
            window.isReleasedWhenClosed = false
            window.contentView = host
            defer { window.close() }
            func scrolls(_ view: NSView) -> [NSScrollView] { (view as? NSScrollView).map { [$0] } ?? view.subviews.flatMap(scrolls) }
            // The items get their size a turn after the menu.
            var scroll: NSScrollView?
            for _ in 0 ..< 1000 {
                host.layoutSubtreeIfNeeded()
                scroll = scrolls(host).first
                if let scroll, (scroll.documentView?.frame.height ?? 0) > 0 { break }
                try await Task.sleep(for: .milliseconds(10))
            }
            let found = try #require(scroll), content = try #require(found.documentView)
            #expect(found.frame.height <= 640 && content.frame.height > 1000, "\(found.frame) \(content.frame)")
        }

        @Test func aMenuAsWideAsItsButtonStaysSo() throws {
            #expect(try frame(theme(["tallestShare": 0.8]), 40, width: true).width == frame(theme(), 40, width: true).width)
        }

        /// It takes all its side without a share, and that of Menu with one.
        @Test func aContextMenuHasTheShareOfMenu() throws {
            func height(_ theme: DSTheme) throws -> CGFloat {
                let placement = DSAnchoredPlacement(edge: .bottom, alignment: .start, gap: theme.space.xs, margin: theme.space.xs, isRightToLeft: false)
                return try frame(AnyLayout(DSAnchoredRoomLayout(placement: placement, anchor: button(20), limit: DSMenuLimit(theme, window: Self.window.height))), theme, count: 40).height
            }
            #expect(try height(theme()) == 732)
            #expect(try height(theme(["tallestShare": 0.8])) == 640)
        }
    }
#endif
