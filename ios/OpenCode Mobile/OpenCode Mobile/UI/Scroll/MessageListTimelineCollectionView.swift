import UIKit

/// Reports each layout pass once UIKit is done with it. Rows resize themselves inside the pass
/// and UIKit moves the offset with them, which no delegate call reports on its own.
///
/// UIKit also springs those resizes and its offset correction from inside the pass. A row draws
/// at its new height at once while its neighbours are still on their way, so a grown reply
/// covered the message below it, and an opening session slid to its end. Heights land in one
/// step instead; the timeline's own motion (follow glide, inset glide, arrivals) runs outside
/// the pass.
final class MessageListTimelineCollectionView: UICollectionView {
    var onDidLayout: (() -> Void)?

    override func layoutSubviews() {
        UIView.performWithoutAnimation { super.layoutSubviews() }
        onDidLayout?()
    }
}
