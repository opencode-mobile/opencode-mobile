import CoreGraphics
import SwiftUI

extension LayoutDirection {
    /// A physical horizontal distance (positive is right) measured along the layout instead
    /// (positive is toward the trailing edge).
    ///
    /// UIKit pan translations and `.global` drag values are physical even in a right-to-left
    /// layout, while `offset`, alignment and placement mirror. A drag that moves mirrored
    /// content goes through this so the content follows the finger in both directions,
    /// as Android's `alongLayout` does.
    func alongLayout(_ physicalX: CGFloat) -> CGFloat {
        self == .rightToLeft ? -physicalX : physicalX
    }

    /// `alongLayout(_:)` for a 2D translation: only the horizontal part changes.
    func alongLayout(_ physical: CGSize) -> CGSize {
        CGSize(width: alongLayout(physical.width), height: physical.height)
    }
}
