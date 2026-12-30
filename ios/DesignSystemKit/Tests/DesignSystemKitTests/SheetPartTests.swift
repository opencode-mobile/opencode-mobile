import SwiftUI
import Testing
@testable import DesignSystemKit

/// The head, the foot and the edges of a Bottom Sheet and a Modal.
@MainActor
struct SheetPartTests {
    /// The scrim is clear, and the panel solid.
    private var theme: DSTheme {
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
        return theme.with(colors: theme.colors.replacing([.scrim: .clear]), wash: nil).overriding("bottomSheet", ["material": "solid", "elevation": "none", "stroke": "none"])
    }
    private var reds: DSTheme { theme.with(colors: theme.colors.replacing([.surfaceRaised: .red]), wash: nil) }
    private var mark: some View { Color.red.frame(height: 10) }

    private func place(_ view: some View, _ theme: DSTheme) throws -> CGRect {
        try red(picture(view.environment(\.dsOverlayPhase, .still).frame(height: 400), width: 300, theme: theme))
    }

    @Test func aFloatingSheetStaysClearOfTheEdges() throws {
        let theme = reds.overriding("bottomSheet", ["inset": "md"]), md = theme.space.md
        let attached = try place(DSBottomSheet("Sort") { Color.clear.frame(height: 80) }, theme)
        #expect(attached.minX == 0 && attached.maxX == 300 && attached.maxY == 400)
        for edge in [DSBottomSheetEdge.floating, .aboveBar] {
            let floating = try place(DSBottomSheet("Sort", edge: edge) { Color.clear.frame(height: 80) }, theme)
            #expect(floating.minX == md && floating.maxX == 300 - md && floating.maxY == 400 - md)
            #expect(floating.height == attached.height)
        }
        // Above a bar of 60, and never higher than an attached one.
        let above = DSBottomSheet("Sort", detent: .full, edge: .aboveBar) { Color.clear }.environment(\.dsBarRoom, DSBarRoom(height: 60, isDocked: false))
        #expect(try place(above, theme) == CGRect(x: md, y: theme.space.xl, width: 300 - 2 * md, height: 400 - 60 - md - theme.space.xl))
    }

    /// The renderer leaves out what scrolls, so this looks at the foot.
    @Test func padXIsTheSidePaddingOfAllParts() throws {
        let theme = theme.overriding("bottomSheet", ["padX": "xxl"]).overriding("modal", ["padX": "xxl"]), pad = theme.space.xxl
        #expect(try place(DSBottomSheet("Sort") { Color.clear.frame(height: 10) } foot: { mark }, theme).minX == pad)
        #expect(try place(DSModal("Trip", leadingLabel: "Close") { Color.clear } foot: { mark }, theme).minX == pad)
    }

    @Test func theFootStandsAboveTheActions() throws {
        func sheet(_ actions: [DSOverlayAction]) -> some View { DSBottomSheet("Sort", actions: actions) { Color.clear.frame(height: 40) } foot: { mark } }
        let alone = try place(sheet([]), theme), above = try place(sheet([DSOverlayAction("Done", emphasis: .secondary)]), theme)
        #expect(alone.maxY == 400 - theme.space.xl)
        #expect(above.maxY == alone.maxY - theme.component("button").size("height") - theme.space.sm)
    }

    @Test func theHeadHasButtonsBesideTheTitle() throws {
        func head(_ title: String, width: CGFloat, start: Bool = false) throws -> CGImage {
            let action = DSBarAction(.close, label: "Close") {}
            return try picture(
                DSOverlayHead(title: title, text: theme.type.heading, start: start ? action : nil, end: [action], endContent: nil) { _, _ in }, width: width, theme: theme
            )
        }
        #expect(try head("Sort", width: 300).height == Int(theme.size.touch))
        #expect(try differ(head("Sort", width: 300), head("Sort", width: 300, start: true)))
        // A word that would break sends the title to a line of its own.
        #expect(try head("Neighbourhoods", width: 160).height > Int(theme.size.touch + theme.space.sm))
    }

    @Test func aModalTakesMoreActions() throws {
        func modal(_ actions: [DSBarAction]) throws -> CGImage {
            try picture(DSModal("Trip", leadingLabel: "Close", headEnd: actions) { mark }.environment(\.dsOverlayPhase, .still).frame(height: 300), width: 300, theme: theme)
        }
        let share = DSBarAction(.share, label: "Share") {}
        #expect(try differ(modal([]), modal([share])) && differ(modal([share]), modal([share, share])))
    }

    @Test func aSheetStandsClearOfWhereABarWouldFloat() throws {
        let theme = reds.overriding("bottomSheet", ["inset": "md", "foot": "clear"]), md = theme.space.md
        func sheet(_ edge: DSBottomSheetEdge, _ detent: DSBottomSheetDetent = .content) -> some View { DSBottomSheet("Sort", detent: detent, edge: edge) { Color.clear.frame(height: 80) } }
        let end = 400 - theme.size.controlLg - 2 * md
        #expect(try place(sheet(.floating), theme).maxY == end)
        #expect(try place(sheet(.attached), theme).maxY == 400)
        #expect(try place(sheet(.aboveBar), theme).maxY == 400 - md)
        #expect(try place(sheet(.floating, .full), theme) == CGRect(x: md, y: theme.space.xl, width: 300 - 2 * md, height: end - theme.space.xl))
    }

    /// Without a title, a grabber and a button there is nothing over the content.
    @Test func aSheetWithoutATitleHasNoHead() throws {
        func height(_ title: String, grabber: String, _ end: [DSBarAction] = []) throws -> CGFloat {
            let sheet = DSBottomSheet(title, accessibilityLabel: "Add something", headEnd: end) { Color.clear.frame(height: 40) } foot: { Color.clear.frame(height: 10) }
            return try place(sheet, reds.overriding("bottomSheet", ["grabber": grabber])).height
        }
        let bare = try height("", grabber: "none"), grabbed = try height("", grabber: "bar"), titled = try height("Sort", grabber: "none")
        #expect(grabbed == bare + 2 * theme.space.xs + theme.space.md)
        // A line of text is as tall as whole pixels.
        let line = theme.component("bottomSheet").text("titleText").lineHeight
        #expect(abs(titled - (bare - theme.space.sm + theme.space.xs + theme.space.lg + line + theme.space.md)) < 1)
        #expect(try height("", grabber: "none", [DSBarAction(.close, label: "Close") {}]) > bare)
    }

    @Test func theHeadHasAButtonOfItsOwnAtItsEnd() throws {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode")))
        let sheet = DSBottomSheet("Sort") { Color.clear.frame(height: 80) } headEndContent: { Color.red.frame(width: 40, height: 40) }
        let mark = try red(picture(sheet.frame(height: 300), width: 300, theme: theme))
        #expect(mark.size == CGSize(width: 40, height: 40) && mark.maxX < 300 && mark.minX > 200, "\(mark)")
    }
}
