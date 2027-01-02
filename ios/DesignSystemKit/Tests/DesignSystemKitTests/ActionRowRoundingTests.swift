import SwiftUI
import Testing
@testable import DesignSystemKit

/// An Action Row at widths that are no whole points. The words are boxes of a known width, so nothing here depends on a font.
@MainActor
struct ActionRowRoundingTests {
    private final class Seen {
        var buttons: [CGFloat] = [0, 0, 0], words: [CGFloat] = [0, 0, 0]
        var menu: CGFloat = 0, height: CGFloat = 0, placed: CGFloat = 0
    }

    /// Hands on what it is told, and says how large it was placed and what it was offered.
    private struct Watched: Layout {
        nonisolated(unsafe) let tell: (CGRect, CGFloat?) -> Void

        func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize { subviews[0].sizeThatFits(proposal) }

        func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
            tell(bounds, proposal.width)
            subviews[0].place(at: bounds.origin, proposal: proposal)
        }
    }

    private struct Row: View {
        let words: [CGFloat]
        let seen: Seen

        var body: some View {
            Watched(tell: { bounds, _ in seen.height = bounds.height }) {
                DSActionRow {
                    Watched(tell: { bounds, _ in seen.buttons[0] = bounds.width; seen.placed = max(seen.placed, bounds.maxY) }) {
                        DSElasticHalves(gap: 0) {
                            word(0, least: 44)
                            Watched(tell: { bounds, _ in seen.menu = bounds.width }) { Color.clear.frame(minWidth: 36, idealWidth: 44, maxWidth: .infinity) }
                        }
                    }
                    button(1)
                    button(2)
                }
            }
        }

        private func button(_ index: Int) -> some View {
            Watched(tell: { bounds, _ in seen.buttons[index] = bounds.width; seen.placed = max(seen.placed, bounds.maxY) }) { word(index, least: 0) }
        }

        private func word(_ index: Int, least: CGFloat) -> some View {
            Watched(tell: { _, offered in seen.words[index] = offered ?? .infinity }) { Color.clear.frame(width: words[index], height: 40) }
                .modifier(DSSideRoom(usual: 16, least: least))
        }
    }

    private func drawn(_ words: [CGFloat], room: CGFloat, scale: CGFloat) -> Seen {
        let seen = Seen(), theme = DSTheme(style: DSLibrary.shared.defaultStyle).overriding("button", ["padX": "lg"])
        let renderer = ImageRenderer(content: Row(words: words, seen: seen).frame(width: room).environment(\.displayScale, scale).drawnStill(in: theme))
        renderer.scale = scale
        _ = renderer.cgImage
        return seen
    }

    /// The widths of the buttons and of the arrow half by the rule in the spec, from the words alone. Nil where one line is not enough.
    private func expected(_ words: [CGFloat], _ room: CGFloat) -> (buttons: [CGFloat], menu: CGFloat)? {
        let words = words.map { ($0 - 0.05).rounded(.up) }
        for (pad, menu) in [(16, 44), (12, 44), (10, 44), (10, 36)] as [(CGFloat, CGFloat)] {
            let buttons = [max(44, words[0] + 2 * pad) + menu, words[1] + 2 * pad, words[2] + 2 * pad]
            if buttons.reduce(16, +) <= room { return (buttons, menu) }
        }
        return nil
    }

    @Test func theSideRoomHereIsThatOfTheCases() {
        let button = DSTheme(style: DSLibrary.shared.defaultStyle).overriding("button", ["padX": "lg"]).component("button")
        #expect((button.between("padX") ?? button.space("padX")) == 16)
    }

    /// Cases 35 and 36 of the shared list.
    @Test(arguments: [(220, [80, 56, 68], 36), (228, [88, 56, 68], 44)] as [(CGFloat, [CGFloat], CGFloat)])
    func aShortWordKeepsATouchAndItsArrowHalf(room: CGFloat, buttons: [CGFloat], menu: CGFloat) {
        let seen = drawn([16, 36, 48], room: room, scale: 2)
        #expect(seen.buttons == buttons && seen.menu == menu && seen.height == 40)
    }

    /// Every width from 320 to 180, a pixel at a time, and a hair under each: on one line down to the break, and then on two.
    @Test(arguments: [CGFloat(2), 3]) func everyPixelHasItsStep(scale: CGFloat) {
        let pixel = 1 / scale
        var count = 0, wrong: [String: [String]] = [:]
        for words in [[50, 50, 80], [50 + pixel, 49 + pixel, 80 - pixel], [16, 36, 48], [20 + pixel, 60, 90 - pixel], [3, 30, 30]] as [[CGFloat]] {
            for step in stride(from: 320 * scale, through: 180 * scale, by: -1) {
                let whole = step * pixel, rule = expected(words, (whole + 0.05).rounded(.down))
                for hair in [0, 0.001, 0.1] as [CGFloat] {
                    let seen = drawn(words, room: whole - hair, scale: scale), place = "\(words) at \(whole) less \(hair): \(seen.buttons), menu \(seen.menu)"
                    count += 1
                    if zip(seen.words, words).contains(where: { $0 < $1 - 0.001 }) { wrong["cut", default: []].append(place) }
                    if abs(seen.placed - seen.height) > 0.001 { wrong["placed in other lines than it has room for", default: []].append(place) }
                    if let rule {
                        if seen.buttons != rule.buttons || seen.menu != rule.menu || seen.height != 40 { wrong["another step, less \(hair)", default: []].append(place + ", not \(rule)") }
                    } else if seen.height == 40 { wrong["no break", default: []].append(place) }
                }
            }
        }
        print("ROWWIDTHS \(count) at \(scale)x")
        #expect(count > 1000)
        for (fault, places) in wrong { Issue.record("\(fault): \(places.count), such as \(places.prefix(3))") }
    }
}
