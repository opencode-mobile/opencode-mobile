import SwiftUI
import Testing
@testable import DesignSystemKit

/// "Sizes between two steps" in the spec.
@MainActor
struct BetweenSizeTests {
    private func theme(_ between: [String: Any], looks: [String: [String: [String: String]]] = [:]) throws -> DSTheme {
        try DSTheme(style: testStyle(["between": between, "looks": looks]))
    }

    @Test func aLookHasItsOwnSizeAndGoesFirst() throws {
        let looks = ["button": ["test.low": ["padX": "xl"], "test.step": ["heightCompact": "controlLg"], "quiet": ["padX": "sm"]]]
        let theme = try theme(["button": ["heightCompact": 41, "test.low": ["heightCompact": 39], "strong": ["heightCompact": 40]]], looks: looks)
        func height(_ look: DSButtonLook?) -> CGFloat? { theme.component("button", look: look).between("heightCompact") }
        #expect(height(nil) == 41 && height(.own("test.low")) == 39 && height(.quiet) == 41)
        #expect(height(.own("test.step")) == nil, "a step of the look")
        #expect(height(.strong) == 41, "a look the style does not define")
        #expect(try self.theme([:]).component("button").between("heightCompact") == nil)
    }

    /// Every shipped size lies between its ends, and a name the catalogue does not have is a mistake.
    @Test func shippedSizesLieBetweenTheirEnds() throws {
        var count = 0
        for style in DSLibrary.shared.styles {
            for (id, sizes) in style.between {
                let ends = try #require(DSLibrary.shared.catalog.component(id)?.between)
                for (key, units) in [sizes.sizes].flatMap(\.self) + sizes.looks.values.flatMap(\.self) {
                    let units = units, range = try #require(ends[key]).map { end -> CGFloat in
                        switch end {
                        case let .units(value): value
                        case let .step(name) where key == "radius": DSRadiusStep(rawValue: name).map { style.shape[$0] } ?? .nan
                        case let .step(name): DSSizeStep(rawValue: name).map { style.size[$0] } ?? DSSpaceStep(rawValue: name).map { style.spacing[$0] } ?? DSTextRole(rawValue: name).map { style.typography[$0].size } ?? .nan
                        }
                    }
                    // Nothing at all is a size of its own where the lower end is 0, as `check` has it.
                    #expect((units > range[0] || (units == 0 && range[0] == 0)) && units < range[1], "\(style.id) \(id).\(key)")
                    count += 1
                }
            }
        }
        #expect(count >= 6)
    }

    @Test func aCompactButtonIsAsHighAsTheStyleSays() throws {
        let theme = try theme(["button": ["heightCompact": 39]])
        #expect(try picture(DSButton("Go", size: .compact) {}, theme: theme).height == 39)
        #expect(try picture(DSButton("Go") {}, theme: theme).height == Int(theme.size.controlLg))
    }

    @Test func theWordsOfAMiniButtonLieBetweenTwoRoles() throws {
        let theme = try theme(["button": ["textMini": 13]]), small = theme.type.labelSmall, large = theme.type.label
        let (text, growth) = try #require(theme.component("button").betweenText("textMini"))
        let part = (13 - small.size) / (large.size - small.size)
        #expect(text.size == 13 && text.weight == small.weight && text.family == small.family)
        #expect(abs(text.lineHeight - small.lineHeight - (large.lineHeight - small.lineHeight) * part) < 0.01)
        #expect(abs(growth - 13 / small.size) < 0.01)
        func button(_ theme: DSTheme, _ icon: DSGlyph? = nil) throws -> Int { try picture(DSButton("Harbour", size: .mini, leadingIcon: icon) {}, theme: theme).width }
        let plain = theme.sizing("button", [:])
        #expect(try button(theme) > button(plain))
        // With the glyph and the gap.
        let glyph = (DSIcon.miniSide * growth).rounded()
        #expect(try abs(CGFloat(button(theme, .plus) - button(theme)) - glyph - theme.space.xs) <= 1)
    }

    @Test func aSliderThumbHasNoGapRoundItWhenItIsSmall() throws {
        func height(_ units: CGFloat?) throws -> CGRect {
            let usual = try self.theme([:]).overriding("slider", ["track": "slim", "thumb": "round", "stroke": "none", "color": "accent"]), theme = usual.with(colors: usual.colors.replacing([.accent: .red, .bg: .red, .borderStrong: .white]), wash: nil)
            return try red(picture(DSSlider(value: .constant(0.5), accessibilityLabel: ""), width: 200, theme: units.map { theme.sizing("slider", ["thumb": $0]) } ?? theme))
        }
        let small = try height(9)
        #expect(small.height <= 10 && small.height >= 7, "\(small)")
        let gap = try self.theme([:]).space.xxs
        #expect(try abs(height(20).height - 20 - gap * 2) <= 1)
        #expect(try picture(DSSlider(value: .constant(0.5), accessibilityLabel: ""), width: 200, theme: theme(["slider": ["thumb": 9]])).height == 44, "the touch area")
    }
}
