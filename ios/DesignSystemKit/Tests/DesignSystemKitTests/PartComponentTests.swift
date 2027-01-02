import SwiftUI
import Testing
@testable import DesignSystemKit

/// The parts that screens used to build by hand: Mini Player, Media Tile, Split Row, the labelled Icon Button and the
/// scrolling Button Group.
@MainActor
struct PartComponentTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    // MARK: Icon Button

    private func button(_ label: String = "Add", _ size: DSIconButton.Size = .regular, _ placement: DSIconButton.Label = .below) -> DSIconButton {
        DSIconButton(.plus, accessibilityLabel: label, emphasis: .secondary, size: size, label: placement) {}
    }

    @Test func aLabelStandsUnderItsShape() throws {
        let theme = theme.overriding("iconButton", ["sizeLabelled": "row", "labelGap": "lg", "labelText": "caption"])
        let words = try picture(Text("Add").dsTextStyle(theme.type.caption), theme: theme).height
        #expect(try picture(button(), theme: theme).height == Int(theme.size.row + theme.space.lg) + words)
        #expect(try picture(button("Add", .compact), theme: theme).height == Int(theme.component("iconButton").size("sizeCompact") + theme.space.lg) + words)
        #expect(try picture(button("Add", .regular, .hidden), theme: theme).height == Int(theme.component("iconButton").size("size")))
    }

    @Test func aLongLabelWrapsInItsPlace() throws {
        let one = try picture(button("Send"), width: 80), more = try picture(button("Send to a good friend"), width: 80)
        #expect(more.width == 80 && more.height > one.height)
    }

    @Test func aShapeIsNotWiderThanItsPlace() throws {
        let theme = theme.overriding("iconButton", ["sizeLabelled": "row"])
        #expect(theme.size.row > 40)
        #expect(try picture(button("Add"), theme: theme).height - picture(button("Add"), width: 40, theme: theme).height == Int(theme.size.row) - 40)
    }

    @Test func theLabelHasATone() throws {
        let pictures = try ["default", "muted", "accent"].map { try picture(button(), theme: theme.overriding("iconButton", ["labelTone": $0])) }
        #expect(try differ(pictures[0], pictures[1]) && differ(pictures[1], pictures[2]) && differ(pictures[0], pictures[2]))
    }

    // MARK: Button Group

    @Test func aScrollingGroupIsOneLineOfItsOwnHeight() throws {
        let theme = theme.overriding("buttonGroup", ["scrollHeight": "controlSm"])
        let items = ["One", "Another", "And a third"].map { DSButtonGroupItem($0) {} }
        #expect(try picture(DSButtonGroup(items, layout: .scroll), width: 120, theme: theme).height == Int(theme.size.controlSm))
        // A stack ignores the layout.
        let stack = try picture(DSButtonGroup(items, axis: .stack), width: 200, theme: theme)
        #expect(try !differ(stack, picture(DSButtonGroup(items, axis: .stack, layout: .scroll), width: 200, theme: theme)))
    }

    // MARK: Split Row

    private func box(_ color: Color, _ width: CGFloat, _ height: CGFloat = 10) -> some View { color.frame(width: width, height: height) }

    private var split: DSTheme { theme.overriding("splitRow", ["gap": "sm", "gapTight": "xs", "between": "md", "lineGap": "lg"]) }

    @Test func theEndGroupStopsAtTheEndOrGoesBelow() throws {
        let row = DSSplitRow { box(.blue, 100) } end: { box(.red, 60) }
        let least = 160 + split.space.md
        let one = try picture(row, width: least, theme: split), two = try picture(row, width: least - 1, theme: split)
        #expect(try one.height == 10 && red(one).maxX == least)
        #expect(two.height == 20 + Int(split.space.lg))
        #expect(try red(two) == CGRect(x: least - 1 - 60, y: 10 + split.space.lg, width: 60, height: 10))
    }

    @Test func aGroupWiderThanTheRowWrapsAtItsOwnEnd() throws {
        let row = DSSplitRow { box(.blue, 20) } end: {
            box(.green, 60)
            box(.red, 50)
        }
        let image = try picture(row, width: 100, theme: split)
        #expect(image.height == 30 + Int(2 * split.space.lg))
        #expect(try red(image) == CGRect(x: 50, y: 20 + 2 * split.space.lg, width: 50, height: 10))
    }

    @Test(arguments: [(DSSplitRowGap.regular, "sm"), (.tight, "xs"), (.none, "none")])
    func aGapIsTheStyles(gap: DSSplitRowGap, step: String) throws {
        let row = DSSplitRow(startGap: gap) {
            box(.blue, 20)
            box(.red, 20)
        } end: { box(.blue, 20) }
        #expect(try red(picture(row, width: 200, theme: split)).minX == 20 + #require(DSSpaceStep(rawValue: step).map { split.space[$0] }))
    }

    @Test func itemsStandInTheMiddleOrAtTheTop() throws {
        func top(_ align: DSSplitRowAlign) throws -> CGFloat {
            try red(picture(DSSplitRow(align: align) { box(.blue, 20, 40) } end: { box(.red, 20) }, width: 200, theme: split)).minY
        }
        #expect(try top(.center) == 15)
        #expect(try top(.top) == 0)
    }

    /// The buttons at the edges move out by what is empty beside their glyph, and what is beside them follows.
    @Test(arguments: [DSIconButton.Size.regular, .compact], [LayoutDirection.leftToRight, .rightToLeft])
    func aGlyphStandsOnTheEdge(size: DSIconButton.Size, direction: LayoutDirection) throws {
        let style = split.component("iconButton"), side = style.size(size == .regular ? "size" : "sizeCompact")
        let inset = (side - (size == .regular ? style.between("glyph") ?? split.size.iconMd : split.size.iconSm)) / 2
        func place(_ edge: DSSplitRowGlyphEdge) throws -> CGFloat {
            let row = DSSplitRow(startGap: .none, endGap: .none, glyphEdge: edge) {
                DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .tertiary, size: size) {}
                box(.red, 20)
            } end: { DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary, size: size) {} }
            let box = try red(picture(row.environment(\.layoutDirection, direction), width: 300, theme: split))
            return direction == .leftToRight ? box.minX : 300 - box.maxX
        }
        #expect(try place(.none) == side)
        #expect(try place(.start) == side - inset)
        #expect(try place(.end) == side)
        #expect(try place(.both) == side - inset)
    }

    // MARK: Media Tile

    private func tile(_ title: String? = nil, _ caption: String? = nil, _ shape: DSMediaTile.Shape = .square) -> DSMediaTile {
        DSMediaTile(.sample(.one), title: title, caption: caption, shape: shape, accessibilityLabel: "Tile") {}
    }

    @Test func aTileWithoutWordsIsItsPicture() throws {
        #expect(try picture(tile(), width: 160).height == 160)
        #expect(try picture(tile(nil, nil, .wide), width: 160).height == 90)
        #expect(try picture(tile(nil, nil, .circle), width: 160).height == 160)
    }

    @Test func aTilesWordsAreCutUnlessTextIsLarge() throws {
        let long = "Every walk that ends at a harbour with a late ferry home and a hut"
        func height(_ lines: String, _ size: DynamicTypeSize) throws -> Int {
            try picture(tile(long).environment(\.dynamicTypeSize, size), width: 120, theme: theme.overriding("mediaTile", ["titleLines": lines])).height
        }
        let line = try height("two", .large) - height("one", .large)
        #expect(line > 0)
        #expect(try height("two", .xxxLarge) > height("two", .large) + line)
        #expect(try height("two", .xxxLarge) == height("one", .xxxLarge))
    }

    @Test func aPillOfAPictureCountsAsLarge() throws {
        func rounded(_ radius: String) throws -> CGImage { try picture(tile(), width: 160, theme: theme.overriding("mediaTile", ["pictureRadius": radius])) }
        #expect(try !differ(rounded("full"), rounded("lg")))
        #expect(try differ(rounded("full"), picture(tile(nil, nil, .circle), width: 160)))
        // Every other one is drawn as it is, also a rounder one.
        #expect(try differ(rounded("xl"), rounded("lg")))
    }

    // MARK: Mini Player

    private func player(_ actions: [DSGlyph], subtitle: String? = "Low Tide Club", progress: Double? = 0.3) -> DSMiniPlayer {
        DSMiniPlayer("Night Ferry", subtitle: subtitle, source: .sample(.six), progress: progress, actions: actions.map { DSMiniPlayerAction($0, label: "Do") {} }) {}
    }

    private let strip: [String: String] = ["pictureSize": "controlMd", "padding": "sm", "gap": "sm", "actionSize": "touch"]

    /// The width at which the words still have 96 beside `count` actions.
    private func least(_ count: CGFloat) -> CGFloat {
        theme.size.controlMd + 2 * theme.space.sm + 2 * theme.space.sm + 96 + count * theme.size.touch
    }

    @Test func actionsGiveWayFromTheEndButNotTheLast() throws {
        let theme = theme.overriding("miniPlayer", strip), all: [DSGlyph] = [.devices, .plusCircle, .play]
        func looks(_ width: CGFloat, like glyphs: [DSGlyph]) throws -> Bool {
            try !differ(picture(player(all), width: width, theme: theme), picture(player(glyphs), width: width, theme: theme))
        }
        #expect(try !looks(least(3), like: [.devices, .play]))
        #expect(try looks(least(3) - 1, like: [.devices, .play]))
        #expect(try !looks(least(2), like: [.play]))
        #expect(try looks(least(2) - 1, like: [.play]))
    }

    @Test func aStripIsAsTallAsItsPictureAndPadding() throws {
        let theme = theme.overriding("miniPlayer", strip)
        #expect(try picture(player([.play]), width: 320, theme: theme).height == Int(theme.size.controlMd + 2 * theme.space.sm))
    }

    @Test func aSubtitleThatIsTooTallGoes() throws {
        func strip(_ subtitle: String?, _ height: String) throws -> CGImage {
            let settings = self.strip.merging(["pictureSize": height, "padding": "none"]) { $1 }
            return try picture(player([.play], subtitle: subtitle), width: 320, theme: theme.overriding("miniPlayer", settings))
        }
        #expect(try differ(strip("Low Tide Club", "controlLg"), strip(nil, "controlLg")))
        // As tall as one line.
        #expect(try !differ(strip("Low Tide Club", "iconMd"), strip(nil, "iconMd")))
    }

    @Test func aProgressOfNoneDrawsNoBarAndMovesNothing() throws {
        let none = try picture(player([.play], progress: nil), width: 320), some = try picture(player([.play], progress: 0), width: 320)
        #expect(try none.height == some.height && differ(none, some))
    }

    @Test(arguments: ["fill", "pictureSize", "pictureRadius", "actionSize", "padding", "gap", "progress", "progressTrack", "progressColor"])
    func everySettingOfAStripDraws(key: String) throws {
        // Its accent is not its primary colour, and its surfaces differ.
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("linear"))).overriding("miniPlayer", strip)
        let words = ["pictureSize": ["controlSm", "controlLg"], "pictureRadius": ["none", "lg"], "actionSize": ["controlSm", "touch"], "padding": ["xs", "lg"], "gap": ["xs", "lg"]]
        let values = try words[key] ?? #require(theme.library.catalog.component("miniPlayer")?.settings[key]?.options)
        let pictures = try values.map { try picture(player([.devices, .play]), width: 320, theme: theme.overriding("miniPlayer", [key: $0])) }
        for (index, picture) in pictures.enumerated() {
            for other in pictures[(index + 1)...] { #expect(try differ(picture, other), "\(key)") }
        }
    }
}
