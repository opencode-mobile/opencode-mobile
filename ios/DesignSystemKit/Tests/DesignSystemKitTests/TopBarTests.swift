import PictureComparison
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
            content: bar.frame(width: width).background(theme.colors.bg).drawnStill(in: theme)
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
        let text = Text(words).dsTextStyle(theme.component("topBar").text("titleText")).fixedSize().drawnStill(in: theme)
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
            content: DSTopBar(actions: actions).frame(width: 320).background(theme.colors.bg).drawnStill(in: theme)
        ).cgImage
    }

    // MARK: Buttons that grow with the text size

    /// The growth of the buttons gives way before a regular title is cut, as far as its first twelve characters need.
    @Test func theButtonsGrowLessBeforeTheTitleIsCut() throws {
        let theme = theme.overriding("topBar", ["actionSize": "touch", "titleAlign": "start"]), growth: CGFloat = 1.6, touch = theme.size.touch
        let title = try width(Self.long.prefix(12) + "…"), around = 2 * (theme.space.screen + theme.space.sm) + title
        let bare = DSTopBar(Self.long).frame(width: 600).drawnStill(in: theme)
        let rest = try CGFloat(#require(ImageRenderer(content: bare).cgImage).height) - theme.size.controlLg
        /// The width of a circle, from the height of the bar, which has a row of `controlLg` at least.
        func side(_ width: CGFloat, growth: CGFloat?, size: DSTopBar.Size = .regular) throws -> CGFloat {
            let bar = DSTopBar(Self.long, size: size, leading: .back, isScrolled: true, actions: [more])
            let view = bar.environment(\.dsIconGrowth, growth).frame(width: width).drawnStill(in: theme)
            return try CGFloat(#require(ImageRenderer(content: view).cgImage).height) - rest
        }
        let usual = theme.size.controlLg
        #expect(try side(around + 2 * touch, growth: nil) == usual)
        #expect(try abs(side(around + 2 * touch * growth + 4, growth: growth) - touch * growth) <= 1, "all of it beside the start of the title")
        for less in [4, 10, 16] as [CGFloat] {
            let room = touch * growth - less, side = try side(around + 2 * room + 2, growth: growth)
            #expect(side <= room + 2 && side >= room - 4, "as far as it needs: \(side) in \(room)")
        }
        #expect(try side(around + 2 * touch + 2, growth: growth) == usual, "never smaller than without growth")
        #expect(try side(around, growth: growth) == usual, "and then the title is cut")
        #expect(try abs(side(around, growth: growth, size: .large) - touch * growth) <= 1, "a collapsed large title goes away instead")
    }

    /// Folding gives its room to the page. One that would fit then went back to its start, where the title unfolded again.
    @Test func aPageThatIsHardlyTooLongComesToItsEnd() {
        for title in [69, 150, 260] as [CGFloat] {
            for extra in stride(from: CGFloat(1), through: 400, by: 1) {
                let low: CGFloat = 512, page = low + extra
                var isFolded = false, offset: CGFloat = 0, folds = 0
                var room: CGFloat { isFolded ? low + title : low }
                // A finger that goes on down the page, a few units at a time.
                for _ in 0 ..< 200 {
                    offset = min(offset + 5, max(0, page - room))
                    let next = DSLargeTitle.folds(isFolded, offset: offset, page: page, room: room, title: isFolded ? 0 : title, threshold: 8)
                    if next != isFolded { folds += 1 }
                    isFolded = next
                    offset = min(offset, max(0, page - room))
                }
                #expect(offset == page - room && folds <= 1, "\(extra) more, \(title)")
            }
        }
        #expect(!DSLargeTitle.folds(true, offset: 0, page: 900, room: 512, title: 0, threshold: 8), "back at its start")
        #expect(DSLargeTitle.folds(true, offset: 1, page: 520, room: 512, title: 0, threshold: 8), "folded until then")
        func folds(_ extra: CGFloat) -> Bool { DSLargeTitle.folds(false, offset: 20, page: 512 + 69 + extra, room: 512, title: 69, threshold: 8) }
        #expect(!folds(8) && folds(9), "more than `sm` longer")
    }

    @Test func theLargeTitleStaysWhenThePageSaysSo() throws {
        func height(isScrolled: Bool, keeps: Bool) throws -> Int {
            try DesignSystemKitTests.picture(DSTopBar("Kept for Winter", size: .large).environment(\.dsScreenIsScrolled, isScrolled).environment(\.dsKeepsLargeTitle, keeps), width: 320).height
        }
        let whole = try height(isScrolled: false, keeps: false)
        #expect(try height(isScrolled: true, keeps: true) == whole)
        #expect(try height(isScrolled: true, keeps: false) < whole)
        // Its line is drawn all the same.
        let base = try DSTheme(style: #require(DSLibrary.shared.style("opencode"))).overriding("topBar", ["rule": "thin"])
        let marked = base.with(colors: base.colors.replacing([.borderSoft: .red]), wash: nil)
        func line(_ isScrolled: Bool) throws -> CGRect {
            let bar = DSTopBar("Kept for Winter", size: .large).environment(\.dsScreenIsScrolled, isScrolled).environment(\.dsKeepsLargeTitle, isScrolled)
            return try red(DesignSystemKitTests.picture(bar, width: 320, theme: marked))
        }
        #expect(try line(true).width == 320 && line(false).isNull)
    }
}
