import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// Rows never draw over each other, on any frame: not while a row that changed height settles,
/// and not while an inset glide moves the rows around a message that was just added. Positions
/// come from the presentation layers, since the final frames were right all along.
@Suite(.serialized)
@MainActor
struct MessageListTimelineHostRowOverlapTests {
    @Test func replyResizingItselfDuringASendNeverCoversTheNextRow() async throws {
        let harness = RowOverlapHarness()
        try await harness.openSettled()

        harness.model.lastReplyHeight = 840
        harness.append("sent", "reply")
        let worst = try await harness.worstOverlap(frames: 40)

        #expect(worst.points < 1, "\(worst.detail)")
        #expect(harness.rowResizeAnimations.isEmpty, "\(harness.rowResizeAnimations)")
    }

    @Test(arguments: [CGFloat(36), 80, 180], [0, 2])
    func rowAddedDuringAnInsetGlideMovesWithItsNeighbours(inset: CGFloat, framesIntoGlide: Int) async throws {
        guard !UIAccessibility.isReduceMotionEnabled else { return }
        let harness = RowOverlapHarness()
        try await harness.openSettled()

        harness.controller.updateBottomOverlayInset(120 + inset)
        harness.controller.view.layoutIfNeeded()
        try await harness.waitForFrames(framesIntoGlide)
        // A stalled runner can skip past the glide; there is nothing left to join then.
        guard framesIntoGlide == 0 || harness.isInsetGliding else { return }
        try #require(harness.isInsetGliding)
        harness.append("sent")
        let worst = try await harness.worstOverlap(frames: 40)

        #expect(worst.points < 1, "\(worst.detail)")
        try await harness.waitForFrames(40)
        #expect(!harness.isInsetGliding)
    }

    /// The composer morphing between modes, and the keyboard, glide the list on their own curve.
    @Test(arguments: [OpenCodeSessionComposer.morphCurve, KeyboardOverlap.curve], [0, 2, 4])
    func rowAddedWhileTheListFollowsTheComposerMovesWithItsNeighbours(
        curve: MessageListTimelineInsetCurve,
        framesIntoGlide: Int
    ) async throws {
        guard !UIAccessibility.isReduceMotionEnabled else { return }
        let harness = RowOverlapHarness()
        try await harness.openSettled()

        harness.controller.updateBottomOverlayInset(420, curve: curve)
        harness.controller.view.layoutIfNeeded()
        try await harness.waitForFrames(framesIntoGlide)
        // A stalled runner can skip past a glide this short; there is nothing left to join then.
        guard harness.isInsetGliding else { return }
        harness.append("sent")
        let worst = try await harness.worstOverlap(frames: 40)

        #expect(worst.points < 1, "\(worst.detail)")
    }

    /// The rows follow SwiftUI chrome, so both runners of a curve must draw the same motion.
    /// Compares the curves each framework runs, not drawn frames: when a frame is drawn, and
    /// how late SwiftUI starts, depends on how busy the machine is.
    @Test(arguments: [OpenCodeSessionComposer.morphCurve, KeyboardOverlap.curve])
    func curveRunsTheSameInUIKitAndSwiftUI(curve: MessageListTimelineInsetCurve) async throws {
        guard #available(iOS 18.0, *) else { return }
        let harness = RowOverlapHarness()
        let native = UIView(), swiftUI = UIView()
        for view in [native, swiftUI] {
            view.frame = CGRect(x: 0, y: 0, width: 10, height: 10)
            harness.window.addSubview(view)
        }
        try await harness.waitForFrames(2)
        let distance: CGFloat = 300
        let animator = curve.makeAnimator()
        animator.addAnimations { native.transform = CGAffineTransform(translationX: 0, y: distance) }
        animator.startAnimation()
        let nativeCurve = try NativeCurve(#require(native.layer.animation(forKey: "transform")))

        let times = Array(stride(from: 0, through: nativeCurve.duration, by: 1.0 / 60))
        let sampled = Locked<[Double]>([])
        let sampling = CurveSampler(base: curve.animation, times: times, sampled: sampled)
        UIView.animate(Animation(sampling)) { swiftUI.transform = CGAffineTransform(translationX: 0, y: distance) }
        let deadline = ContinuousClock.now + TestWait.backstop
        while sampled.value.isEmpty, ContinuousClock.now < deadline {
            try await harness.waitForFrames(1)
        }

        let samples = sampled.value
        try #require(samples.count == times.count)
        for (time, progress) in zip(times, samples) {
            let difference = abs(progress - nativeCurve.progress(at: time)) * distance
            #expect(difference < 1, "\(difference) pt apart at \(time) s")
        }
    }
}

/// The curve of a UIKit animation, read from the animation Core Animation runs for it.
private struct NativeCurve {
    let duration: TimeInterval
    private let spring: Spring?
    private let timing: UnitCurve

    init(_ animation: CAAnimation) throws {
        duration = animation.duration
        // Core Animation draws an overdamped spring as a critically damped one.
        spring = (animation as? CASpringAnimation).map {
            Spring(mass: $0.mass, stiffness: $0.stiffness, damping: $0.damping, allowOverDamping: false)
        }
        var points: [UnitPoint] = []
        let function = try #require(animation.timingFunction)
        for index in 1 ... 2 {
            var point: [Float] = [0, 0]
            function.getControlPoint(at: index, values: &point)
            points.append(UnitPoint(x: CGFloat(point[0]), y: CGFloat(point[1])))
        }
        timing = .bezier(startControlPoint: points[0], endControlPoint: points[1])
    }

    func progress(at time: TimeInterval) -> Double {
        if let spring { return spring.value(target: 1.0, time: time) }
        return timing.value(at: time / duration)
    }
}

/// Runs `base`, and on its first frame notes how far along `base` is at each of `times`.
private nonisolated struct CurveSampler: CustomAnimation {
    let base: Animation
    let times: [TimeInterval]
    let sampled: Locked<[Double]>

    func animate<V: VectorArithmetic>(value: V, time: TimeInterval, context: inout AnimationContext<V>) -> V? {
        if sampled.value.isEmpty, value.magnitudeSquared > 0 {
            sampled.value = times.map { time in
                var fresh = context
                // Nil once the animation is over.
                let current = base.animate(value: value, time: time, context: &fresh) ?? value
                return (current.magnitudeSquared / value.magnitudeSquared).squareRoot()
            }
        }
        return base.animate(value: value, time: time, context: &context)
    }

    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.sampled === rhs.sampled
    }

    func hash(into hasher: inout Hasher) {
        hasher.combine(ObjectIdentifier(sampled))
    }
}

@Observable
@MainActor
private final class RowOverlapModel {
    var lastReplyHeight: CGFloat = 700
}

@MainActor
private final class RowOverlapHarness {
    let window: UIWindow
    let model = RowOverlapModel()
    let controller: MessageListTimelineViewController<RowOverlapItem, RowOverlapRow>
    private(set) var rowResizeAnimations: Set<String> = []
    private let scroll = TimelineScrollController(initialMessageCount: 0)
    private var items = (0..<12).map { RowOverlapItem(id: "row-\($0)") } + [RowOverlapItem(id: "last-reply")]

    init() {
        let model = model
        controller = MessageListTimelineViewController(
            itemContent: { RowOverlapRow(item: $0, model: model) },
            horizontalContentPadding: 16,
            topContentPadding: 12,
            bottomContentPadding: 0,
            bottomOverlayInset: 120,
            interItemSpacing: 8
        )
        scroll.attach(controller)
        controller.scrollController = scroll
        controller.initialLoadSettlingDuration = .zero

        window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: 844))
        if let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first {
            window.windowScene = scene
        }
        window.rootViewController = controller
        window.makeKeyAndVisible()
        controller.view.layoutIfNeeded()
    }

    private var list: UICollectionView {
        controller.view.subviews.compactMap { $0 as? UICollectionView }[0]
    }

    var isInsetGliding: Bool {
        list.visibleCells.contains { cell in
            cell.contentView.transform != .identity
                || abs(cell.contentView.layer.presentation()?.affineTransform().ty ?? 0) > 0.5
        }
    }

    func openSettled() async throws {
        controller.apply(items: items, packet: nil, animatingDifferences: false)
        controller.view.layoutIfNeeded()
        let settle = try #require(controller.testInitialLoadSettlingTask)
        await settle.value
        try await waitForFrames(10)
    }

    func append(_ ids: String...) {
        items += ids.map { RowOverlapItem(id: $0) }
        controller.apply(items: items, packet: nil, animatingDifferences: false)
    }

    /// The largest overlap between neighbouring rows over the next frames, as drawn.
    func worstOverlap(frames: Int) async throws -> (points: CGFloat, detail: String) {
        var worst: (points: CGFloat, detail: String) = (0, "")
        for frame in 0..<frames {
            try await waitForFrames(1)
            let rows = drawnRows()
            for (upper, lower) in zip(rows, rows.dropFirst()) where upper.bottom - lower.top > worst.points {
                worst = (upper.bottom - lower.top, "frame \(frame): \(upper) covers \(lower)")
            }
            for cell in list.visibleCells {
                rowResizeAnimations.formUnion(cell.layer.animationKeys() ?? [])
            }
        }
        return worst
    }

    private func drawnRows() -> [(id: String, top: CGFloat, bottom: CGFloat)] {
        list.indexPathsForVisibleItems.sorted().compactMap { indexPath in
            guard let cell = list.cellForItem(at: indexPath) else { return nil }
            let outer = cell.layer.presentation() ?? cell.layer
            let content = cell.contentView.layer.presentation() ?? cell.contentView.layer
            let top = outer.frame.minY + content.affineTransform().ty
            // The content draws at its final height from the first frame of a resize.
            return (items[indexPath.item].id, top, top + cell.bounds.height)
        }
    }

    func waitForFrames(_ count: Int) async throws {
        for _ in 0..<count {
            await withCheckedContinuation { continuation in
                RowOverlapFrameWaiter.next { continuation.resume() }
            }
        }
    }
}

/// Calls back on the next display frame.
@MainActor
private final class RowOverlapFrameWaiter: NSObject {
    private let done: () -> Void

    private init(_ done: @escaping () -> Void) {
        self.done = done
    }

    static func next(_ done: @escaping () -> Void) {
        let waiter = RowOverlapFrameWaiter(done)
        CADisplayLink(target: waiter, selector: #selector(step(_:))).add(to: .main, forMode: .common)
    }

    @objc private func step(_ link: CADisplayLink) {
        link.invalidate()
        done()
    }
}

private struct RowOverlapItem: Identifiable {
    let id: String
}

private struct RowOverlapRow: View {
    let item: RowOverlapItem
    let model: RowOverlapModel

    var body: some View {
        Text(item.id)
            .frame(maxWidth: .infinity, alignment: .leading)
            .frame(height: item.id == "last-reply" ? model.lastReplyHeight : 60)
    }
}
