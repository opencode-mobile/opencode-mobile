import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// The quiet height, the missing icon and the filled clear button of a Search Field, and the field in a Top Bar.
@MainActor
struct SearchBarTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
        .overriding("topBar", ["actionFill": "ghost", "actionGlyph": "auto", "fill": "bg", "rule": "none"])
        // Its own fill, so that it is told from a button beside it.
        .overriding("searchField", ["fieldFill": "surface", "stroke": "none", "quietRadius": "none", "quietHeight": "controlSm", "clear": "filled"])

    private func field(_ text: String = "harbour", tone: DSSearchField.Tone = .quiet, icon: DSSearchField.Icon = .none) -> DSSearchField {
        DSSearchField(text: .constant(text), placeholder: "Search", clearLabel: "Clear", tone: tone, icon: icon)
    }

    private func image(_ view: some View, width: CGFloat, theme: DSTheme? = nil) throws -> CGImage {
        let theme = theme ?? self.theme
        return try #require(ImageRenderer(content: view.frame(width: width).background(theme.colors.bg).drawnStill(in: theme)).cgImage)
    }

    private func pixels(_ image: CGImage) throws -> (CGPoint) -> [UInt8] {
        let data = try #require(image.dataProvider?.data) as Data, length = image.bitsPerPixel / 8, row = image.bytesPerRow
        return { Array(data[(Int($0.y) * row + Int($0.x) * length)...].prefix(length)) }
    }

    /// The extent of everything drawn in exactly `color`. Nil when there is nothing.
    private func extent(of color: Color, in image: CGImage) throws -> CGRect? {
        let pixel = try pixels(image), wanted = try pixels(self.image(color.frame(height: 4), width: 4))(CGPoint(x: 1, y: 1))
        var bounds = CGRect.null
        for y in 0 ..< image.height {
            for x in 0 ..< image.width where pixel(CGPoint(x: x, y: y)) == wanted { bounds = bounds.union(CGRect(x: x, y: y, width: 1, height: 1)) }
        }
        return bounds.isNull ? nil : bounds
    }

    // MARK: Search Field

    @Test func aQuietFieldHasItsOwnHeight() throws {
        // Lengths, not pictures: `picturesDiffer` has no part in it. About one full run in 30 has a wrong height here or in another test with a
        // field. It is not the library: a bare `TextField` in an `ImageRenderer` then gives 18 or 53 for 16 too. The cause is not found, so it says what it got.
        let quiet = try image(field(), width: 300).height, usual = try image(field(tone: .default), width: 300).height
        #expect(quiet == Int(theme.size.controlSm), "\(quiet)")
        #expect(usual == Int(theme.component("searchField").size("height")), "\(usual)")
    }

    @Test func aFieldWithoutItsIconDrawsNothingInItsPlace() throws {
        let theme = theme.overriding("searchField", ["clear": "plain"]), muted = theme.colors.textMuted
        #expect(try extent(of: muted, in: image(field("", icon: .search), width: 300, theme: theme)) != nil)
        #expect(try extent(of: muted, in: image(field("", icon: .none), width: 300, theme: theme)) == nil)
    }

    @Test(arguments: [LayoutDirection.leftToRight, .rightToLeft])
    func aFilledClearButtonIsADiscNearTheEnd(direction: LayoutDirection) throws {
        let image = try image(field().environment(\.layoutDirection, direction), width: 300)
        let disc = try #require(try extent(of: theme.colors.textMuted, in: image))
        // The outermost pixels of a circle are a little paler.
        #expect(abs(disc.width - theme.size.iconSm) <= 2)
        let gap = direction == .leftToRight ? 300 - disc.maxX : disc.minX
        #expect(abs(gap - theme.space.sm) <= 1)
        // The field shows through the cross.
        let pixel = try pixels(image)
        #expect(pixel(CGPoint(x: disc.midX, y: disc.midY)) == pixel(CGPoint(x: 150, y: 2)))
    }

    @Test func anEmptyFieldHasNoDisc() throws {
        let theme = theme.overriding("searchField", ["field": "underlined"])
        let width = theme.size.iconSm + 2
        func end(_ text: String) throws -> CGRect? {
            let image = try image(field(text, tone: .default), width: 300, theme: theme)
            let end = try #require(image.cropping(to: CGRect(x: 300 - width, y: 0, width: width, height: 40)))
            return try extent(of: theme.colors.textMuted, in: end)
        }
        #expect(try end("") == nil)
        let disc = try #require(try end("harbour"))
        #expect(abs(disc.maxX - width) <= 1, "on the end of an underlined field")
    }

    // MARK: Top Bar

    private func place(_ bar: DSTopBar, width: CGFloat) throws -> CGRect {
        let fill = try #require(DSFieldLook(search: theme, isQuiet: true).fill(theme).background)
        return try #require(try extent(of: fill, in: image(bar, width: width)))
    }

    @Test func aSearchFillsTheRoomBetweenTheButtons() throws {
        let margin = theme.space.screen
        let alone = try place(DSTopBar(search: field()), width: 360)
        #expect(alone.minX == margin && alone.maxX == 360 - margin)
        // A button's own shape starts where its glyph is on the margin.
        let button = theme.component("iconButton").size("sizeCompact")
        let taken = margin + theme.size.iconSm + (button - theme.size.iconSm) / 2 + theme.space.sm
        let more = DSBarAction(.more, label: "More") {}
        let between = try place(DSTopBar(search: field(), leading: .back, leadingLabel: "Back", actions: [more]), width: 360)
        #expect(between.minX == taken && between.maxX == 360 - taken)
        #expect(between.height == theme.size.controlSm)
    }

    @Test(arguments: DSTopBar.Size.allCases)
    func aSearchTakesThePlaceOfEveryTitle(size: DSTopBar.Size) throws {
        let search = try image(DSTopBar("Places", subtitle: "Near you", search: field(), size: size), width: 360)
        let alone = try image(DSTopBar(search: field()), width: 360)
        let searchData = try #require(search.dataProvider?.data) as Data, aloneData = try #require(alone.dataProvider?.data) as Data
        #expect(!picturesDiffer(searchData, aloneData))
        #expect(CGFloat(alone.height) == theme.size.controlLg + theme.space.xs * 2)
    }

    private func filterBar(_ glyph: DSGlyph?) -> DSTopBar {
        DSTopBar(search: field(), leading: .back, leadingLabel: "Back", actionsContent: {
            DSButton("Filter", emphasis: .tertiary, size: .compact, leadingIcon: glyph) {}
        })
    }

    @Test func aButtonKeepsItsLabelWhileTheSearchHasRoom() throws {
        // Every point the bar loses comes off the field, until the label goes.
        let widths = Array(stride(from: CGFloat(400), through: 240, by: -4))
        let fields = try widths.map { try place(filterBar(.filter), width: $0).width }
        let drop = try #require(zip(fields, fields.dropFirst()).first { $1 > $0 })
        #expect((160 ..< 164).contains(drop.0))
        #expect(try image(filterBar(.filter), width: 240).height == image(filterBar(.filter), width: 400).height)
    }

    @Test func aLabelThatStaysWrapsBeforeTheSearchGetsLess() throws {
        #expect(try image(filterBar(nil), width: 240).height > image(filterBar(nil), width: 400).height)
        #expect(try place(filterBar(nil), width: 240).width >= 160)
    }
}
