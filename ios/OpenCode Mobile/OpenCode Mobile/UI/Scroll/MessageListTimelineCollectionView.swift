import UIKit

/// Reports each layout pass once UIKit is done with it. Rows resize themselves inside the pass
/// and UIKit moves the offset with them, which no delegate call reports on its own.
///
/// UIKit also springs those resizes and its offset correction from inside the pass. While a
/// session opens that slid the list to its end instead of showing it there, so the host can
/// have them land in one step.
final class MessageListTimelineCollectionView: UICollectionView {
    var onDidLayout: (() -> Void)?
    /// True while row resizes must not animate (the open settle).
    var snapsRowResizes: () -> Bool = { false }

    override func layoutSubviews() {
        if snapsRowResizes() {
            UIView.performWithoutAnimation { super.layoutSubviews() }
        } else {
            super.layoutSubviews()
        }
        onDidLayout?()
    }
}
