import DesignSystemKit
import SwiftUI

/// Non-interactive bottom fade into `background-base` for content under a floating dock.
struct OpenCodeBottomFade: View {
    /// Full fade height including any safe-area extension the caller wants covered.
    let height: CGFloat

    var body: some View {
        DSBottomFade(height: height, strength: .part)
    }

    /// Distance the fade extends above the dock card top.
    static let overhang: CGFloat = 16
}
