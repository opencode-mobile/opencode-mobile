import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// A title that is a button, and a view of the caller's in the place of the title.
@MainActor
struct TopBarTitleTests {
    private func theme(_ settings: [String: String] = [:], between: [String: Any] = [:]) throws -> DSTheme {
        try DSTheme(style: testStyle(["components": ["topBar": settings], "between": ["topBar": between]]))
    }

    // MARK: The shared cases of a view in the place of the title

    private struct File: Decodable { let defaults: Numbers, cases: [Case] }
    private struct Numbers: Decodable { let width, start, end, least, sides: CGFloat, align: String }
    private struct Size: Decodable { let width, height: CGFloat, shown: CGFloat? }
    private struct Case: Decodable {
        let name: String, content: Size, x, room, row: CGFloat
        let width, start, end, least, sides: CGFloat?, align: String?
    }

    /// Asks for a size and hears how much room it may have.
    private struct Asks: Layout {
        let size: CGSize
        let hears: (CGFloat) -> Void

        func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
            CGSize(width: min(size.width, proposal.width ?? size.width), height: size.height)
        }

        func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
            if let width = proposal.width { hears(width) }
            for subview in subviews { subview.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size)) }
        }
    }

    @Test(arguments: [LayoutDirection.leftToRight, .rightToLeft])
    func everyCaseHolds(direction: LayoutDirection) throws {
        let file = try JSONDecoder().decode(File.self, from: DSLibrary.sample("topBar")), usual = file.defaults
        #expect(file.cases.count >= 10)
        for one in file.cases {
            let align = one.align ?? usual.align, theme = try DSTheme(style: testStyle([
                "components": ["topBar": ["titleAlign": align, "rule": "none", "topGap": "none"]], "size": ["controlLg": one.least ?? usual.least],
            ]))
            let start = one.start ?? usual.start, end = one.end ?? usual.end, sides = one.sides ?? usual.sides, gap = theme.space.sm
            let page = (one.width ?? usual.width) + 2 * theme.space.screen, shown = one.content.shown ?? one.content.height
            var room: CGFloat = 0
            let content = Asks(size: CGSize(width: one.content.width, height: one.content.height)) { room = $0 }
            func bar(_ start: CGFloat, _ end: CGFloat) -> AnyView {
                let side = { (width: CGFloat) in Color.blue.frame(width: width - gap, height: sides) }
                let inside = content.callAsFunction { Color.red.frame(maxHeight: shown).frame(maxHeight: .infinity, alignment: .top) }
                return switch (start > 0, end > 0) {
                case (true, true): AnyView(DSTopBar(leadingContent: { side(start) }, actionsContent: { side(end) }, titleContent: { inside }))
                case (true, false): AnyView(DSTopBar(leadingContent: { side(start) }, titleContent: { inside }))
                case (false, true): AnyView(DSTopBar(actionsContent: { side(end) }, titleContent: { inside }))
                case (false, false): AnyView(DSTopBar(titleContent: { inside }))
                }
            }
            let drawn = try picture(bar(start, end).environment(\.layoutDirection, direction), width: page, theme: theme), place = try red(drawn)
            let x = direction == .leftToRight ? place.minX - theme.space.screen : page - theme.space.screen - place.maxX
            #expect(x == one.x, "\(one.name)")
            #expect(place.width == min(one.content.width, one.room), "\(one.name)")
            #expect(CGFloat(drawn.height) == one.row + 2 * theme.space.xs, "\(one.name)")
            #expect(place.minY == theme.space.xs + (one.row - one.content.height) / 2 && place.height == shown, "\(one.name)")
            // A centred one is placed at its own width.
            if align == "start" { #expect(room == one.room, "\(one.name)") }
        }
    }

    // MARK: What gives way to what

    private var block: some View { Color.red.frame(width: 50, height: 20) }

    @Test func itStandsInThePlaceOfTheTitleAndAllThatGoesWithIt() throws {
        let theme = try theme(), own = try picture(DSTopBar(titleContent: { block }), width: 320, theme: theme)
        let both = DSTopBar("Trip", subtitle: "Three stops", titleAction: {}, titleOpen: true, status: .danger, titleContent: { block })
        #expect(try !differ(picture(both, width: 320, theme: theme), own))
    }

    @Test func aSearchWinsOverItAndALargeTitleDoesNotDrawIt() throws {
        let theme = try theme(), search = DSSearchField(text: .constant(""), placeholder: "Search", clearLabel: "Clear")
        #expect(try !differ(picture(DSTopBar(search: search, titleContent: { block }), width: 320, theme: theme), picture(DSTopBar(search: search), width: 320, theme: theme)))
        #expect(try !differ(picture(DSTopBar("Trip", size: .large, titleContent: { block }), width: 320, theme: theme), picture(DSTopBar("Trip", size: .large), width: 320, theme: theme)))
    }

    @Test func buttonsBesideItKeepTheirLabels() throws {
        let theme = try theme(), button = { DSButton("New", size: .compact, leadingIcon: .plus) {}.background(Color.red) }
        let alone = try red(picture(DSTopBar(actionsContent: button), width: 240, theme: theme)).width
        #expect(try red(picture(DSTopBar(actionsContent: button, titleContent: { Color.blue.frame(height: 20) }), width: 240, theme: theme)).width == alone)
    }

    // MARK: A title that is a button

    private func drawn(_ action: (() -> Void)? = {}, isOpen: Bool? = nil, title: String = "Trip", width: CGFloat = 320, theme: DSTheme) throws -> CGImage {
        try picture(DSTopBar(title, titleAction: action, titleOpen: isOpen), width: width, theme: theme)
    }

    @Test func itHasAMarkOfTheStylesSize() throws {
        let base = try theme()
        #expect(try differ(drawn(theme: base), drawn(nil, theme: base)))
        #expect(try drawn(theme: base).height == drawn(nil, theme: base).height)
        #expect(try differ(drawn(theme: base), drawn(theme: theme(between: ["titleMark": 20]))))
    }

    @Test func theMarkTurnsWhileItIsOpen() throws {
        let theme = try theme(), shut = try drawn(isOpen: false, theme: theme)
        #expect(try differ(shut, drawn(isOpen: true, theme: theme)))
        #expect(try !differ(shut, drawn(isOpen: nil, theme: theme)), "nothing said is as shut")
        #expect(try !differ(drawn(nil, isOpen: true, theme: theme), drawn(nil, theme: theme)), "it counts only with an action")
    }

    /// The mark stays whole and the words are cut.
    @Test func aLongTitleKeepsItsMark() throws {
        let long = "The long way round the lighthouse and home by the canal"
        // A stroke thick enough to be red to the full.
        let theme = try DSTheme(style: testStyle(["icon": ["strokeWidth": 4], "between": ["topBar": ["titleMark": 24]]], colors: ["textMuted": "#FF0000"]))
        let mark = try red(drawn(title: long, width: 240, theme: theme)), short = try red(drawn(width: 240, theme: theme))
        #expect(mark.size == short.size && !mark.isNull)
        #expect(mark.maxX <= 240 - theme.space.screen && mark.maxX > short.maxX)
    }

    @Test(arguments: ["words", "row"])
    func theTargetDoesNotMoveTheTitle(target: String) throws {
        #expect(try !differ(drawn(theme: theme(["titleTarget": target])), drawn(theme: theme())))
    }

    // MARK: Touch

    @Test func onlyATitleThatIsAButtonLimitsWhatIsBesideIt() {
        let button = DSTopBarTouchGaps(leading: 20, trailing: 8, actions: 16, titleIsButton: true)
        #expect(button.leading == 20 && button.title == 8 && button.actions == 8)
        let words = DSTopBarTouchGaps(leading: 20, trailing: 8, actions: 16, titleIsButton: false)
        #expect(words.leading == nil && words.title == nil && words.actions == 16)
    }

    private final class Taps { var count = 0 }

    /// Whether a click at each of `places` along the title's line, counted from the title's start, presses it.
    private func isPressed(at places: [CGFloat], theme: DSTheme, direction: LayoutDirection) async throws -> [Bool] {
        let taps = Taps(), size = CGSize(width: 360, height: 120)
        let bar = DSTopBar("Trip", titleAction: { taps.count += 1 }, actions: [DSBarAction(.more, label: "More") {}])
        let host = NSHostingView(rootView: bar.frame(width: size.width, height: size.height, alignment: .top).environment(\.layoutDirection, direction).drawnStill(in: theme))
        let window = NSWindow(contentRect: CGRect(origin: CGPoint(x: -4000, y: -4000), size: size), styleMask: .borderless, backing: .buffered, defer: false)
        window.isReleasedWhenClosed = false
        window.contentView = host
        // Only a window that is there takes a click. It stands outside of every screen.
        window.orderFrontRegardless()
        defer { window.close() }
        func settle() async throws {
            for _ in 0 ..< 5 {
                host.layoutSubtreeIfNeeded()
                try await Task.sleep(for: .milliseconds(10))
            }
        }
        try await settle()
        var found: [Bool] = []
        for place in places {
            taps.count = 0
            let x = theme.space.screen + place, y = theme.space.xs + theme.component("topBar").space("topGap") + theme.size.controlLg / 2
            for type in [NSEvent.EventType.leftMouseDown, .leftMouseUp] {
                window.sendEvent(try #require(NSEvent.mouseEvent(
                    with: type, location: CGPoint(x: direction == .leftToRight ? x : size.width - x, y: size.height - y), modifierFlags: [], timestamp: ProcessInfo.processInfo.systemUptime,
                    windowNumber: window.windowNumber, context: nil, eventNumber: 0, clickCount: 1, pressure: 1
                )))
                try await settle()
            }
            #expect(taps.count <= 1, "one click, one action")
            found.append(taps.count == 1)
        }
        return found
    }

    /// The words, the mark and `xs` after it, or all the room up to the buttons.
    @Test(arguments: ["auto", "system"], [LayoutDirection.leftToRight, .rightToLeft])
    func aClickReachesWhatTheStyleSays(press: String, direction: LayoutDirection) async throws {
        func theme(_ target: String) throws -> DSTheme { try self.theme(["titleTarget": target, "titlePress": press]) }
        let words = try theme("words"), text = words.component("topBar").text("titleText").width(of: "Trip"), xs = words.space.xs
        let end = text + xs + words.size.iconSm + xs, places = [2, text - 2, text + xs / 2, end - xs - 2, end - 1, end + 6, 200]
        #expect(try await isPressed(at: places, theme: words, direction: direction) == [true, true, true, true, true, false, false])
        #expect(try await isPressed(at: places, theme: theme("row"), direction: direction) == Array(repeating: true, count: places.count))
    }
}
