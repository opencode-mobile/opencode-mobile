import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// While a session opens, a row on screen can still change height (estimates resolving, content
/// that measures itself a pass late). UICollectionView animates that resize and the offset
/// correction by default, so the open list visibly slid to its end.
@Suite(.serialized)
@MainActor
struct MessageListTimelineHostOpenSettleTests {
    @Test func rowGrowingWhileOpeningMovesTheListInOneStep() async throws {
        let harness = OpenSettleHarness()
        harness.open()
        try await harness.waitForFrames(3)
        #expect(harness.distanceFromEnd < 1)
        let heightBefore = harness.controller.testContentHeight

        harness.model.lastRowHeight = 700
        var animations: [String] = []
        for _ in 0..<20 {
            try await harness.waitForFrames(1)
            animations += harness.runningAnimations()
        }

        #expect(harness.controller.testContentHeight > heightBefore + 500)
        #expect(harness.distanceFromEnd < 1)
        #expect(animations.isEmpty, "\(Set(animations))")
    }
}

@Observable
@MainActor
private final class OpenSettleModel {
    var lastRowHeight: CGFloat = 100
}

@MainActor
private final class OpenSettleHarness {
    let window: UIWindow
    let model = OpenSettleModel()
    let controller: MessageListTimelineViewController<OpenSettleItem, OpenSettleRow>
    private let scroll = TimelineScrollController(initialMessageCount: 0)

    init() {
        let model = model
        controller = MessageListTimelineViewController(
            itemContent: { OpenSettleRow(item: $0, model: model) },
            horizontalContentPadding: 16,
            topContentPadding: 12,
            bottomContentPadding: 0,
            bottomOverlayInset: 120,
            interItemSpacing: 8
        )
        scroll.attach(controller)
        controller.scrollController = scroll
        // The whole test runs inside the open settle.
        controller.initialLoadSettlingDuration = .seconds(60)

        window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: 844))
        if let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first {
            window.windowScene = scene
        }
        window.rootViewController = controller
        window.makeKeyAndVisible()
        controller.view.layoutIfNeeded()
    }

    var distanceFromEnd: CGFloat {
        abs(controller.testBottomContentOffsetY - controller.testContentOffsetY)
    }

    func open() {
        let items = (0..<30).map { OpenSettleItem(id: "row-\($0)", isLast: $0 == 29) }
        controller.apply(items: items, packet: nil, animatingDifferences: false)
    }

    /// Animations on the list and its rows: what would draw the list away from its place.
    func runningAnimations() -> [String] {
        controller.view.subviews.compactMap { $0 as? UICollectionView }.flatMap { list in
            ([list] + list.visibleCells).flatMap { view in
                (view.layer.animationKeys() ?? []).map { "\(type(of: view)).\($0)" }
            }
        }
    }

    func waitForFrames(_ count: Int) async throws {
        for _ in 0..<count {
            await withCheckedContinuation { continuation in
                OpenSettleFrameWaiter.next { continuation.resume() }
            }
        }
    }
}

/// Calls back on the next display frame.
@MainActor
private final class OpenSettleFrameWaiter: NSObject {
    private let done: () -> Void

    private init(_ done: @escaping () -> Void) {
        self.done = done
    }

    static func next(_ done: @escaping () -> Void) {
        let waiter = OpenSettleFrameWaiter(done)
        CADisplayLink(target: waiter, selector: #selector(step(_:))).add(to: .main, forMode: .common)
    }

    @objc private func step(_ link: CADisplayLink) {
        link.invalidate()
        done()
    }
}

private struct OpenSettleItem: Identifiable {
    let id: String
    let isLast: Bool
}

private struct OpenSettleRow: View {
    let item: OpenSettleItem
    let model: OpenSettleModel

    var body: some View {
        Text(item.id)
            .frame(maxWidth: .infinity, alignment: .leading)
            .frame(height: item.isLast ? model.lastRowHeight : 60)
    }
}
