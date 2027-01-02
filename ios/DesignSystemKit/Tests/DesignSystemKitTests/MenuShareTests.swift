#if os(macOS)
    import AppKit
    import SwiftUI
    import Testing
    @testable import DesignSystemKit

    /// `menu.tallest`, `menu.tallestShare` and `menu.endInset`: how tall a menu gets before it scrolls.
    @MainActor
    struct MenuShareTests {
        private static let window = CGSize(width: 400, height: 800)

        private final class Seen { var frame = CGRect.zero }

        /// OpenCode's menu with `between` in the place of what the style itself says of a menu's height.
        private func theme(_ between: [String: Any] = [:], tallest: String = "share") throws -> DSTheme {
            let unsaid: [String: Any] = ["tallestShare": NSNull(), "endInset": NSNull()]
            return try DSTheme(style: openCodeOver(["between": ["menu": unsaid.merging(between) { $1 }]])).overriding("menu", ["tallest": tallest])
        }

        private func button(_ y: CGFloat) -> CGRect { CGRect(x: 40, y: y, width: 120, height: 40) }

        /// Where a menu of `count` items is, for a button of 40 points at `y`.
        private func frame(_ theme: DSTheme, _ y: CGFloat, count: Int = 40, width: Bool = false, bars: CGFloat = 0) throws -> CGRect {
            try frame(DSMenu.layout(theme, anchor: button(y), window: Self.window.height + bars, matchesAnchorWidth: width), theme, count: count)
        }

        private func frame(_ layout: DSAnchoredRoomLayout, _ theme: DSTheme, count: Int) throws -> CGRect {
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

        // MARK: The shared cases

        private struct File: Decodable { let defaults: Numbers, cases: [Case] }
        private struct Numbers: Decodable { let window, safeTop, safeBottom, top, bottom, gap, end, least: CGFloat, edge, tallest: String }
        private struct Case: Decodable {
            let name: String, want, y, height: CGFloat, side: String
            let window, safeTop, safeBottom, top, bottom, gap, end, least, share: CGFloat?, edge, tallest: String?, stays: Bool?
        }

        @Test func everyCaseHolds() throws {
            let file = try JSONDecoder().decode(File.self, from: DSLibrary.sample("menu")), usual = file.defaults
            // `noRoom: stay` is not drawn yet.
            let cases = file.cases.filter { $0.stays != true }
            #expect(cases.count >= 17 && CatalogPending.settings.contains("menu.noRoom") == (cases.count < file.cases.count))
            for one in cases {
                let window = one.window ?? usual.window, safeTop = one.safeTop ?? usual.safeTop, top = one.top ?? usual.top, gap = one.gap ?? usual.gap, least = one.least ?? usual.least
                var between: [String: Any] = ["endInset": one.end ?? usual.end]
                if let share = one.share { between["tallestShare"] = share }
                let limit = DSMenuLimit(try theme(between, tallest: one.tallest ?? usual.tallest), window: window)
                #expect(limit.endInset == one.end ?? usual.end, "\(one.name)")
                let placement = DSAnchoredPlacement(edge: one.edge ?? usual.edge == "above" ? .top : .bottom, alignment: .start, gap: gap, margin: 0, isRightToLeft: false)
                let frame = placement.frame(
                    of: CGSize(width: 200, height: min(one.want, limit.height)), anchor: CGRect(x: 40, y: top, width: 120, height: (one.bottom ?? usual.bottom) - top),
                    in: CGRect(x: 0, y: safeTop, width: 400, height: window - safeTop - (one.safeBottom ?? usual.safeBottom)), endInset: limit.endInset, least: least
                )
                #expect(abs(frame.minY - one.y) < 0.01 && abs(frame.height - one.height) < 0.01, "\(one.name): \(frame)")
                #expect((frame.minY < top) == (one.side == "above"), "\(one.name)")
            }
        }

        @Test func aStyleThatSaysNothingHasSixTenths() throws {
            let theme = try theme(), menu = theme.component("menu")
            // The style these tests start from, or a value of OpenCode's own would answer for a style without one.
            #expect(menu.between("tallestShare") == nil && menu.between("endInset") == nil && menu.option("tallest") == "share")
            #expect(DSMenuLimit(theme, window: 800) == DSMenuLimit(try self.theme(["tallestShare": 0.6, "endInset": theme.space.xs]), window: 800))
            #expect(try frame(theme, 40).height == 480)
            #expect(try !frame(theme, 380).intersects(button(380)))
            #expect(try frame(theme, 380).height == 800 - 420 - 2 * theme.space.xs, "no side has that much")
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

        /// With `room` the share does not count.
        @Test func aMenuMayHaveAllItsSide() throws {
            #expect(try frame(theme(tallest: "room"), 20).height == 732)
            #expect(try frame(theme(["tallestShare": 0.4, "endInset": 10], tallest: "room"), 20).height == 800 - 60 - theme().space.xs - 10)
            #expect(try frame(theme(tallest: "room"), 20, count: 3) == frame(theme(), 20, count: 3))
        }

        @Test func itAlwaysShowsOneItem() throws {
            let theme = try theme(), item = theme.component("menu").size("itemHeight")
            #expect(DSMenuLimit(theme, window: 800).least == item && item > 0)
            let low = CGRect(x: 40, y: 20, width: 120, height: 760), seen = try frame(DSMenu.layout(theme, anchor: low, window: 800), theme, count: 40)
            #expect(seen.height == item && !seen.intersects(low))
        }

        /// The menu stands between the system's bars, here of 96 points together.
        @Test func aShareIsOfTheWholeWindow() throws {
            #expect(try frame(theme(["tallestShare": 0.5]), 20, bars: 96).height == 448)
            #expect(try frame(theme(["tallestShare": 0.6]), 20, bars: 96).height == 896 * 0.6)
            #expect(try frame(theme(), 20, bars: 96).height == 896 * 0.6)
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

    }
#endif
