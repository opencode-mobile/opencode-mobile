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
}
