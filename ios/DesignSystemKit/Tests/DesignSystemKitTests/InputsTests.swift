import Foundation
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
