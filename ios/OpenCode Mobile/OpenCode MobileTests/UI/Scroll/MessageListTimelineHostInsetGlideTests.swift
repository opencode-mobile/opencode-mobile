import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// An overlay inset change (pill row, keyboard, composer) while the list follows the end moves
/// the offset in one step for the inset glide to animate. It must not start the follow glide,
/// and a follow glide already in flight keeps its own gap to the end (#1174).
@Suite(.serialized)
@MainActor
struct MessageListTimelineHostInsetGlideTests {
    @Test func insetChangeWhileFollowingRepinsInOneStep() async throws {
        let harness = InsetGlideHarness()
        try await harness.openSettled()
        #expect(harness.distanceFromEnd < 1)

        harness.controller.updateBottomOverlayInset(420)
        harness.layout()

        #expect(!harness.controller.testIsFollowGliding)
        #expect(harness.distanceFromEnd < 1, "offset=\(harness.controller.testContentOffsetY) end=\(harness.controller.testBottomContentOffsetY)")
    }

    @Test func insetChangeDuringFollowGlideKeepsTheGlideGap() async throws {
        guard !UIAccessibility.isReduceMotionEnabled else { return }
        let harness = InsetGlideHarness()
        try await harness.openSettled()

        harness.append(height: 200)
        harness.layout()
        try #require(harness.controller.testIsFollowGliding)
        let gap = harness.distanceFromEnd
        #expect(gap > 100)

        harness.controller.updateBottomOverlayInset(420)
        harness.layout()

        #expect(harness.controller.testIsFollowGliding)
        #expect(abs(harness.distanceFromEnd - gap) < 1, "gap before=\(gap) after=\(harness.distanceFromEnd)")
    }

    @Test func hostCellKeepsItsContentTranslationThroughLayout() {
        let cell = MessageListTimelineHostCell(frame: CGRect(x: 0, y: 0, width: 320, height: 80))
        cell.layoutIfNeeded()
        cell.contentView.transform = CGAffineTransform(translationX: 0, y: 36)

        cell.frame.size.height = 120
        cell.setNeedsLayout()
        cell.layoutIfNeeded()

        #expect(cell.contentView.transform.ty == 36)
        // Laid out untransformed: the translation still moves the row by its full 36 pt.
        #expect(abs(cell.contentView.center.y - cell.bounds.midY) < 0.5)
        #expect(abs(cell.contentView.frame.minY - 36) < 0.5)
    }
}

@MainActor
private final class InsetGlideHarness {
    let window: UIWindow
    let controller: MessageListTimelineViewController<InsetGlideItem, InsetGlideRow>
    let scroll: TimelineScrollController
    private var items: [InsetGlideItem]

    init() {
        items = (0..<30).map { InsetGlideItem(id: "row-\($0)", height: 60) }
        scroll = TimelineScrollController(initialMessageCount: 0)
        controller = MessageListTimelineViewController(
            itemContent: { InsetGlideRow(item: $0) },
            horizontalContentPadding: 16,
            topContentPadding: 12,
            bottomContentPadding: 0,
            bottomOverlayInset: 120,
            interItemSpacing: 8
        )
        scroll.attach(controller)
        controller.scrollController = scroll
        // The settle's length does not matter here, only that it has ended.
        controller.initialLoadSettlingDuration = .zero

        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: 844))
        if let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first {
            window.windowScene = scene
        }
        window.rootViewController = controller
        window.makeKeyAndVisible()
        self.window = window
        controller.view.layoutIfNeeded()
    }

    var distanceFromEnd: CGFloat {
        controller.testBottomContentOffsetY - controller.testContentOffsetY
    }

    /// Opens at the end and waits for the open settle to end, after which growth may glide.
    func openSettled() async throws {
        controller.apply(items: items, packet: nil, animatingDifferences: false)
        layout()
        // Await the settle task itself rather than sleep past it: on a loaded runner a sleep
        // can end before the task runs, and the glide never starts.
        let settle = try #require(controller.testInitialLoadSettlingTask)
        await settle.value
        layout()
    }

    func append(height: CGFloat) {
        items.append(InsetGlideItem(id: "row-\(items.count)", height: height))
        controller.apply(items: items, packet: nil, animatingDifferences: false)
    }

    /// Lays out without turning the run loop, so the glide's display link cannot tick.
    func layout() {
        controller.view.setNeedsLayout()
        controller.view.layoutIfNeeded()
        window.layoutIfNeeded()
    }
}

private struct InsetGlideItem: Identifiable {
    let id: String
    let height: CGFloat
}

private struct InsetGlideRow: View {
    let item: InsetGlideItem

    var body: some View {
        Text(item.id)
            .frame(maxWidth: .infinity, minHeight: item.height, maxHeight: item.height, alignment: .leading)
    }
}
