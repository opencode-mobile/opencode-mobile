import SwiftUI
import Testing
@testable import DesignSystemKit

@MainActor
struct TopBarTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle).overriding("topBar", ["actionFill": "tonal", "fill": "bg"])
    private let more = DSBarAction(.more, label: "More") {}
    private let add = DSBarAction(.plus, label: "Add") {}
    private let save = DSBarAction(.check, label: "Save", emphasis: .primary) {}

    @Test func actionSizeIsTheSizeOfACircle() throws {
        #expect(try fill([more], ["actionSize": "controlMd"]) == CGSize(width: theme.size.controlMd, height: theme.size.controlMd))
        #expect(try fill([more], ["actionSize": "touch"]) == CGSize(width: theme.size.touch, height: theme.size.touch))
    }

    @Test func joinedActionsShareACapsule() throws {
        let size = theme.size.touch
        #expect(try fill([add, more], ["actionSize": "touch", "actionGroup": "joined"]) == CGSize(width: 2 * size, height: size))
        #expect(try fill([more], ["actionSize": "touch", "actionGroup": "joined"]) == CGSize(width: size, height: size))
        #expect(try fill([add, more], ["actionSize": "touch"]) == CGSize(width: 2 * size + theme.space.sm, height: size))
    }

    @Test func aPrimaryActionStaysOutOfTheCapsule() throws {
        let words = ["actionSize": "touch", "actionGroup": "joined"]
        let size = theme.size.touch
        #expect(try fill([more, save], words).width == 2 * size + theme.space.sm)
        #expect(try fill([add, more, save], words).width == 3 * size + theme.space.sm)
        // The others join even around it.
        #expect(try fill([add, save, more], words).width == 3 * size + theme.space.sm)
    }

    @Test func plainButtonsIgnoreTheSizeAndGroup() throws {
        let plain = try picture([add, more], ["actionFill": "ghost"])
        #expect(try !picturesDiffer(plain, picture([add, more], ["actionFill": "ghost", "actionSize": "touch", "actionGroup": "joined"])))
    }

    /// The line lies inside the shape, so sizes stay the same, and a plain button has no shape to line.
    @Test(arguments: ["separate", "joined"])
    func anActionStrokeKeepsTheSize(group: String) throws {
        let words = ["actionSize": "touch", "actionGroup": group], lined = words.merging(["actionStroke": "thick"]) { $1 }
        #expect(try fill([add, more], words) == fill([add, more], lined))
        #expect(try picturesDiffer(picture([add, more], words), picture([add, more], lined)))
        let plain = ["actionFill": "ghost"]
        #expect(try !picturesDiffer(picture([more], plain), picture([more], plain.merging(["actionStroke": "thick"]) { $1 })))
        #expect(try !picturesDiffer(picture([save], words), picture([save], lined)), "a primary action has no line")
    }

    // MARK: A collapsed large title

    private static let long = "Neighbourhood walks by the water"

    private func collapsed(
        _ title: String?, room: CGFloat, subtitle: String? = nil, status: DSStatusLabel.Tone? = nil, size: DSTopBar.Size = .large
    ) throws -> CGImage {
        // Between the sides: the page margins, and a circle with its gap at each end.
        let width = room + 2 * (theme.space.screen + theme.size.touch + theme.space.sm)
        let theme = theme.overriding("topBar", ["actionSize": "touch", "titleAlign": "start"])
        let bar = DSTopBar(title, subtitle: subtitle, status: status, size: size, leading: .back, isScrolled: true, actions: [more])
        return try #require(ImageRenderer(
            content: bar.frame(width: width).background(theme.colors.bg).environment(\.dsTheme, theme)
        ).cgImage)
    }

    private func showsTitle(
        _ title: String, room: CGFloat, subtitle: String? = nil, status: DSStatusLabel.Tone? = nil, size: DSTopBar.Size = .large
    ) throws -> Bool {
        let bar = try collapsed(title, room: room, subtitle: subtitle, status: status, size: size), empty = try collapsed(nil, room: room, size: size)
        guard bar.height == empty.height else { return true }
        return try picturesDiffer(#require(bar.dataProvider?.data) as Data, #require(empty.dataProvider?.data) as Data)
    }

    private func width(_ words: String) throws -> CGFloat {
        let text = Text(words).dsTextStyle(theme.component("topBar").text("titleText")).fixedSize().environment(\.dsTheme, theme)
        return try CGFloat(#require(ImageRenderer(content: text).cgImage).width)
    }

    @Test func aCollapsedTitleShowsWhenTwelveCharactersFit() throws {
        let needed = try width(Self.long.prefix(12) + "…")
        #expect(try showsTitle(Self.long, room: needed + 2))
        #expect(try !showsTitle(Self.long, room: needed - 3))
        #expect(try !showsTitle(Self.long, room: needed - 3, subtitle: "Three stops"), "nor its subtitle")
    }

    @Test func aShortCollapsedTitleShowsOnlyWhole() throws {
        let needed = try width("Recipients")
        #expect(try showsTitle("Recipients", room: needed + 2))
        #expect(try !showsTitle("Recipients", room: needed - 3))
    }

    @Test func otherTitlesAlwaysShow() throws {
        #expect(try showsTitle(Self.long, room: 60, status: .success))
        #expect(try showsTitle(Self.long, room: 60, size: .regular))
    }

    @Test func aHiddenTitleKeepsTheHeight() throws {
        #expect(try collapsed(Self.long, room: 60, subtitle: "Three stops").height == collapsed(Self.long, room: 400, subtitle: "Three stops").height)
    }

    /// The extent of everything the bar draws on its page colour.
    private func fill(_ actions: [DSBarAction], _ words: [String: String]) throws -> CGSize {
        let image = try #require(render(actions, words))
        let data = try #require(image.dataProvider?.data) as Data
        let length = image.bitsPerPixel / 8
        let page = Array(data[0 ..< length])
        var bounds = CGRect.null
        for y in 0 ..< image.height {
            for x in 0 ..< image.width {
                let start = y * image.bytesPerRow + x * length
                if Array(data[start ..< start + length]) != page { bounds = bounds.union(CGRect(x: x, y: y, width: 1, height: 1)) }
            }
        }
        return bounds.size
    }

    private func picture(_ actions: [DSBarAction], _ words: [String: String]) throws -> Data {
        try #require(render(actions, words)?.dataProvider?.data) as Data
    }

    private func render(_ actions: [DSBarAction], _ words: [String: String]) -> CGImage? {
        let theme = theme.overriding("topBar", words)
        return ImageRenderer(
            content: DSTopBar(actions: actions).frame(width: 320).background(theme.colors.bg).environment(\.dsTheme, theme)
        ).cgImage
    }
}
