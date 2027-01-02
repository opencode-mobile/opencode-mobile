import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Buttons that tighten before they take a second line.
@MainActor
struct ActionRowTests {
    // MARK: The plan

    /// Words of 50, 50 and 80: a Split Button whose arrow half is 44, then two Buttons.
    private static let steps: [[CGFloat]] = [[126, 82, 112], [118, 74, 104], [114, 70, 100], [106, 70, 100]]

    private func plan(_ room: CGFloat, fit: DSActionRowPlan.Fit = .tighten, overflow: DSActionRowPlan.Overflow = .share) -> DSActionRowPlan {
        DSActionRowPlan(steps: Self.steps, room: room, gap: 8, fit: fit, overflow: overflow)
    }

    @Test func eachStepHoldsToItsLastPoint() {
        for (step, least) in [(0, 336), (1, 312), (2, 300), (3, 292)] as [(Int, CGFloat)] {
            #expect(plan(least).lines == [0 ..< 3] && plan(least).widths == Self.steps[step])
            #expect(plan(least - 1).widths != Self.steps[step])
        }
    }

    @Test func twoLinesAreFilled() {
        #expect(plan(291) == plan(291, fit: .tighten) && plan(291).lines == [0 ..< 2, 2 ..< 3])
        #expect(plan(291).widths == [141.5, 141.5, 291])
        #expect(plan(335, fit: .wrap).widths == [163.5, 163.5, 335], "without a step between")
        #expect(plan(336, fit: .wrap).lines == [0 ..< 3])
        #expect(plan(216, fit: .wrap).widths == [126, 82, 216] && plan(215, fit: .wrap).lines.count == 3, "the shared line does not tighten either")
        #expect(plan(291, overflow: .stack) == DSActionRowPlan(steps: [[300, 300, 300]], room: 291, gap: 8))
    }

    @Test func aLongOneTakesWhatItNeedsAndTheOthersTheRest() {
        #expect(plan(240).widths == [126, 106, 240])
        // The shared line tightens as one line does.
        for (step, least) in [(0, 216), (1, 200), (2, 192), (3, 184)] as [(Int, CGFloat)] {
            #expect(plan(least).lines.count == 2 && Array(plan(least).widths.prefix(2)) == Array(Self.steps[step].prefix(2)), "step \(step)")
        }
        #expect(plan(183).lines == [0 ..< 1, 1 ..< 2, 2 ..< 3] && plan(183).widths == [183, 183, 183])
    }

    @Test func aPartOfAPointIsNoPoint() {
        #expect(DSActionRowPlan.whole(52.02) == 52 && DSActionRowPlan.whole(52.06) == 53 && DSActionRowPlan.whole(52) == 52)
        #expect(plan(335.96).widths == Self.steps[0] && plan(335.9).widths == Self.steps[1])
        // Less than half a pixel is none either, and a pixel is one.
        for scale in [2, 3] as [CGFloat] {
            func widths(_ room: CGFloat) -> [CGFloat] { DSActionRowPlan(steps: Self.steps, room: room, gap: 8, pixel: 1 / scale).widths }
            #expect(widths(335.9) == Self.steps[0] && widths(336 - 1 / scale) == Self.steps[1])
        }
    }

    @Test func oneTwoOrFourActions() {
        #expect(DSActionRowPlan(steps: [[90], [80]], room: 89, gap: 8).widths == [80] && DSActionRowPlan(steps: [[90], [80]], room: 79, gap: 8).widths == [79])
        #expect(DSActionRowPlan(steps: [[90]], room: 300, gap: 8) == DSActionRowPlan(steps: [[90], [80]], room: 300, gap: 8))
        #expect(DSActionRowPlan(steps: [[200, 180]], room: 300, gap: 8).widths == [300, 300])
        #expect(DSActionRowPlan(steps: [[150, 60, 60, 60]], room: 316, gap: 8).widths == [150, 75, 75, 316])
    }

    // MARK: What is drawn

    private final class Places { var sizes: [CGSize] = [] }

    /// Writes down how large the actions are placed in the row. Where they stand is read from the picture.
    private struct Watched: Layout {
        let index: Int
        nonisolated(unsafe) let places: Places

        func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize { subviews[0].sizeThatFits(proposal) }

        func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
            places.sizes[index] = bounds.size
            subviews[0].place(at: bounds.origin, proposal: proposal)
        }
    }

    private struct Row: View {
        let words: [String], loading: Int?
        let places: Places

        var body: some View {
            DSActionRow {
                Watched(index: 0, places: places) {
                    DSSplitButton(words[0], emphasis: .secondary, size: .medium, maxLines: 1, menuAccessibilityLabel: "More", isLoading: loading == 0, isMenuOpen: .constant(false)) {}
                }
                Watched(index: 1, places: places) { DSButton(words[1], emphasis: .secondary, size: .medium, maxLines: 1, isLoading: loading == 1) {} }
                Watched(index: 2, places: places) { DSButton(words[2], size: .medium, maxLines: 1, isLoading: loading == 2) {} }
            }
        }
    }

    private static let words = ["Ablehnen", "Immer", "Einmal erlauben"]

    private func theme(_ id: String = "opencode") throws -> DSTheme { try DSTheme(style: #require(DSLibrary.shared.style(id))) }

    @discardableResult
    private func drawn(_ words: [String] = words, room: CGFloat, loading: Int? = nil, in theme: DSTheme, _ places: Places, rightToLeft: Bool = false) throws -> CGImage {
        places.sizes = Array(repeating: .zero, count: 3)
        return try picture(
            Row(words: words, loading: loading, places: places).frame(width: room).environment(\.layoutDirection, rightToLeft ? .rightToLeft : .leftToRight), theme: theme
        )
    }

    private func widths(_ room: CGFloat, in theme: DSTheme, words: [String] = words) throws -> [CGFloat] {
        let places = Places()
        try drawn(words, room: room, in: theme, places)
        return places.sizes.map(\.width)
    }

    /// Where something is drawn on the line `y` from the top, in points.
    private func runs(_ image: CGImage, y: Int) throws -> [Range<Int>] {
        let width = image.width, context = try #require(CGContext(
            data: nil, width: width, height: image.height, bitsPerComponent: 8, bytesPerRow: width * 4,
            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: image.height))
        let bytes = try #require(context.data).assumingMemoryBound(to: UInt8.self)
        var found: [Range<Int>] = []
        for x in 0 ..< width where bytes[(y * width + x) * 4 + 3] > 0 {
            if let last = found.last, last.upperBound == x { found[found.count - 1] = last.lowerBound ..< x + 1 } else { found.append(x ..< x + 1) }
        }
        return found
    }

    @Test(arguments: DSLibrary.shared.styles.map(\.id)) func theButtonsTakeTheirSteps(id: String) throws {
        let theme = try theme(id), usual = try widths(900, in: theme), needed = usual.reduce(16, +)
        #expect(usual.allSatisfy { $0 == $0.rounded() })
        #expect(try widths(needed, in: theme) == usual)
        let button = theme.component("button"), padX = button.between("padX") ?? button.space("padX")
        guard padX > 12 else { return }
        let saved = 2 * (padX - 12)
        #expect(try widths(needed - 1, in: theme) == usual.map { $0 - saved }, "the first step")
        #expect(try widths(needed - 3 * saved, in: theme) == usual.map { $0 - saved })
        let two = try widths(240, in: theme)
        #expect(two[2] == 240 && two[0] + 8 + two[1] == 240 && two[0] >= usual[0] - 2 * (padX - 10) - 8)
    }

    @Test func theArrowHalfIsTheLastToGive() throws {
        let theme = try theme(), usual = try widths(900, in: theme), needed = usual.reduce(16, +) - 36
        #expect(try widths(needed, in: theme) == usual.map { $0 - 12 })
        #expect(try widths(needed - 1, in: theme) == [usual[0] - 20, usual[1] - 12, usual[2] - 12])
        #expect(try widths(needed - 8, in: theme) == [usual[0] - 20, usual[1] - 12, usual[2] - 12])
        #expect(try widths(needed - 9, in: theme)[2] == needed - 9)
    }

    @Test func aStyleThatIsTightAlreadyGoesToTwoLines() throws {
        let theme = try theme().overriding("button", ["padX": "sm"]).overriding("splitButton", ["padX": "sm"])
        let usual = try widths(900, in: theme), needed = usual.reduce(16, +)
        #expect(try widths(needed - 8, in: theme) == [usual[0] - 8, usual[1], usual[2]], "only the arrow half is left to give")
        #expect(try widths(needed - 9, in: theme)[2] == needed - 9)
    }

    @Test func aSpinnerMovesNothing() throws {
        let theme = try theme(), rest = Places(), busy = Places()
        for room in [600, 354, 327, 240] as [CGFloat] {
            let still = try drawn(room: room, in: theme, rest)
            for index in 0 ..< 3 {
                let spinning = try drawn(room: room, loading: index, in: theme, busy)
                #expect(busy.sizes == rest.sizes, "\(index) at \(room)")
                #expect(try picturesDiffer(#require(still.dataProvider?.data) as Data, #require(spinning.dataProvider?.data) as Data), "\(index) at \(room)")
            }
        }
    }

    /// 139, 75 and 138 wide in the system's font, so the places are worked out from the widths.
    @Test(arguments: [false, true]) func theFirstStandsAtTheStartAndTheOthersAtTheEnd(rightToLeft: Bool) throws {
        let theme = try theme(), places = Places()
        func mirrored(_ ranges: [Range<Int>], _ room: Int) -> [Range<Int>] { rightToLeft ? ranges.map { room - $0.upperBound ..< room - $0.lowerBound }.reversed() : ranges }
        for room in [600, 327] {
            let image = try drawn(room: CGFloat(room), in: theme, places, rightToLeft: rightToLeft), widths = places.sizes.map { Int($0.width) }
            #expect(image.width == room && image.height == 40)
            let last = room - widths[2], middle = last - 8 - widths[1]
            #expect(try runs(image, y: 20) == mirrored([0 ..< widths[0], middle ..< middle + widths[1], last ..< room], room), "\(room)")
        }
        let image = try drawn(room: 240, in: theme, places, rightToLeft: rightToLeft), first = Int(places.sizes[0].width)
        #expect(image.height == 88)
        #expect(try runs(image, y: 20) == mirrored([0 ..< first, first + 8 ..< 240], 240))
        #expect(try runs(image, y: 68) == [0 ..< 240])
    }

    @Test func outsideARowNothingIsDifferent() throws {
        let theme = try theme()
        func width(_ view: some View) throws -> Int { try picture(view, theme: theme).width }
        let button = DSButton("Immer", size: .medium, maxLines: 1) {}, alone = try width(button.fixedSize())
        #expect(try width(button.frame(maxWidth: 400)) == alone)
    }
}
