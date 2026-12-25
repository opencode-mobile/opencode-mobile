import SwiftUI
import Testing
@testable import DesignSystemKit

struct SliderScaleTests {
    @Test func stepsCountBothEnds() {
        let values = [0.0, 0.1, 0.13, 0.5, 0.9, 1].map { DSSliderScale.value(at: $0, in: 0 ... 100, steps: 5) }
        #expect(values == [0, 0, 25, 50, 100, 100])
    }

    @Test func staysInsideTheRange() {
        #expect(DSSliderScale.value(at: -1, in: 10 ... 20, steps: nil) == 10)
        #expect(DSSliderScale.value(at: 2, in: 10 ... 20, steps: nil) == 20)
        #expect(DSSliderScale.fraction(of: 25, in: 10 ... 20) == 1)
        #expect(DSSliderScale.fraction(of: 15, in: 10 ... 20) == 0.5)
        #expect(DSSliderScale.fraction(of: 10, in: 10 ... 10) == 0)
    }
}

@MainActor
struct InputRendererTests {
    /// Every renderer a shipped style names for an input has a drawing.
    @Test func shippedInputRenderersAreRegistered() throws {
        let fill = DSTheme(style: DSLibrary.shared.defaultStyle).fill(.solid)
        let toggle = DSSwitchConfiguration(isOn: true, isPressed: false, isFocused: false, onFill: fill, radius: 0, stroke: 0, thumb: .inset)
        let slider = DSSliderConfiguration(
            fraction: 0.5, steps: nil, isDragging: false, isFocused: false, fill: fill,
            track: 4, radius: 0, thumb: .bar, thumbWidth: 4, stroke: 0
        )
        var count = 0
        for style in DSLibrary.shared.styles {
            let theme = DSTheme(style: style)
            if let key = theme.component("switch").renderer {
                #expect(DSRenderers.view(key, toggle) != nil, "\(key)")
                count += 1
            }
            if let key = theme.component("slider").renderer {
                #expect(DSRenderers.view(key, slider) != nil, "\(key)")
                count += 1
            }
        }
        #expect(count == 4)
    }
}
