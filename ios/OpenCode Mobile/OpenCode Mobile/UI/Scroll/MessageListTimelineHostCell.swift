import UIKit

/// Timeline list that can take row resizes in one step. When a row on screen changes height,
/// UICollectionView springs the rows and its offset correction from inside its own layout pass.
/// While a session opens that slid the list to its end instead of showing it there.
final class MessageListTimelineCollectionView: UICollectionView {
    /// True while row resizes must not animate (the open settle).
    var snapsRowResizes: () -> Bool = { false }

    override func layoutSubviews() {
        guard snapsRowResizes() else {
            super.layoutSubviews()
            return
        }
        UIView.performWithoutAnimation { super.layoutSubviews() }
    }
}

/// Host cell that suppresses UIKit's default animated self-resize (WWDC22) and
/// seeds preferred height from the last known measurement.
final class MessageListTimelineHostCell: UICollectionViewCell {
    var itemID: String?
    weak var heightCache: MessageListTimelineRowHeightCache?
    /// Heuristic seed used when the cache has no entry yet.
    var estimatedHeightSeed: CGFloat = MessageListTimelineDefaults.estimatedRowHeight

    override func prepareForReuse() {
        super.prepareForReuse()
        itemID = nil
        estimatedHeightSeed = MessageListTimelineDefaults.estimatedRowHeight
        contentConfiguration = nil
    }

    override func apply(_ layoutAttributes: UICollectionViewLayoutAttributes) {
        // WWDC22: self-resizing cells animate estimate→real by default. Diffable
        // animatingDifferences:false does not wrap this mutation — disable here.
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            withContentTransformSuspended {
                super.apply(layoutAttributes)
            }
        }
        CATransaction.commit()
    }

    override func layoutSubviews() {
        withContentTransformSuspended {
            super.layoutSubviews()
        }
    }

    /// The timeline moves rows by translating `contentView` (inset glide, arrival rise). UIKit
    /// lays the content view out by setting its frame, which under a transform moves its center
    /// to cancel the translation: the row drew a frame at its final place, then jumped back
    /// when the animation started. Lay out untransformed, then put the translation back.
    private func withContentTransformSuspended(_ layout: () -> Void) {
        let transform = contentView.transform
        guard transform != .identity else {
            layout()
            return
        }
        UIView.performWithoutAnimation { contentView.transform = .identity }
        layout()
        UIView.performWithoutAnimation { contentView.transform = transform }
    }

    override func preferredLayoutAttributesFitting(
        _ layoutAttributes: UICollectionViewLayoutAttributes
    ) -> UICollectionViewLayoutAttributes {
        var fitted = layoutAttributes
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            let attributes = layoutAttributes.copy() as! UICollectionViewLayoutAttributes
            let seed: CGFloat
            if estimatedHeightSeed < 0.5 {
                seed = 0
            } else {
                seed =
                    (itemID.flatMap { heightCache?.height(for: $0) })
                    ?? estimatedHeightSeed
            }
            if seed > 0.5, abs(attributes.size.height - seed) > 0.5 {
                attributes.frame.size.height = seed
            } else if seed < 0.5 {
                attributes.frame.size.height = 0
            }
            fitted = super.preferredLayoutAttributesFitting(attributes)
            if seed > 0.5, fitted.size.height < 0.5 {
                fitted.frame.size.height = seed
            } else if seed < 0.5 {
                fitted.frame.size.height = 0
            }
        }
        CATransaction.commit()

        if let itemID {
            heightCache?.setHeight(fitted.size.height, for: itemID)
        }
        return fitted
    }
}
