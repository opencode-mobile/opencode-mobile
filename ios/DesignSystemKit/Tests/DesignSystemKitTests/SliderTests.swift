import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// A slider whose steps are dots, whose track ends under its thumb, and whose thumb is not in its colour.
@MainActor
struct SliderTests {
    private func theme(_ settings: [String: String] = [:], _ between: [String: Any] = [:], dark: Bool = false, red: DSColorRole...) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(["components": ["slider": ["stroke": "none"].merging(settings) { $1 }], "between": ["slider": between]]), dark: dark)
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    private func slider(_ value: Double = 0, defaultStep: Int? = nil) -> DSSlider {
        DSSlider(value: .constant(value), kind: .stepped, steps: 5, defaultStep: defaultStep, accessibilityLabel: "")
    }

    private func ink(_ slider: DSSlider, _ theme: DSTheme) throws -> CGRect { try red(picture(slider, width: 200, theme: theme)) }

    @Test func aTrackEndsAtTheEdgeOrUnderTheThumb() throws {
        func track(_ ends: String) throws -> CGRect { try ink(slider(1), theme(["trackEnds": ends, "trackColor": "borderSoft", "color": "primary", "tick": "dot"], ["thumb": 24], red: .borderSoft, .primary)) }
        #expect(try track("edge").minX == 0 && track("thumb").minX == 2, "half of a thumb 4 wide")
        #expect(try ink(slider(0), theme(["trackColor": "borderSoft"], red: .borderSoft)).width > 100)
    }

    @Test func theDotsUpToTheThumbTakeItsColour() throws {
        func passed(_ value: Double, _ setting: String) throws -> CGRect {
            let theme = try theme(["tick": "dot", "tickPassed": setting, "trackEnds": "thumb", "color": "text", "thumbFill": "bg"], ["tick": 12], red: .border)
            return try ink(slider(value), theme)
        }
        #expect(try passed(0.5, "plain").minX < 20 && passed(0.5, "color").minX > 90, "the rest keep the colour of the line")
    }

    @Test func theDefaultStepIsLargerOrFainter() throws {
        func tall(_ step: Int?) throws -> CGFloat {
            try ink(slider(0, defaultStep: step), theme(["tick": "dot", "trackEnds": "thumb", "thumbFill": "bg"], ["tick": 6, "tickDefault": 12, "thumb": 4], red: .border)).height
        }
        #expect(try tall(nil) < 8 && tall(2) == 12)
        let faint = try theme(["tick": "dot", "defaultMark": "faint"], red: .glyphFaint)
        #expect(try ink(slider(0), faint).isNull && !ink(slider(0, defaultStep: 2), faint).isNull)
    }

    @Test func theFaintStepHasAColourOfItsOwn() throws {
        let faint = try theme(["tick": "dot", "defaultMark": "faint", "defaultMarkColor": "textFaint"], red: .textFaint)
        #expect(try !ink(slider(0, defaultStep: 2), faint).isNull)
    }

    @Test func aDisabledSliderFadesOrStaysAsItIs() throws {
        func fades(_ look: String) throws -> Bool {
            let theme = try theme(["disabledLook": look])
            return try differ(picture(slider(0.5), width: 200, theme: theme), picture(slider(0.5).disabled(true), width: 200, theme: theme))
        }
        #expect(try fades("fade") && !fades("plain"))
    }

    /// The ground of a page is lost on a dark one.
    @Test func aThumbInTheColourOfThePageIsInkInTheDark() throws {
        func thumb(_ role: DSColorRole, dark: Bool) throws -> CGRect { try ink(slider(1), theme(["thumbFill": "surface", "color": "primary"], dark: dark, red: role)) }
        #expect(try !thumb(.surface, dark: false).isNull && thumb(.surface, dark: true).isNull)
        #expect(try !thumb(.text, dark: true).isNull && thumb(.text, dark: false).isNull)
    }

    @Test func aSliderCanDrawInTheColourOfTheText() throws {
        #expect(try !ink(slider(1), theme(["color": "text"], red: .text)).isNull && ink(slider(1), theme(["color": "primary"], red: .text)).isNull)
    }
}
