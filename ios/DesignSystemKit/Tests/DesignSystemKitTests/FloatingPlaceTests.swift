import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// The floating places of a Screen Scaffold.
@MainActor
struct FloatingPlaceTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
    private var padX: CGFloat { theme.component("screenScaffold").space("padX") }
    private var lg: CGFloat { theme.space.lg }
    private var sm: CGFloat { theme.space.sm }

    private func mark(_ width: CGFloat = 40, _ height: CGFloat = 20) -> some View { Color.red.frame(width: width, height: height) }

    private func place(_ page: some View, _ theme: DSTheme? = nil) throws -> CGRect {
        try red(picture(page.frame(height: 400), width: 300, theme: theme ?? self.theme))
    }

    @Test func eachPlaceStandsWhereItSays() throws {
        #expect(try place(DSScreenScaffold { Color.clear } floatingStart: { mark() }) == CGRect(x: padX, y: 380 - lg, width: 40, height: 20))
        #expect(try place(DSScreenScaffold { Color.clear } floatingCenter: { mark() }) == CGRect(x: 130, y: 380 - lg, width: 40, height: 20))
        #expect(try place(DSScreenScaffold { Color.clear } floatingBar: { Color.red.frame(height: 20) }) == CGRect(x: padX, y: 380 - lg, width: 300 - 2 * padX, height: 20))
        #expect(try place(DSScreenScaffold { Color.clear } floatingTop: { Color.red.frame(height: 20) }) == CGRect(x: padX, y: sm, width: 300 - 2 * padX, height: 20))
        let mirrored = DSScreenScaffold { Color.clear } floatingStart: { mark() }.environment(\.layoutDirection, .rightToLeft)
        #expect(try place(mirrored).maxX == 300 - padX)
    }

    @Test func theCornersStandOnTheRowAndTheMiddleGoesAbove() throws {
        let corners = DSScreenScaffold { Color.clear } floating: { mark() } floatingBar: { Color.blue.frame(height: 30) }
        #expect(try place(corners) == CGRect(x: 260 - padX, y: 350 - lg - sm, width: 40, height: 20))
        let narrow = DSScreenScaffold { Color.clear } floating: { Color.blue.frame(width: 40, height: 24) } floatingCenter: { mark(60) }
        #expect(try place(narrow).minY == 380 - lg)
        let wide = DSScreenScaffold { Color.clear } floating: { Color.blue.frame(width: 40, height: 24) } floatingCenter: { mark(240) }
        #expect(try place(wide).maxY == 400 - lg - 24 - sm)
        #expect(!DSFloatingStack.centerGoesAbove(start: 0, center: 400, end: 0, room: 300, gap: 8))
        #expect(DSFloatingStack.centerGoesAbove(start: 0, center: 200, end: 50, room: 300, gap: 8))
    }

    @Test func aFieldTakesTheRestAndButtonsDropTheirLabels() throws {
        func row(_ width: CGFloat) throws -> CGFloat {
            try red(picture(DSFloatingRowLayout(gap: 8, leastField: 160) {
                Color.red.frame(height: 20)
                DSButton("Filter", emphasis: .secondary, size: .compact, leadingIcon: .filter) {}
            }.environment(\.dsBarGlyph, .medium), width: width)).width
        }
        let compact = theme.component("button").size("heightCompact"), wide = try row(400), narrow = try row(220)
        #expect(wide < 400 - 8 - compact - 10, "its label shows")
        #expect(abs(narrow - (220 - 8 - compact)) <= 1, "its glyph is left")
    }

    /// Buttons that grow with the text size do so as far as a field beside them keeps 160.
    @Test(arguments: [320, 300, 270, 400]) func buttonsGrowLessBesideANarrowField(width: CGFloat) async throws {
        @MainActor final class Place { var field = CGFloat.zero, button = CGSize.zero }
        let place = Place(), growth: CGFloat = 1.8
        let row = DSFloatingRow {
            DSIconButton(.plus, accessibilityLabel: "Add") {}.onGeometryChange(for: CGSize.self) { $0.size } action: { place.button = $0 }
            DSSearchField(text: .constant(""), placeholder: "Search", clearLabel: "Clear").onGeometryChange(for: CGFloat.self) { $0.size.width } action: { place.field = $0 }
            DSIconButton(.more, accessibilityLabel: "More") {}
        }
        let host = NSHostingView(rootView: row.environment(\.dsIconGrowth, growth).frame(width: width).drawnStill(in: theme))
        let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: width, height: 100), styleMask: .borderless, backing: .buffered, defer: false)
        window.isReleasedWhenClosed = false
        window.contentView = host
        for _ in 0 ..< 60 { host.layoutSubtreeIfNeeded(); await Task.yield() }
        let usual = theme.component("iconButton").size("size"), room = (width - 2 * sm - 160) / 2
        #expect(abs(place.button.width - min(usual * growth, max(usual, room))) <= 1, "\(place.button) in \(room)")
        #expect(place.field >= min(160, width - 2 * sm - 2 * usual) - 1, "\(place.field)")
    }

    @Test func anAttachedButtonTouchesTheSide() throws {
        let reds = theme.with(colors: theme.colors.replacing([.primary: .red, .accent: .red]), wash: nil).overriding("fab", ["material": "solid", "color": "primary"])
        func page(_ edge: DSScreenScaffoldFloatingEdge) -> some View {
            DSScreenScaffold(floatingEdge: edge) { Color.clear } floating: { DSFloatingActionButton(.plus, labelContent: "Add") {} }
        }
        #expect(try place(page(.inset), reds).maxX == 300 - padX)
        #expect(try place(page(.attached), reds).maxX == 300)
        #expect(try place(page(.attached), reds).width == place(page(.inset), reds).width)
        let start = DSScreenScaffold(floatingEdge: .attached) { Color.clear } floatingStart: { DSFloatingActionButton(.plus, labelContent: "Add") {} }
        #expect(try place(start, reds).minX == 0)
    }

    @Test func aFieldIsOpaqueThere() throws {
        // An underlined field has no fill of its own.
        let reds = theme.with(colors: theme.colors.replacing([.bg: .red]), wash: nil).overriding("searchField", ["field": "underlined"])
        let row = DSFloatingRow { DSSearchField(text: .constant(""), placeholder: "Search", clearLabel: "Clear") }
        // The renderer has a red sign in place of the text.
        #expect(try red(picture(row, width: 300, theme: reds)).width < 100)
        #expect(try red(picture(row.environment(\.dsOver, .page), width: 300, theme: reds)).width == 300)
    }

    // MARK: The side of the page

    @Test func aStartPartAtTheSideStandsThreeFifthsDown() throws {
        func page(_ edge: DSScreenScaffoldFloatingEdge = .inset, height: CGFloat = 20) -> some View {
            DSScreenScaffold(floatingEdge: edge, startPlace: .side) { Color.clear } topBar: { Color.blue.frame(height: 50) } bottomBar: { Color.blue.frame(height: 50) } floatingStart: { mark(40, height) }
        }
        #expect(try place(page()) == CGRect(x: padX, y: 50 + 300 * 0.6 - 10, width: 40, height: 20))
        #expect(try place(page(.attached)).minX == 0)
        #expect(try place(page().environment(\.layoutDirection, .rightToLeft)).maxX == 300 - padX)
    }

    @Test func anAttachedStartPartAtTheSideKeepsItsCorners() throws {
        let reds = theme.with(colors: theme.colors.replacing([.primary: .red, .onPrimary: .red]), wash: nil).overriding("fab", ["material": "solid", "color": "primary", "radius": "full", "elevation": "none"])
        func button(_ place: DSScreenScaffoldStartPlace) throws -> CGRect {
            let page = DSScreenScaffold(floatingEdge: .attached, startPlace: place) { Color.clear } floatingStart: { DSFloatingActionButton(.plus, labelContent: "Add") {} }
            // What the first column of the button's drawing has of it.
            let image = try picture(page.frame(height: 400), width: 300, theme: reds)
            return try red(#require(image.cropping(to: CGRect(x: 0, y: 0, width: 1, height: image.height))))
        }
        #expect(try button(.corner).height > theme.size.controlLg)
        #expect(try button(.side).height < theme.size.controlLg / 2)
    }

    // MARK: A row that scrolls

    /// It runs on to the side of the screen that nothing stands before, and only there.
    @Test func aScrollingPartOfARowRunsToTheEdge() throws {
        func row(_ first: Bool, _ last: Bool, scrolls: Bool = true) throws -> CGRect {
            let layout = DSFloatingRowLayout(gap: 8, leastField: 0, bleed: 20) {
                if !first { Color.blue.frame(width: 40, height: 20) }
                Color.red.frame(height: 20).layoutValue(key: DSScrollsSideways.self, value: scrolls)
                if !last { Color.blue.frame(width: 40, height: 20) }
            }
            return try red(picture(layout.padding(.horizontal, 20), width: 300))
        }
        #expect(try row(true, true) == CGRect(x: 0, y: 0, width: 300, height: 20))
        #expect(try row(false, true) == CGRect(x: 68, y: 0, width: 232, height: 20))
        #expect(try row(true, false) == CGRect(x: 0, y: 0, width: 232, height: 20))
        #expect(try row(false, false) == CGRect(x: 68, y: 0, width: 164, height: 20))
        #expect(try row(true, true, scrolls: false) == CGRect(x: 20, y: 0, width: 260, height: 20))
    }

    @Test func itsFirstAndLastItemsKeepTheTextEdge() {
        func reach(_ x: CGFloat, _ width: CGFloat, mirrored: Bool = false) -> [CGFloat] {
            let reach = DSSideReach(frame: CGRect(x: x, y: 0, width: width, height: 0), row: 260, bleed: 20, isRightToLeft: mirrored)
            return [reach.leading, reach.trailing]
        }
        #expect(reach(-20, 300) == [20, 20] && reach(48, 232) == [0, 20] && reach(-20, 232) == [20, 0] && reach(0, 260) == [0, 0])
        #expect(reach(48, 232, mirrored: true) == [20, 0])
    }

    /// In a window, since the renderer does not draw what scrolls.
    @Test(arguments: [true, false]) func chipsAndButtonsDoSoByThemselves(isTop: Bool) async throws {
        for hasButton in [false, true] {
            var chip = CGRect.zero
            let chips = DSChips([DSInputOption("Quiet"), DSInputOption("Garden")], accessibilityLabel: "Kinds", action: { (_: String) in }) {
                Color.clear.frame(width: 30, height: 20).onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { chip = $0 }
            }
            let row = Group { if hasButton { Color.blue.frame(width: 40, height: 20) }; chips }
            let page = DSScreenScaffold { Color.clear } floatingBar: { if !isTop { row } } floatingTop: { if isTop { row } }
            let host = NSHostingView(rootView: page.frame(width: 300, height: 400).drawnStill(in: theme))
            let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 300, height: 400), styleMask: [], backing: .buffered, defer: false)
            window.contentView = host
            let start = hasButton ? padX + 40 + sm : padX
            for _ in 0 ..< 100 where chip.minX != start {
                host.layoutSubtreeIfNeeded()
                try await Task.sleep(for: .milliseconds(5))
            }
            #expect(chip.minX == start)
            // The part that scrolls is as wide as the room up to the far edge.
            func scrollers(_ view: NSView) -> [NSScrollView] { ((view as? NSScrollView).map { [$0] } ?? []) + view.subviews.flatMap(scrollers) }
            let frames = scrollers(host).map { $0.convert($0.bounds, to: host) }.filter { $0.height < 200 }
            #expect(frames.contains { $0.maxX >= 300 && (hasButton || $0.minX <= 0) }, "\(frames)")
        }
    }

    /// What scrolls in a Button Group has the room up to the text edge at the sides that it runs out to, and only there.
    @Test func aButtonGroupKeepsTheTextEdge() async throws {
        let group = DSButtonGroup(["Share the list", "Print the list", "Copy the list", "Send it later"].map { DSButtonGroupItem($0, emphasis: .secondary) {} }, layout: .scroll, accessibilityLabel: "List")
        func scrolled(_ before: Bool, _ after: Bool) async throws -> CGFloat {
            let square = Color.blue.frame(width: 40, height: 20)
            let page = DSScreenScaffold { Color.clear } floatingBar: { if before { square }; group; if after { square } }
            let host = NSHostingView(rootView: page.frame(width: 300, height: 400).drawnStill(in: theme))
            let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 300, height: 400), styleMask: [], backing: .buffered, defer: false)
            window.contentView = host
            func widths(_ view: NSView) -> [CGFloat] { ((view as? NSScrollView).flatMap(\.documentView).map { [$0.frame.width] } ?? []) + view.subviews.flatMap(widths) }
            var last: CGFloat = 0, still = 0
            for _ in 0 ..< 200 where still < 20 {
                host.layoutSubtreeIfNeeded()
                try await Task.sleep(for: .milliseconds(5))
                let now = widths(host).max() ?? 0
                (still, last) = (now == last && now > 300 ? still + 1 : 0, now)
            }
            return last
        }
        let none = try await scrolled(true, true), start = try await scrolled(false, true), end = try await scrolled(true, false), both = try await scrolled(false, false)
        #expect(none > 300 && start == none + padX && end == none + padX && both == none + 2 * padX, "\(none) \(start) \(end) \(both)")
    }

    // MARK: The foot of a page

    /// `xl` from the screen's edge or on the home indicator's area, whichever is higher, and never both.
    @Test(arguments: [0, 10, 34]) func aSpreadFootStandsOverTheScreensEdge(home: CGFloat) async throws {
        @MainActor final class Place { var foot = CGRect.zero }
        let place = Place(), xl = theme.space.xl
        func end(hasBar: Bool = false, placement: DSScreenScaffoldPlacement = .spread) async throws -> CGFloat {
            let page = DSScreenScaffold(placement: placement) { Color.clear.frame(height: placement == .spread ? 20 : 340) } foot: {
                Color.red.frame(height: 20).onGeometryChange(for: CGRect.self) { $0.frame(in: .named("window")) } action: { place.foot = $0 }
            } bottomBar: { if hasBar { Color.blue.frame(height: 40) } }
            let host = NSHostingView(rootView: page.safeAreaPadding(.bottom, home).frame(width: 300, height: 400).coordinateSpace(.named("window")).drawnStill(in: theme))
            let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 300, height: 400), styleMask: .borderless, backing: .buffered, defer: false)
            window.isReleasedWhenClosed = false
            window.contentView = host
            for _ in 0 ..< 30 { host.layoutSubtreeIfNeeded(); await Task.yield() }
            return 400 - place.foot.maxY
        }
        #expect(try await end() == max(xl, home))
        #expect(try await end(hasBar: true) == home + 40 + xl, "over a bar as before")
    }
}
