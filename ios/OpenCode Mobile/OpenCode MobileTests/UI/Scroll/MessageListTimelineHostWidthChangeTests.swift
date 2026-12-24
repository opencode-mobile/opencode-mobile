import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// Hiding or showing the iPad sidebar lays the timeline out at a new width on every frame of the
/// animation, and wrapped rows change height with it. A list resting at the end stays there; a
/// reader who scrolled up keeps their place (#1206).
@Suite(.serialized)
@MainActor
struct MessageListTimelineHostWidthChangeTests {
    /// Checks every frame, not only the last one: which frame UIKit moves the offset on depends on
    /// the widths it passes through, and wherever the animation ended the list stayed there.
    @Test func widthChangesKeepTheListAtTheEnd() async throws {
        let harness = WidthChangeHarness()
        try await harness.openSettled()
        try #require(harness.distanceFromEnd < 1)

        for cycle in 1...3 {
            for (direction, width) in [("hide", WidthChangeHarness.fullWidth), ("show", WidthChangeHarness.splitWidth)] {
                var worst: CGFloat = 0
                harness.animateWidth(to: width) {
                    if abs(harness.distanceFromEnd) > abs(worst) { worst = harness.distanceFromEnd }
                }
                #expect(abs(worst) < 1, "\(direction) \(cycle): up to \(worst) pt from the end")
                #expect(!harness.controller.testIsFollowGliding, "\(direction) \(cycle)")

                await harness.rest()
                #expect(abs(harness.distanceFromEnd) < 1, "\(direction) \(cycle) at rest: \(harness.distanceFromEnd) pt")
                #expect(harness.scroll.isPinnedToEnd, "\(direction) \(cycle) at rest")
            }
        }
    }

    /// The row the reader is on stays at the top. It may move by one line, once: the row above it
    /// is partly out of view and can lose a line at the new width. It must not drift from there.
    @Test func widthChangesKeepTheReadersPlace() async throws {
        let harness = WidthChangeHarness()
        try await harness.openSettled()
        harness.scrollUp(by: 1500)
        await harness.rest()
        let start = try #require(harness.topRow)
        try #require(harness.distanceFromEnd > 500)

        var settled: CGFloat?
        for cycle in 1...3 {
            for (direction, width) in [("hide", WidthChangeHarness.fullWidth), ("show", WidthChangeHarness.splitWidth)] {
                harness.animateWidth(to: width)
                await harness.rest()
                let top = try #require(harness.topRow)
                #expect(top.id == start.id, "\(direction) \(cycle)")
                #expect(abs(top.minY - start.minY) < 25, "\(direction) \(cycle): from \(start.minY) to \(top.minY)")
                #expect(abs(top.minY - (settled ?? top.minY)) < 1, "\(direction) \(cycle): drifted to \(top.minY)")
                #expect(!harness.scroll.isPinnedToEnd, "\(direction) \(cycle)")
                settled = settled ?? top.minY
            }
        }
    }
}

@MainActor
private final class WidthChangeHarness {
    static let splitWidth: CGFloat = 514
    static let fullWidth: CGFloat = 834

    let window: UIWindow
    let controller: MessageListTimelineViewController<WidthChangeItem, WidthChangeRow>
    let scroll: TimelineScrollController
    private let container = UIViewController()
    private let items: [WidthChangeItem]

    init() {
        items = (0..<40).map { WidthChangeItem(id: "row-\($0)", words: 12 + ($0 * 37) % 160) }
        scroll = TimelineScrollController(initialMessageCount: 0)
        controller = MessageListTimelineViewController(
            itemContent: { WidthChangeRow(item: $0) },
            horizontalContentPadding: 16,
            topContentPadding: 12,
            bottomContentPadding: 0,
            bottomOverlayInset: 120,
            interItemSpacing: 8
        )
        scroll.attach(controller)
        controller.scrollController = scroll
        controller.initialLoadSettlingDuration = .zero

        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: Self.fullWidth, height: 1000))
        if let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first {
            window.windowScene = scene
        }
        window.rootViewController = container
        window.makeKeyAndVisible()
        self.window = window
        container.addChild(controller)
        container.view.addSubview(controller.view)
        controller.didMove(toParent: container)
        controller.view.frame = CGRect(x: 0, y: 0, width: Self.splitWidth, height: 1000)
        layout()
    }

    var distanceFromEnd: CGFloat {
        controller.testBottomContentOffsetY - controller.testContentOffsetY
    }

    /// First row that starts inside the viewport.
    var topRow: (id: String, minY: CGFloat)? {
        for item in items {
            guard let frame = controller.testItemFrame(id: item.id) else { continue }
            if frame.minY >= controller.testAdjustedContentInsetTop { return (item.id, frame.minY) }
        }
        return nil
    }

    func openSettled() async throws {
        controller.apply(items: items, packet: nil, animatingDifferences: false)
        layout()
        let settle = try #require(controller.testInitialLoadSettlingTask)
        await settle.value
        await rest()
    }

    func scrollUp(by distance: CGFloat) {
        scroll.beginUserScrolling()
        controller.testSetContentOffsetY(controller.testBottomContentOffsetY - distance)
        layout()
        scroll.endUserScrolling(contentOffsetY: controller.testContentOffsetY)
    }

    /// One layout pass per frame, as `OpenCodeSplitPaneFrames` does for the sidebar toggle.
    func animateWidth(to width: CGFloat, frames: Int = 18, eachFrame: () -> Void = {}) {
        let start = controller.view.frame.width
        for frame in 1...frames {
            controller.view.frame.size.width = start + (width - start) * CGFloat(frame) / CGFloat(frames)
            layout()
            eachFrame()
        }
    }

    /// Display frames until the geometry holds still and nothing scrolls. The bound only stops a
    /// layout that never settles.
    func rest() async {
        var last: [CGFloat] = []
        var still = 0
        for _ in 0..<600 where still < 4 {
            await DisplayFrame.next()
            layout()
            let now = [controller.testContentOffsetY, controller.testContentHeight]
            let moving = controller.testIsFollowGliding || scroll.isProgrammaticScrolling
            still = now == last && !moving ? still + 1 : 0
            last = now
        }
    }

    private func layout() {
        controller.view.setNeedsLayout()
        window.layoutIfNeeded()
        controller.view.layoutIfNeeded()
    }
}

/// Resolves on the next display frame.
@MainActor
private final class DisplayFrame: NSObject {
    private var continuation: CheckedContinuation<Void, Never>?

    static func next() async {
        let frame = DisplayFrame()
        await withCheckedContinuation { continuation in
            frame.continuation = continuation
            CADisplayLink(target: frame, selector: #selector(tick)).add(to: .main, forMode: .common)
        }
    }

    @objc private func tick(_ link: CADisplayLink) {
        link.invalidate()
        continuation?.resume()
        continuation = nil
    }
}

private struct WidthChangeItem: Identifiable {
    let id: String
    let words: Int
}

private struct WidthChangeRow: View {
    let item: WidthChangeItem

    var body: some View {
        Text(Array(repeating: "invoice", count: item.words).joined(separator: " "))
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}
