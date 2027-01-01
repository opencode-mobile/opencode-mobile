import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// A Split Button of one shape beside a Button: they differ in the menu's part alone.
@MainActor
struct SplitButtonTests {
    private static let words = "Leave the harbour"

    private func split(_ emphasis: DSSplitButton.Emphasis) -> DSSplitButton {
        DSSplitButton(Self.words, emphasis: emphasis, menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {}
    }

    private func button(_ emphasis: DSSplitButton.Emphasis) throws -> DSButton {
        try DSButton(Self.words, emphasis: #require(DSButton.Emphasis(rawValue: emphasis.rawValue))) {}
    }

    /// Both with room round them, so that a shadow and a shrunk edge are in the picture, cut before the Button's far corners.
    private func pair(_ emphasis: DSSplitButton.Emphasis, in theme: DSTheme, _ state: DSPreviewState? = nil, isEnabled: Bool = true) throws -> (split: CGImage, button: CGImage) {
        func drawn(_ view: some View) throws -> CGImage { try picture(view.dsPreviewState(state).disabled(!isEnabled).padding(12), theme: theme) }
        let split = try drawn(split(emphasis)), button = try drawn(button(emphasis))
        let place = CGRect(x: 0, y: 0, width: CGFloat(button.width) - 12 - CGFloat(button.height - 24) / 2 - 8, height: CGFloat(button.height))
        #expect(split.height == button.height)
        return try (#require(split.cropping(to: place)), #require(button.cropping(to: place)))
    }

    private func bytes(_ image: CGImage) throws -> Data {
        let context = try #require(CGContext(
            data: nil, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: image.width * 4,
            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        return try Data(bytes: #require(context.data), count: image.width * image.height * 4)
    }

    @Test(arguments: DSLibrary.shared.styles.map(\.id)) func itLooksLikeAButton(id: String) throws {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style(id)))
        for emphasis in DSSplitButton.Emphasis.allCases {
            for (state, isEnabled) in [(nil, true), (.pressed, true), (nil, false)] as [(DSPreviewState?, Bool)] {
                let pair = try pair(emphasis, in: theme, state, isEnabled: isEnabled), name = "\(emphasis) \(state.map { "\($0)" } ?? "rest") enabled: \(isEnabled)"
                if state == .pressed, theme.pressScale != 1 {
                    // Each shrinks to its own middle, so only the colours are the same.
                    let (one, two) = try (sRGB(pair.split), sRGB(pair.button)), y = pair.button.height / 2
                    #expect(abs(one(20, y).red - two(20, y).red) < 0.01 && abs(one(20, y).green - two(20, y).green) < 0.01 && abs(one(20, y).blue - two(20, y).blue) < 0.01, "\(name)")
                } else {
                    let (one, two) = try (bytes(pair.split), bytes(pair.button))
                    // A tint with two square corners is another path than one with none, which smooths a round end by a few levels.
                    if state == .pressed { #expect(zip(one, two).allSatisfy { abs(Int($0) - Int($1)) <= 8 }, "\(name)") } else { #expect(!picturesDiffer(one, two), "\(name)") }
                }
            }
        }
    }

    @Test func onlyTheHalfUnderTheFingerIsTintedAndTheWholeShrinks() throws {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode")))
        func drawn(_ half: DSSplitButtonHalf?) throws -> CGImage {
            try picture(split(.secondary).dsPreviewState(half == nil ? nil : .pressed).environment(\.dsPreviewHalf, half), theme: theme)
        }
        let rest = try drawn(nil), main = try drawn(.main), menu = try drawn(.menu)
        let y = rest.height / 2, end = rest.width - 8
        let (still, left, right) = try (sRGB(rest), sRGB(main), sRGB(menu))
        #expect(left(8, y).red < still(8, y).red - 0.05 && abs(left(end, y).red - still(end, y).red) < 0.01)
        #expect(right(end, y).red < still(end, y).red - 0.05 && abs(right(8, y).red - still(8, y).red) < 0.01)
        // The edge of the whole has gone inwards on both sides.
        #expect(try alpha(main, 0, y) < alpha(rest, 0, y) && alpha(main, rest.width - 1, y) < alpha(rest, rest.width - 1, y))
    }

    private func alpha(_ image: CGImage, _ x: Int, _ y: Int) throws -> UInt8 { try bytes(image)[(y * image.width + x) * 4 + 3] }

    @Test func aPressFadesAllOfItWhereTheStyleAsks() throws {
        let style = try #require(DSLibrary.shared.style("opencode")), theme = DSTheme(style: style).overriding("button", ["press": "fade"])
        func fill(_ state: DSPreviewState?) throws -> (Int, Int) -> DSColorValue { try sRGB(picture(split(.accent).dsPreviewState(state).environment(\.dsPreviewHalf, .main), theme: theme)) }
        let rest = try fill(nil), pressed = try fill(.pressed)
        #expect(abs(pressed(10, 24).blue / rest(10, 24).blue - 0.92) < 0.02)
    }

    /// An app with a keyboard focus system of its own gets each half, and can tell them apart.
    @Test func bothHalvesAreHandedToTheHost() throws {
        final class Heard { var activate: [() -> Void] = [] }
        nonisolated(unsafe) let heard = Heard()
        let hook = DSFocusHook(id: "test") { control, _, activate in
            heard.activate.append(activate)
            return control
        }
        var isOpen = false, actions = 0
        let button = DSSplitButton(Self.words, menuAccessibilityLabel: "More", isMenuOpen: Binding { isOpen } set: { isOpen = $0 }) { actions += 1 }
        _ = try picture(button.environment(\.dsFocusHook, hook), theme: DSTheme(style: #require(DSLibrary.shared.style("opencode"))))
        #expect(heard.activate.count == 2)
        heard.activate.first?()
        #expect(actions == 1 && !isOpen)
        heard.activate.last?()
        #expect(actions == 1 && isOpen)
    }
}
