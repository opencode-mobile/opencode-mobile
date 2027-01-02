import OpenCodeKit
import UIKit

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
        contentHeight = nil
        remeasured = nil
        unsettledCheck?.cancel()
        contentConfiguration = nil
        contentView.layer.removeAllAnimations()
        runningEases = 0
        easeGeneration += 1
        clipsToBounds = false
    }

    /// The height the hosted row is laid out at right now, reported by the row itself.
    private var contentHeight: CGFloat?
    private struct Remeasure: Equatable {
        let content: CGFloat
        let cell: CGFloat
    }

    /// The last disagreement this cell asked to be measured again for.
    private var remeasured: Remeasure?

    /// The hosted row was laid out `height` tall.
    func noteContentHeight(_ height: CGFloat, for id: String) {
        guard id == itemID else { return }
        contentHeight = height
        remeasureIfContentDiffers()
    }

    /// A cell is always as tall as the row drawn in it. A row can change height after it was
    /// measured (a table that learns its width, text that arrives late), and SwiftUI does not
    /// always tell the cell: the row then ran on under the rows below it until it left the screen.
    /// Asks once per disagreement, so a row that never settles cannot loop.
    private func remeasureIfContentDiffers() {
        guard let contentHeight, estimatedHeightSeed >= 0.5,
              abs(contentHeight - bounds.height) > 1
        else { return }
        let next = Remeasure(content: contentHeight, cell: bounds.height)
        guard next != remeasured else { return }
        remeasured = next
        invalidateIntrinsicContentSize()
        logIfStillUnsettled()
    }

    private var unsettledCheck: Task<Void, Never>?

    /// One line when a row is still not as tall as its content a second after it was measured
    /// again. Every new disagreement starts the second over, so a streaming reply logs nothing.
    private func logIfStillUnsettled() {
        unsettledCheck?.cancel()
        unsettledCheck = Task { [weak self] in
            try? await Task.sleep(for: .seconds(1))
            guard !Task.isCancelled, let self, let itemID, let contentHeight,
                  abs(contentHeight - bounds.height) > 1
            else { return }
            OpenCodeLog.sessionChat.warning(
                "timeline row height unsettled row=\(itemID) cell=\(Int(bounds.height)) content=\(Int(contentHeight))"
            )
        }
    }

    private var runningEases = 0
    /// Tells the eases of this row from ones cut short when the cell was reused.
    private var easeGeneration = 0

    /// Draws the row `distance` lower, then eases it into its place. Eases add up, so a reply that
    /// grows again part way in keeps moving evenly. `clipped`: the row itself grew, so its new
    /// last lines stay behind the row below until they have moved clear of it.
    func easeIn(from distance: CGFloat, clipped: Bool) {
        let ease = CABasicAnimation(keyPath: "transform.translation.y")
        ease.fromValue = distance
        ease.toValue = 0
        ease.isAdditive = true
        // Its first frame can fall just before the animation begins.
        ease.fillMode = .backwards
        ease.duration = MessageListTimelineMotion.rowEaseDuration
        ease.timingFunction = CAMediaTimingFunction(name: .easeOut)
        runningEases += 1
        if clipped { clipsToBounds = true }
        CATransaction.begin()
        CATransaction.setCompletionBlock { [weak self, easeGeneration] in
            guard let self, easeGeneration == self.easeGeneration else { return }
            runningEases -= 1
            if runningEases == 0 { clipsToBounds = false }
        }
        contentView.layer.add(ease, forKey: nil)
        CATransaction.commit()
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
        remeasureIfContentDiffers()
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
