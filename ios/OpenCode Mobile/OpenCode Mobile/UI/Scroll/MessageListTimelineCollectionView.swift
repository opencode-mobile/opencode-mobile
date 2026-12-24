import UIKit

/// Reports each layout pass once UIKit is done with it. Rows resize themselves inside the pass
/// and UIKit moves the offset with them, which no delegate call reports on its own.
final class MessageListTimelineCollectionView: UICollectionView {
    var onDidLayout: (() -> Void)?

    override func layoutSubviews() {
        super.layoutSubviews()
        onDidLayout?()
    }
}
