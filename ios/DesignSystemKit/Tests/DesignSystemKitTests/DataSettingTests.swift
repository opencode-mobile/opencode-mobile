import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// The fill, the line and the reach of a Card and a Surface, the heights of a Carousel, and the picture and the badge of a Media Tile.
@MainActor
struct DataSettingTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func painted(_ roles: [DSColorRole: Color]) -> DSTheme { theme.with(colors: theme.colors.replacing(roles), wash: nil) }

    // MARK: Card and Surface

    @Test func aFillIsOfThePlainKindOnly() throws {
        for (word, role) in [("surface", DSColorRole.surface), ("bg", .bg), ("subtle", .bgSubtle)] {
            let reds = painted([.surface: .white, .bg: .white, .bgSubtle: .white, .surfaceRaised: .white, .accentSoft: .white, .surfaceSunken: .white].merging([role: .red]) { $1 })
                .overriding("card", ["fill": word]).overriding("surface", ["fill": word])
            #expect(try red(picture(DSCard("Cabin"), width: 200, theme: reds)).width >= 198, "\(word)")
            #expect(try red(picture(DSSurface { Color.clear.frame(width: 40, height: 40) }, theme: reds)).width >= 40, "\(word)")
            for emphasis in [DSCardEmphasis.raised, .tonal] { #expect(try red(picture(DSCard("Cabin", emphasis: emphasis), width: 200, theme: reds)).isNull, "\(word) \(emphasis)") }
            for level in [DSSurfaceLevel.raised, .sunken, .inverse] { #expect(try red(picture(DSSurface(level: level) { Color.clear.frame(width: 40, height: 40) }, theme: reds)).isNull, "\(word) \(level)") }
        }
    }

    @Test func aLineCanBeDashed() throws {
        func edge(_ line: String) throws -> [Bool] {
            let theme = painted([.border: .red]).overriding("card", ["line": line, "stroke": "thick", "radius": "none"])
            let image = try picture(DSCard("Cabin"), width: 200, theme: theme)
            return try (0 ..< 200).map { x in try !red(#require(image.cropping(to: CGRect(x: x, y: 0, width: 1, height: 1)))).isNull }
        }
        let solid = try edge("solid"), dashed = try edge("dashed")
        #expect(!solid.contains(false))
        #expect(dashed.contains(true) && dashed.contains(false))
    }

    /// README: the title of a Card is `textStrong`, also when the card is pressed as a whole.
    @Test func theTitleOfAPressableCardIsAsStrong() throws {
        for style in DSLibrary.shared.styles {
            for dark in [false, true] {
                let theme = DSTheme(style: style, dark: dark)
                #expect(try !differ(picture(DSCard("Cabin", body: "By the lake"), width: 200, theme: theme), picture(DSCard("Cabin", body: "By the lake", action: {}), width: 200, theme: theme)), "\(style.id) \(dark)")
            }
        }
        // Linear's dark mode has a title colour of its own.
        let linear = try DSTheme(style: #require(DSLibrary.shared.style("linear")), dark: true)
        func strong(_ color: Color) throws -> CGImage { try picture(DSCard("Cabin", action: {}), width: 200, theme: linear.with(colors: linear.colors.replacing([.textStrong: color]), wash: nil)) }
        #expect(try differ(strong(.red), strong(.green)))
    }

    @Test func aLookOfACardChangesIt() throws {
        let theme = try DSTheme(style: testStyle(["looks": ["card": ["tight": ["pad": "xs"]]]]))
        #expect(try picture(DSCard("Cabin", look: .tight), width: 200, theme: theme).height < picture(DSCard("Cabin"), width: 200, theme: theme).height)
    }

    @Test func anOutsetReachesOverTheTextEdge() throws {
        let theme = painted([.surface: .red]).overriding("card", ["outset": "sm", "radius": "none", "stroke": "none"]).overriding("surface", ["outset": "sm", "radius": "none", "stroke": "none"])
        let card = DSCard("Cabin"), surface = DSSurface { Color.clear.frame(height: 40) }
        for part in [AnyView(card), AnyView(surface), AnyView(DSSurface(action: {}) { Color.clear.frame(height: 40) })] {
            let place = try red(picture(part.padding(.horizontal, 20), width: 200, theme: theme))
            #expect(place.minX == 20 - theme.space.sm && place.maxX == 180 + theme.space.sm)
        }
    }

    // MARK: Carousel

    /// The frames of what is in the items of a Carousel, in a window, since the renderer does not draw what scrolls.
    private func frames(_ carousel: some View, count: Int, theme: DSTheme) async throws -> [CGRect] {
        let found = Found()
        let host = NSHostingView(rootView: carousel.environment(\.dsFound, found).frame(width: 400, height: 2000, alignment: .top).drawnStill(in: theme))
        let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 400, height: 2000), styleMask: [], backing: .buffered, defer: false)
        window.contentView = host
        var last: [Int: CGRect] = [:], still = 0
        for _ in 0 ..< 300 where found.places.count < count || still < 10 {
            host.layoutSubtreeIfNeeded()
            try await Task.sleep(for: .milliseconds(5))
            still = found.places == last ? still + 1 : 0
            last = found.places
        }
        return try (0 ..< count).map { try #require(found.places[$0]) }
    }

    private static let words = ["Rain", "Light in the morning, strong by the time the last boat leaves the harbour", "High at six"]

    private func cards(_ heights: DSCarouselHeights, itemHeight: CGFloat? = nil) -> some View {
        DSCarousel(kind: .peek, itemWidth: .units(120), heights: heights, itemHeight: itemHeight, count: 3, accessibilityLabel: "Weather") { DSCard("Sky", body: Self.words[$0]).modifier(Finds(index: $0)) }
    }

    @Test func equalItemsAreAsTallAsTheTallest() async throws {
        let own = try await frames(cards(.own), count: 3, theme: theme), equal = try await frames(cards(.equal), count: 3, theme: theme)
        #expect(own[0].height < own[1].height && own[2].height < own[1].height)
        #expect(Set(equal.map(\.height)) == [own[1].height] && Set(equal.map(\.minY)).count == 1)
        let tall = try await frames(cards(.equal, itemHeight: 330), count: 3, theme: theme)
        #expect(Set(tall.map(\.height)) == [330])
        let least = try await frames(cards(.equal, itemHeight: 20), count: 3, theme: theme), ignored = try await frames(cards(.own, itemHeight: 330), count: 3, theme: theme)
        #expect(least == equal && ignored == own)
        // A Surface fills its item too, and what is in it stands at the top.
        let surfaces = DSCarousel(kind: .peek, itemWidth: .units(120), heights: .equal, itemHeight: 100, count: 2, accessibilityLabel: "Weather") { index in
            DSSurface { Color.clear.frame(width: 20, height: 20).modifier(Finds(index: index + 2)) }.modifier(Finds(index: index))
        }
        let places = try await frames(surfaces, count: 4, theme: theme)
        #expect(places[0].size == CGSize(width: 120, height: 100) && places[2].minY - places[0].minY == theme.component("surface").space("pad"))
    }

    /// The words keep all of their lines, whatever the text size makes of the heights.
    @Test(arguments: Array(stride(from: 1, through: 2.4, by: 0.05)) as [CGFloat]) func equalItemsCutNoWords(fit: CGFloat) async throws {
        func words(_ heights: DSCarouselHeights) -> some View {
            DSCarousel(kind: .peek, itemWidth: .units(150), heights: heights, itemHeight: 110, count: 6, accessibilityLabel: "Weather") { index in
                let text = DSText(Self.words[index % 3], tone: .muted).modifier(Finds(index: index))
                if index < 3 { DSCard("Sky", content: { text }) } else { DSSurface { text } }
            }
            .environment(\.dsTextFit, fit)
        }
        let own = try await frames(words(.own), count: 6, theme: theme), equal = try await frames(words(.equal), count: 6, theme: theme)
#expect(zip(own, equal).allSatisfy { $0.height <= $1.height + 0.01 }, "\(own.map(\.height)) \(equal.map(\.height))")
    }

    /// README: "The `outset` of a Card or a Surface counts for nothing in a Carousel".
    @Test func anOutsetDoesNotCountInACarousel() async throws {
        let wide = theme.overriding("card", ["outset": "lg"]).overriding("surface", ["outset": "lg"])
        for heights in DSCarouselHeights.allCases {
            // What is in the part has the width of the item without the padding.
            let carousel = DSCarousel(kind: .peek, itemWidth: .units(120), heights: heights, count: 2, accessibilityLabel: "Weather") { index in
                let inside = Color.clear.frame(height: 10).modifier(Finds(index: index))
                if index == 0 { DSCard(content: { inside }) } else { DSSurface { inside } }
            }
            #expect(try await frames(carousel, count: 2, theme: wide) == frames(carousel, count: 2, theme: theme), "\(heights)")
        }
    }

    @Test func aLookOfACarouselChangesItsGap() async throws {
        let theme = try DSTheme(style: testStyle(["looks": ["carousel": ["tight": ["gap": "xs"], "roomy": ["gap": "xl"]]]]))
        func gap(_ look: DSCarouselLook?) async throws -> CGFloat {
            let carousel = DSCarousel(kind: .peek, itemWidth: .units(100), look: look, count: 2, accessibilityLabel: "Places") { Color.clear.frame(height: 20).modifier(Finds(index: $0)) }
            let places = try await frames(carousel, count: 2, theme: theme)
            return places[1].minX - places[0].maxX
        }
        #expect(try await gap(nil) == theme.component("carousel").space("gap"))
        #expect(try await gap(.tight) == theme.space.xs)
        #expect(try await gap(.roomy) == theme.space.xl)
    }

    // MARK: Media Tile

    private func tile(_ shape: DSMediaTile.Shape = .wide, badge: DSBadge? = nil, place: DSMediaTile.BadgePlace = .top) -> some View {
        DSMediaTile(.sample(.one), shape: shape, accessibilityLabel: "Hills", badge: badge, badgePlace: place) {}
    }

    @Test func aWideTileCanShowItsWholePicture() throws {
        for (word, height) in [("controlMd", theme.size.controlMd), ("controlLg", theme.size.controlLg)] {
            let theme = painted([.surfaceSunken: .red, .border: .red]).overriding("mediaTile", ["pictureHeight": word])
            let image = try picture(tile().background(Color.white), width: 300, theme: theme)
            #expect(CGFloat(image.height) == height)
            #expect(try red(image).isNull, "no fill and no line behind it")
            // The picture is 4 by 3 and in the middle, so its sides stay free.
            let side = try #require(image.cropping(to: CGRect(x: 0, y: 0, width: 100, height: image.height)))
            #expect(try !differ(side, picture(Color.white.frame(width: 100, height: height))))
            #expect(try picture(tile(.square), width: 100, theme: theme).height == 100)
            #expect(try picture(tile(.circle), width: 100, theme: theme).height == 100)
        }
        #expect(try picture(tile(), width: 160, theme: theme).height == 90)
    }

    @Test func aBadgeAtTheStartStandsOutOverBothEdges() throws {
        let theme = painted([.danger: .red]), badge = DSBadge(accessibilityLabel: "New"), xs = theme.space.xs
        func place(_ shape: DSMediaTile.Shape, _ corner: DSMediaTile.BadgePlace, mirrored: Bool = false) throws -> CGRect {
            try red(picture(tile(shape, badge: badge, place: corner).padding(20).environment(\.layoutDirection, mirrored ? .rightToLeft : .leftToRight), width: 140, theme: theme))
        }
        for shape in [DSMediaTile.Shape.square, .wide] {
            let start = try place(shape, .topStart)
            #expect(abs(start.minX - (20 - xs)) <= 1 && abs(start.minY - (20 - xs)) <= 1, "\(shape) \(start)")
            #expect(try abs(place(shape, .topStart, mirrored: true).maxX - (120 + xs)) <= 1)
            #expect(try place(shape, .top).minX > 100)
        }
        // On the outline of a circle, as at the end.
        let start = try place(.circle, .topStart), end = try place(.circle, .top)
        #expect(abs(start.midX - (140 - end.midX)) <= 1 && start.minY == end.minY)
    }

    // MARK: Sizes between two steps

    @Test func aRoundButtonIsAsLargeAsTheStyleSays() throws {
        func size(_ button: DSFloatingActionButton, width: CGFloat? = nil, _ units: CGFloat? = 47) throws -> CGSize {
            let image = try picture(button, width: width, theme: units.map { theme.sizing("fab", ["size": $0]) } ?? theme)
            return CGSize(width: image.width, height: image.height)
        }
        #expect(try size(DSFloatingActionButton(.plus, labelContent: "Add") {}) == CGSize(width: 47, height: 47))
        #expect(try size(DSFloatingActionButton(.plus, labelContent: "Add", label: .extended) {}).height == 47)
        #expect(try size(DSFloatingActionButton(.plus, labelContent: "Add") {}, nil).height == theme.size.controlLg + theme.space.sm)
        // Not one that is small, or that fills its place.
        #expect(try size(DSFloatingActionButton(.plus, labelContent: "Add", size: .small) {}).height == theme.size.controlMd)
        #expect(try size(DSFloatingActionButton(.plus, labelContent: "Add", width: .fill) {}, width: 200).height == theme.size.controlLg)
    }

    @Test func aPictureOfAPageIsAsTallAsTheStyleSays() throws {
        func height(_ height: DSMediaHeaderHeight, _ width: CGFloat, _ units: CGFloat? = 384) throws -> Int {
            try picture(DSMediaHeader(height: height) { Color.blue }, width: width, theme: units.map { theme.sizing("mediaHeader", ["height": $0]) } ?? theme).height
        }
        #expect(try height(.regular, 430) == 384 && height(.regular, 430, nil) == 400)
        #expect(try height(.regular, 360) == 360, "no taller than the page is wide")
        #expect(try height(.short, 430) == height(.short, 430, nil) && height(.tall, 430) == height(.tall, 430, nil))
        #expect(DSMediaFrame(height: .regular, tallest: 384, window: 600, isWide: false).length(430) == 360, "nor than 60% of the window")
        #expect(DSMediaFrame(height: .regular, tallest: 384, window: 0, isWide: true).length(800) == 320)
    }
}

/// Where the marked parts are.
@MainActor private final class Found {
    var places: [Int: CGRect] = [:]
}

private extension EnvironmentValues {
    @Entry var dsFound: Found?
}

private struct Finds: ViewModifier {
    let index: Int
    @Environment(\.dsFound) private var found

    func body(content: Content) -> some View {
        content.onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { found?.places[index] = $0 }
    }
}
