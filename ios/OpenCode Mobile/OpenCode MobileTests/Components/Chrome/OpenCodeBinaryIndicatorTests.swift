import CoreGraphics
import Foundation
import Testing
@testable import OpenCode_Mobile

struct OpenCodeBinaryIndicatorTests {
    private let tolerance = 0.0001

    @Test func twentyOneDotsOnAThreeUnitGridAroundTheCentre() {
        let centers = OpenCodeBinaryGeometry.centers
        #expect(centers.count == 21)
        #expect(Set(centers.map { "\($0.x),\($0.y)" }).count == 21)
        for point in centers {
            let x = (point.x - 8) / 3
            let y = (point.y - 8) / 3
            #expect(x == x.rounded() && y == y.rounded())
            #expect(x * x + y * y <= 5)
        }
        // The corners of the 5×5 grid are left out.
        #expect(!centers.contains(CGPoint(x: 2, y: 2)))
        #expect(centers.contains(CGPoint(x: 8, y: 8)))
    }

    @Test func radiusFollowsTheFormula() {
        // Dot (1, 0) at t = 0: d = (1 - 1.55)² + 0² = 0.3025.
        let index = OpenCodeBinaryGeometry.centers.firstIndex(of: CGPoint(x: 11, y: 8))!
        let expected = 0.48 + 1.3 * exp(-0.65 * 0.3025)
        #expect(abs(OpenCodeBinaryGeometry.radius(index: index, atSeconds: 0) - expected) < tolerance)
    }

    @Test func radiiStayWithinTheirBounds() {
        for step in 0 ..< 320 {
            for radius in OpenCodeBinaryGeometry.radii(atSeconds: Double(step) / 100) {
                #expect(radius >= OpenCodeBinaryGeometry.minRadius - tolerance)
                #expect(radius <= OpenCodeBinaryGeometry.maxRadius + tolerance)
            }
        }
        #expect(abs(OpenCodeBinaryGeometry.maxRadius - (0.48 + 1.3)) < tolerance)
    }

    @Test func repeatsEveryPeriodAndIsAFunctionOfTheClock() {
        #expect(OpenCodeBinaryGeometry.periodSeconds == 3.2)
        let first = OpenCodeBinaryGeometry.radii(atSeconds: 1234.5)
        let later = OpenCodeBinaryGeometry.radii(atSeconds: 1234.5 + 3.2)
        for (lhs, rhs) in zip(first, later) {
            #expect(abs(lhs - rhs) < 0.001)
        }
        #expect(OpenCodeBinaryGeometry.radii(atSeconds: 12.34) == OpenCodeBinaryGeometry.radii(atSeconds: 12.34))
        #expect(OpenCodeBinaryGeometry.radii(atSeconds: 0) != OpenCodeBinaryGeometry.radii(atSeconds: 0.8))
    }

    @Test func reducedMotionShowsTheFrameAt071Seconds() {
        #expect(OpenCodeBinaryGeometry.stillSeconds == 0.71)
        #expect(OpenCodeBinaryGeometry.reducedDoneSeconds < OpenCodeBinaryGeometry.doneSeconds)
    }

    @Test func checkIsThePrototypePolyline() {
        #expect(OpenCodeBinaryGeometry.checkLine == [
            CGPoint(x: 2.4, y: 8.3), CGPoint(x: 6.25, y: 11.8), CGPoint(x: 13.6, y: 3.8),
        ])
        #expect(OpenCodeBinaryGeometry.checkStrokeWidth == 1.85)
    }

    @Test func doneProgressIsASmoothstepOver380Milliseconds() {
        #expect(OpenCodeBinaryGeometry.doneSeconds == 0.38)
        #expect(OpenCodeBinaryGeometry.doneProgress(elapsedSeconds: -1) == 0)
        #expect(OpenCodeBinaryGeometry.doneProgress(elapsedSeconds: 0) == 0)
        #expect(abs(OpenCodeBinaryGeometry.doneProgress(elapsedSeconds: 0.19) - 0.5) < tolerance)
        #expect(OpenCodeBinaryGeometry.doneProgress(elapsedSeconds: 0.38) == 1)
        #expect(OpenCodeBinaryGeometry.doneProgress(elapsedSeconds: 9) == 1)
        #expect(OpenCodeBinaryGeometry.doneProgress(elapsedSeconds: 0.08, duration: 0.16) == 0.5)
    }
}
