import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// Rows on screen only move when something grew below them. An update above them (older history
/// loading in, a turn joined with its earlier half under a new id, a row above resolving its
/// height) leaves them where they are on every frame drawn, not only on the last one.
@Suite(.serialized)
@MainActor
struct MessageListTimelineHostHoldPlaceTests {
    /// The updates a session gets while it syncs. None changes what the reader sees at the end.
    enum UpdateAbove: String, CaseIterable {
        case olderPage
        /// The oldest loaded turn began mid-turn: its earlier half arrives and re-keys its row.
        case olderPageJoinsOldestTurn
        case oldestRowsReplaced
        case rowAboveTheViewportGrows
        case rowAboveTheViewportRemoved
        case everyRowReconfigured
    }

    @Test(arguments: UpdateAbove.allCases, [true, false])
    func updateAboveNeverMovesTheRowsAtTheEnd(update: UpdateAbove, opening: Bool) async throws {
        let harness = HoldPlaceHarness(opening: opening)
        try await harness.open()

        for _ in 0..<2 {
            let moved = try await harness.worstMove(frames: 30) { harness.apply(update) }
            #expect(moved.points < 1, "\(moved.detail)")
        }
        #expect(abs(harness.distanceFromEnd) < 1)
        #expect(!harness.controller.testIsFollowGliding)
    }

    /// One turn is one row, taller than the screen: it is re-keyed while it is all the reader sees.
    @Test(arguments: [true, false])
    func rekeyedTurnThatFillsTheScreenStaysPut(opening: Bool) async throws {
        let harness = HoldPlaceHarness(opening: opening, items: [HoldPlaceItem(id: "turn", height: 2400)])
        try await harness.open()

        let end = harness.lastRowBottom
        let bottoms = try await harness.recordFrames(30) {
            harness.apply(items: [HoldPlaceItem(id: "prompt", height: 80), HoldPlaceItem(id: "turn-start", height: 3900)])
        }.map { $0.last?.bottom ?? 0 }

        #expect(bottoms.allSatisfy { abs($0 - end) < 1 }, "\(bottoms)")
    }

    /// The pill row can arrive while the session is still opening (a background shell found by a
    /// request): the rows make room for it over several frames instead of jumping up.
    @Test(arguments: [true, false])
    func insetThatGrowsGlides(opening: Bool) async throws {
        guard !UIAccessibility.isReduceMotionEnabled else { return }
        let harness = HoldPlaceHarness(opening: opening)
        try await harness.open()
        let start = harness.lastRowBottomOnScreen

        harness.controller.updateBottomOverlayInset(120 + 36)
        var bottoms: [CGFloat] = []
        for _ in 0..<60 {
            _ = try await harness.nextFrame()
            bottoms.append(harness.lastRowBottomOnScreen)
        }

        #expect(bottoms.contains { $0 < start - 2 && $0 > start - 34 }, "jumped: \(bottoms)")
        #expect(abs((bottoms.last ?? 0) - (start - 36)) < 1, "\(bottoms)")
    }

    /// A reply streams on above a message that was just sent: the message stays put, and the rows
    /// above it ease up instead of stepping by a line at a time.
    @Test func growthAboveTheNewestRowEasesTheRowsOverIt() async throws {
        guard !UIAccessibility.isReduceMotionEnabled else { return }
        let harness = HoldPlaceHarness(opening: false, items: (0..<20).map { HoldPlaceItem(id: "row-\($0)", height: 120) })
        try await harness.open()
        let sent = try #require(harness.topOnScreen("row-19"))
        let reply = try #require(harness.topOnScreen("row-18"))

        var items = harness.items
        items[18] = HoldPlaceItem(id: "row-18", height: 160)
        harness.apply(items: items, packet: harness.reconfigure(items))
        var tops: [CGFloat] = []
        for _ in 0..<40 {
            _ = try await harness.nextFrame()
            tops.append(harness.topOnScreen("row-18") ?? 0)
            #expect(abs((harness.topOnScreen("row-19") ?? 0) - sent) < 1)
        }

        #expect(tops.contains { $0 < reply - 3 && $0 > reply - 37 }, "stepped: \(tops)")
        #expect(zip(tops, tops.dropFirst()).allSatisfy { $1 < $0 + 1 }, "went back: \(tops)")
        #expect(abs((tops.last ?? 0) - (reply - 40)) < 1, "\(tops)")
    }

    /// Growth at the end still glides, and only by what grew, when history lands in the same update.
    @Test func olderPageWithANewRowGlidesOnlyByTheNewRow() async throws {
        guard !UIAccessibility.isReduceMotionEnabled else { return }
        let harness = HoldPlaceHarness(opening: false)
        try await harness.open()
        let last = try #require(harness.items.last?.id)
        let start = try #require(harness.drawnRows().first { $0.id == last }).top

        let tops = try await harness.recordFrames(60) {
            harness.apply(items: harness.joiningOlderPage() + [HoldPlaceItem(id: "new", height: 200)])
        }.compactMap { rows in rows.first { $0.id == last }?.top }

        #expect(tops.allSatisfy { $0 < start + 1 }, "moved away from the end: \(tops)")
        #expect(zip(tops, tops.dropFirst()).allSatisfy { $1 < $0 + 1 }, "went back: \(tops)")
        #expect(tops.contains { $0 < start - 5 && $0 > start - 200 }, "did not glide: \(tops)")
        #expect(abs((tops.last ?? 0) - (start - 208)) < 2, "\(tops)")
    }

    /// Reading up the thread, rows are measured as they come in; each frame moves by the scroll only.
    @Test func scrollingUpThroughUnmeasuredRowsMovesOnlyByTheScroll() async throws {
        let harness = HoldPlaceHarness(opening: false)
        try await harness.open()
        harness.scroll.beginUserScrolling()
        let step: CGFloat = 40

        var worst: (points: CGFloat, detail: String) = (0, "")
        var before = harness.drawnRows()
        for frame in 0..<70 {
            harness.controller.testSetContentOffsetY(harness.controller.testContentOffsetY - step)
            let after = try await harness.nextFrame()
            let move = harness.move(from: before, to: after, expected: step)
            if move.points > worst.points { worst = (move.points, "frame \(frame): \(move.detail)") }
            before = after
        }
        #expect(worst.points < 1, "\(worst.detail)")
    }

    @Test(arguments: UpdateAbove.allCases)
    func updateAboveNeverMovesAReadersPlace(update: UpdateAbove) async throws {
        let harness = HoldPlaceHarness(opening: false)
        try await harness.open()
        harness.scroll.beginUserScrolling()
        harness.controller.testSetContentOffsetY(harness.controller.testBottomContentOffsetY - 900)
        harness.controller.view.layoutIfNeeded()
        harness.scroll.endUserScrolling(contentOffsetY: harness.controller.testContentOffsetY)
        _ = try await harness.recordFrames(5) {}

        let moved = try await harness.worstMove(frames: 30) { harness.apply(update) }
        #expect(moved.points < 1, "\(moved.detail)")
    }
}

@MainActor
private final class HoldPlaceHarness {
    typealias Row = (id: String, top: CGFloat, bottom: CGFloat)

    let window: UIWindow
    let controller: MessageListTimelineViewController<HoldPlaceItem, HoldPlaceRow>
    let scroll = TimelineScrollController(initialMessageCount: 0)
    private(set) var items: [HoldPlaceItem]
    private var pages = 0
    private var revision: UInt64 = 1

    init(opening: Bool, items: [HoldPlaceItem]? = nil) {
        self.items = items ?? (0..<20).map { HoldPlaceItem(id: "row-\($0)", height: CGFloat(40 + ($0 * 173) % 520)) }
        controller = MessageListTimelineViewController(
            itemContent: { HoldPlaceRow(item: $0) },
            horizontalContentPadding: 16,
            topContentPadding: 12,
            bottomContentPadding: 0,
            bottomOverlayInset: 120,
            interItemSpacing: 8
        )
        scroll.attach(controller)
        controller.scrollController = scroll
        controller.initialLoadSettlingDuration = opening ? .seconds(60) : .zero

        window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: 844))
        window.windowScene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        window.rootViewController = controller
        window.makeKeyAndVisible()
        controller.view.layoutIfNeeded()
    }

    var distanceFromEnd: CGFloat { controller.testBottomContentOffsetY - controller.testContentOffsetY }
    func topOnScreen(_ id: String) -> CGFloat? {
        guard let list = controller.view.subviews.lazy.compactMap({ $0 as? UICollectionView }).first,
              let cell = list.subviews.lazy.compactMap({ $0 as? MessageListTimelineHostCell }).first(where: { !$0.isHidden && $0.itemID == id })
        else { return nil }
        let content = cell.contentView.layer
        return cell.frame.minY - list.bounds.minY + (content.presentation() ?? content).affineTransform().ty
    }

    /// Where the last row is drawn right now, with any animation in flight.
    var lastRowBottomOnScreen: CGFloat {
        guard let list = controller.view.subviews.lazy.compactMap({ $0 as? UICollectionView }).first else { return 0 }
        return list.subviews.compactMap { $0 as? MessageListTimelineHostCell }.filter { !$0.isHidden }.map { cell in
            let content = cell.contentView.layer
            return cell.frame.maxY - list.bounds.minY + (content.presentation() ?? content).affineTransform().ty
        }.max() ?? 0
    }

    var lastRowBottom: CGFloat { drawnRows().last?.bottom ?? 0 }

    func open() async throws {
        controller.apply(items: items, packet: nil, animatingDifferences: false)
        _ = try await recordFrames(12) {}
        try #require(abs(distanceFromEnd) < 1)
    }

    func apply(items next: [HoldPlaceItem], packet: MessageListTimelineApplyPacket? = nil) {
        items = next
        controller.apply(items: next, packet: packet, animatingDifferences: false)
    }

    func joiningOlderPage() -> [HoldPlaceItem] {
        olderPage() + [HoldPlaceItem(id: "joined-\(pages)", height: items[0].height + 310)] + items.dropFirst()
    }

    func apply(_ update: MessageListTimelineHostHoldPlaceTests.UpdateAbove) {
        switch update {
        case .olderPage:
            apply(items: olderPage() + items)
        case .olderPageJoinsOldestTurn:
            apply(items: joiningOlderPage())
        case .oldestRowsReplaced:
            pages += 1
            apply(items: items.prefix(5).map { HoldPlaceItem(id: "\($0.id)+\(pages)", height: $0.height + 90) } + items.dropFirst(5))
        case .rowAboveTheViewportGrows:
            var next = items
            next[3] = HoldPlaceItem(id: next[3].id, height: next[3].height + 260)
            apply(items: next, packet: reconfigure(next))
        case .rowAboveTheViewportRemoved:
            apply(items: Array(items.prefix(2)) + items.dropFirst(3))
        case .everyRowReconfigured:
            apply(items: items, packet: reconfigure(items))
        }
    }

    private func olderPage() -> [HoldPlaceItem] {
        pages += 1
        return (0..<14).map { HoldPlaceItem(id: "older-\(pages)-\($0)", height: CGFloat(60 + ($0 * 97) % 500)) }
    }

    func reconfigure(_ items: [HoldPlaceItem]) -> MessageListTimelineApplyPacket {
        revision += 100
        return .reconfigureAllSurviving(
            frameRevision: revision,
            previousIDs: Set(items.map(\.id)),
            nextIDs: items.map(\.id)
        )
    }

    /// Rows as the current frame draws them, top to bottom.
    func drawnRows() -> [Row] {
        guard let list = controller.view.subviews.lazy.compactMap({ $0 as? UICollectionView }).first else { return [] }
        return list.subviews
            .compactMap { $0 as? MessageListTimelineHostCell }
            .filter { !$0.isHidden }
            .compactMap { cell -> Row? in
                guard let id = cell.itemID else { return nil }
                let top = cell.frame.minY - list.bounds.minY + cell.contentView.transform.ty
                return (id, top, top + cell.bounds.height)
            }
            .filter { $0.bottom > 0 && $0.top < list.bounds.height }
            .sorted { $0.top < $1.top }
    }

    func nextFrame() async throws -> [Row] {
        await withCheckedContinuation { done in HoldPlaceFrame.afterCommit { done.resume() } }
        return drawnRows()
    }

    /// Runs `change` and returns the rows of every frame drawn after it.
    func recordFrames(_ count: Int, after change: () -> Void) async throws -> [[Row]] {
        change()
        var frames: [[Row]] = []
        for _ in 0..<count { frames.append(try await nextFrame()) }
        return frames
    }

    func worstMove(frames: Int, after change: () -> Void) async throws -> (points: CGFloat, detail: String) {
        let start = drawnRows()
        var worst: (points: CGFloat, detail: String) = (0, "")
        for (index, rows) in try await recordFrames(frames, after: change).enumerated() {
            let move = move(from: start, to: rows, expected: 0)
            if move.points > worst.points { worst = (move.points, "frame \(index): \(move.detail)") }
        }
        return worst
    }

    /// The largest unexpected move of a row drawn in both frames. No common row counts as lost.
    func move(from old: [Row], to new: [Row], expected: CGFloat) -> (points: CGFloat, detail: String) {
        let before = Dictionary(old.map { ($0.id, $0.top) }, uniquingKeysWith: { first, _ in first })
        let moves = new.compactMap { row in before[row.id].map { (row.id, row.top - $0 - expected) } }
        guard let worst = moves.max(by: { abs($0.1) < abs($1.1) }) else {
            return (.greatestFiniteMagnitude, "no row of the last frame is left: \(old.map(\.id)) → \(new.map(\.id))")
        }
        return (abs(worst.1), "\(worst.0) moved \(worst.1)")
    }
}

/// Calls back once Core Animation has committed the next display frame: what it shows is final.
@MainActor
private final class HoldPlaceFrame: NSObject {
    private let done: () -> Void

    private init(_ done: @escaping () -> Void) {
        self.done = done
    }

    static func afterCommit(_ done: @escaping () -> Void) {
        CADisplayLink(target: HoldPlaceFrame(done), selector: #selector(step(_:))).add(to: .main, forMode: .common)
    }

    @objc private func step(_ link: CADisplayLink) {
        link.invalidate()
        // Core Animation commits from a run loop observer at order 2,000,000.
        let observer = CFRunLoopObserverCreateWithHandler(
            nil, CFRunLoopActivity.beforeWaiting.rawValue, false, 3_000_000
        ) { [done] _, _ in
            MainActor.assumeIsolated { done() }
        }
        CFRunLoopAddObserver(CFRunLoopGetMain(), observer, .commonModes)
    }
}

private struct HoldPlaceItem: Identifiable {
    let id: String
    let height: CGFloat
}

private struct HoldPlaceRow: View {
    let item: HoldPlaceItem

    var body: some View {
        Text(item.id)
            .frame(maxWidth: .infinity, alignment: .leading)
            .frame(height: item.height)
    }
}
