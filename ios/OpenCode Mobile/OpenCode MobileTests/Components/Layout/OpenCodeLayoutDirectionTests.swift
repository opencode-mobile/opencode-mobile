import CoreGraphics
import SwiftUI
import Testing
@testable import OpenCode_Mobile

struct OpenCodeLayoutDirectionTests {
    @Test func leftToRightKeepsPhysicalDistances() {
        #expect(LayoutDirection.leftToRight.alongLayout(CGFloat(-30)) == -30)
        #expect(LayoutDirection.leftToRight.alongLayout(CGSize(width: 40, height: 5)) == CGSize(width: 40, height: 5))
    }

    @Test func rightToLeftMeasuresTowardTheTrailingLeftEdge() {
        #expect(LayoutDirection.rightToLeft.alongLayout(CGFloat(-30)) == 30)
        #expect(LayoutDirection.rightToLeft.alongLayout(CGSize(width: 40, height: 5)) == CGSize(width: -40, height: 5))
    }

    @Test func timeRevealFollowsTheLeadingEdgeInBothDirections() {
        // A drag toward the leading edge reveals: left in left-to-right, right in right-to-left.
        let leftDrag = CGSize(width: -40, height: 2)
        let rightDrag = CGSize(width: 40, height: 2)

        #expect(OpenCodeTimeRevealDrag.direction(for: LayoutDirection.leftToRight.alongLayout(leftDrag)) == .reveal)
        #expect(OpenCodeTimeRevealDrag.direction(for: LayoutDirection.leftToRight.alongLayout(rightDrag)) == .other)
        #expect(OpenCodeTimeRevealDrag.direction(for: LayoutDirection.rightToLeft.alongLayout(rightDrag)) == .reveal)
        #expect(OpenCodeTimeRevealDrag.direction(for: LayoutDirection.rightToLeft.alongLayout(leftDrag)) == .other)
        #expect(OpenCodeTimeRevealDrag.offset(forTranslation: LayoutDirection.rightToLeft.alongLayout(CGFloat(40))) == 36)
    }
}
