import SwiftUI
import UIKit

struct MessageListTimelineHost<Item: Identifiable, ItemContent: View>: UIViewControllerRepresentable
where Item.ID == String {
    let items: [Item]
    /// Declared change/layout ID sets from `TimelineFrame`. When nil (gallery),
    /// the host diffs ID lists only and reconfigures surviving IDs — never
    /// list-wide `Item` Equatable discovery.
    var applyPacket: MessageListTimelineApplyPacket? = nil
    var scrollController: TimelineScrollController
    var onRefresh: (() async -> Void)?
    /// Composer sits outside this collection view; `keyboardDismissMode` alone
    /// does not reliably resign that first responder, so callers resign on drag.
    var onUserScrollDismissKeyboard: (() -> Void)? = nil
    var canLoadOlder: Bool = false
    var onNearOldestVisible: (() -> Void)? = nil
    var horizontalContentPadding: CGFloat = MessageListTimelineDefaults.horizontalContentPadding
    var topContentPadding: CGFloat = MessageListTimelineDefaults.topContentPadding
    var bottomContentPadding: CGFloat = MessageListTimelineDefaults.bottomContentPadding
    /// Extra scroll clearance under floating chrome (composer), measured from
    /// the host view's bottom edge. Applied via `additionalSafeAreaInsets.bottom`
    /// minus any inherited system bottom inset so home-indicator underlap does
    /// not double-count.
    var bottomOverlayInset: CGFloat = 0
    /// When set, an end-pinned list glides to a new `bottomOverlayInset` on this curve
    /// instead of its spring: the composer morphing between modes or the keyboard moving, so the
    /// rows keep to the composer's edge.
    var bottomOverlayCurve: MessageListTimelineInsetCurve?
    /// Extra scroll clearance under the top float stack (todos / review / sync).
    /// Applied via `additionalSafeAreaInsets.top` so the first message rests
    /// below the overlay while content can still scroll under it.
    var topOverlayInset: CGFloat = 0
    var interItemSpacing: CGFloat = MessageListTimelineDefaults.messageSpacing
    /// A newly inserted item this device just sent. Its arrival scrolls to the end
    /// even when the reader is scrolled away.
    var isLocalSend: ((Item) -> Bool)? = nil
    @ViewBuilder var itemContent: (Item) -> ItemContent

    func makeUIViewController(context: Context) -> MessageListTimelineViewController<Item, ItemContent> {
        let viewController = MessageListTimelineViewController(
            itemContent: itemContent,
            horizontalContentPadding: horizontalContentPadding,
            topContentPadding: topContentPadding,
            bottomContentPadding: bottomContentPadding,
            bottomOverlayInset: bottomOverlayInset,
            topOverlayInset: topOverlayInset,
            interItemSpacing: interItemSpacing
        )
        viewController.scrollController = scrollController
        viewController.onRefresh = onRefresh
        viewController.onUserScrollDismissKeyboard = onUserScrollDismissKeyboard
        viewController.canLoadOlder = canLoadOlder
        viewController.onNearOldestVisible = onNearOldestVisible
        viewController.isLocalSend = isLocalSend
        viewController.updateTextScale(context.environment.openCodeTextScale)
        scrollController.attach(viewController)
        viewController.loadViewIfNeeded()
        viewController.updateRefreshControlAvailability()
        viewController.apply(
            items: items,
            packet: applyPacket,
            animatingDifferences: false
        )
        return viewController
    }

    func updateUIViewController(
        _ viewController: MessageListTimelineViewController<Item, ItemContent>,
        context: Context
    ) {
        viewController.scrollController = scrollController
        viewController.onRefresh = onRefresh
        viewController.onUserScrollDismissKeyboard = onUserScrollDismissKeyboard
        viewController.canLoadOlder = canLoadOlder
        viewController.onNearOldestVisible = onNearOldestVisible
        viewController.isLocalSend = isLocalSend
        viewController.itemContent = itemContent
        viewController.updateBottomOverlayInset(bottomOverlayInset, curve: bottomOverlayCurve)
        viewController.updateTopOverlayInset(topOverlayInset)
        viewController.updateTextScale(context.environment.openCodeTextScale)
        scrollController.attach(viewController)
        viewController.loadViewIfNeeded()
        viewController.updateRefreshControlAvailability()
        // Keep snapshot updates unanimated for now; open-settling still races
        // estimated heights and looks like messages sliding in.
        viewController.apply(
            items: items,
            packet: applyPacket,
            animatingDifferences: false
        )
    }
}

@MainActor
final class MessageListTimelineViewController<Item: Identifiable, ItemContent: View>:
    UIViewController,
    UICollectionViewDelegate,
    TimelineScrollPerforming
where Item.ID == String {
    var scrollController: TimelineScrollController?
    var onRefresh: (() async -> Void)?
    var onUserScrollDismissKeyboard: (() -> Void)?
    var canLoadOlder = false
    var onNearOldestVisible: (() -> Void)?
    var isLocalSend: ((Item) -> Bool)?
    var itemContent: (Item) -> ItemContent
    /// One keyboard focus group across every row: the timeline is a single Tab
    /// stop and the arrow keys move between its controls.
    private let focusGroup = OpenCodeFocusGroupModel(axis: .vertical)

    private let horizontalContentPadding: CGFloat
    private let topContentPadding: CGFloat
    private let bottomContentPadding: CGFloat
    private var bottomOverlayInset: CGFloat
    private var topOverlayInset: CGFloat
    private let interItemSpacing: CGFloat

    private var collectionView: UICollectionView!
    private var dataSource: UICollectionViewDiffableDataSource<String, String>!
    private var itemsByID: [String: Item] = [:]
    private var orderedIDs: [String] = []
    private let rowHeightCache = MessageListTimelineRowHeightCache()
    /// Region text scale (#1044). Hosted cells do not inherit SwiftUI's environment,
    /// so the host passes it into each cell.
    private var textScale: CGFloat = 1
    private var lastAppliedFrameRevision: UInt64?
    private var lastContentHeight: CGFloat = 0
    private var lastViewportHeight: CGFloat = 0
    private var hasCompletedInitialScroll = false
    private var isRestoringOlderPrepend = false
    private var isSettlingInitialLoad = true
    /// The rows of the first scroll to the end have been drawn: from here on an inset change
    /// is seen, so it glides even while the open is still settling.
    private var hasDrawnInitialRows = false
    private var initialRowsLink: CADisplayLink?
    private var initialLoadSettlingTask: Task<Void, Never>?
    /// How long heights settle after open before growth may glide; tests shorten it.
    var initialLoadSettlingDuration: Duration = .milliseconds(MessageListTimelineDefaults.initialLoadSettlingMilliseconds)
    /// Extra top inset so short threads (new session, first message) sit on the
    /// bottom edge instead of the top of the viewport.
    private var bottomAlignmentTopInset: CGFloat = 0
    /// Unpinned content offset to restore after a covering destination (tool
    /// group, Changes) pops. Navigation layout otherwise re-pins to the end.
    private var preservedOffsetY: CGFloat?
    /// Row a reveal is scrolling to; flashed once the scroll lands.
    private var pendingRevealID: String?
    /// Set when an overlay inset changes while pinned to the end. UIKit can apply
    /// the new adjusted inset in a later layout pass (after the async re-pin) and
    /// moves the offset; re-pin right there, before that frame renders. Stays armed
    /// briefly (other inset updates may land first) and drops on user drag.
    private var repinOnAdjustedInsetChange = false
    private var repinOnAdjustedInsetGeneration = 0
    private var isCoveredByNavigation = false
    private var lastLaidOutWidth: CGFloat = 0
    /// Rows on screen before the update or layout pass in progress. See `holdPlaceAfterLayout`.
    private var heldRows: HeldRows? {
        didSet { easedShifts = [:] }
    }
    /// How far each row was already eased since `heldRows` was captured.
    private var easedShifts: [String: CGFloat] = [:]
    /// Keeps `heldRows` from before a snapshot update through every layout pass that settles it.
    private var isSettlingUpdate = false
    /// Offset corrections in a row that still found the rows out of place.
    private var holdCorrections = 0
    /// `restLine` as of the last layout pass with rows; nil before the first.
    private var laidOutRestLine: CGFloat?
    /// UIKit is animating the offset to the end (the scroll-to-end pill).
    private var isAnimatingScrollToEnd = false
    private var userScrollEndTask: Task<Void, Never>?
    /// User must drag toward oldest after the first paint before older pages load.
    private var pendingOlderLoadFromUserScroll = false
    private var didFireOlderLoadThisGesture = false
    private var lastUserScrollOffsetY: CGFloat?
    private var contentSizeObservation: NSKeyValueObservation?
    private var refreshControl: UIRefreshControl?
    /// Enrich publishes coalesce here while the user is actively scrolling so
    /// plain→markdown cell reconfigure does not hitch under a pan.
    private var pendingApplyItems: [Item]?
    private var pendingApplyPacket: MessageListTimelineApplyPacket?
    private var pendingApplyAnimated = false

    /// Test seam: last reconfigure ID set passed to Diffable (declared path).
    private(set) var lastReconfiguredIDs: Set<String> = []
    /// Test seam: whether the last apply used declared IDs (vs gallery fallback).
    private(set) var lastApplyUsedDeclaredIDs = false
    /// Test seam: how many times a Diffable snapshot was submitted.
    private(set) var diffableSnapshotApplyCount = 0
    /// Test seam: current collection offset (navigation cover restore).
    var testContentOffsetY: CGFloat { collectionView.contentOffset.y }
    /// Test seam: a follow glide is easing the offset toward the end.
    var testIsFollowGliding: Bool { isFollowGliding }
    /// Test seam: the open settle in flight, to await its end instead of sleeping past it.
    var testInitialLoadSettlingTask: Task<Void, Never>? { initialLoadSettlingTask }
    /// Test seam: true bottom pin offset for simulating a UIKit jump-to-end.
    var testBottomContentOffsetY: CGFloat { bottomContentOffsetY() }
    /// Test seam: composer overlay line in view coordinates.
    var testComposerLineY: CGFloat {
        collectionView.bounds.height - collectionView.adjustedContentInset.bottom
    }
    /// Test seam: last item frame in view coordinates.
    var testLastItemFrame: CGRect? {
        guard !orderedIDs.isEmpty else { return nil }
        return itemFrameInViewCoordinates(at: orderedIDs.count - 1)
    }
    /// Test seam: item frame in view coordinates for an arbitrary ID.
    func testItemFrame(id: String) -> CGRect? {
        guard let index = orderedIDs.firstIndex(of: id) else { return nil }
        return itemFrameInViewCoordinates(at: index)
    }
    /// Test seam: collection `adjustedContentInset.top`.
    var testAdjustedContentInsetTop: CGFloat { collectionView.adjustedContentInset.top }
    /// Test seam: collection `adjustedContentInset.bottom`.
    var testAdjustedContentInsetBottom: CGFloat { collectionView.adjustedContentInset.bottom }
    /// Test seam: collection `contentSize.height`.
    var testContentHeight: CGFloat { collectionView.contentSize.height }
    /// Test seam: collection `bounds.height`.
    var testBoundsHeight: CGFloat { collectionView.bounds.height }

    private func itemFrameInViewCoordinates(at index: Int) -> CGRect? {
        guard collectionView.numberOfSections > 0,
              collectionView.numberOfItems(inSection: 0) > index,
              let attributes = collectionView.layoutAttributesForItem(
                  at: IndexPath(item: index, section: 0)
              )
        else { return nil }
        return attributes.frame.offsetBy(
            dx: -collectionView.contentOffset.x,
            dy: -collectionView.contentOffset.y
        )
    }

    func testSetContentOffsetY(_ y: CGFloat) {
        collectionView.setContentOffset(CGPoint(x: 0, y: y), animated: false)
        reportGeometry()
    }

    func testFlushPendingApply() {
        flushPendingApplyIfNeeded()
    }

    init(
        itemContent: @escaping (Item) -> ItemContent,
        horizontalContentPadding: CGFloat,
        topContentPadding: CGFloat,
        bottomContentPadding: CGFloat,
        bottomOverlayInset: CGFloat,
        topOverlayInset: CGFloat = 0,
        interItemSpacing: CGFloat
    ) {
        self.itemContent = itemContent
        self.horizontalContentPadding = horizontalContentPadding
        self.topContentPadding = topContentPadding
        self.bottomContentPadding = bottomContentPadding
        self.bottomOverlayInset = bottomOverlayInset
        self.topOverlayInset = topOverlayInset
        self.interItemSpacing = interItemSpacing
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    /// Floating Session Chat composer clearance. Uses `additionalSafeAreaInsets`
    /// so `adjustedContentInset.bottom` grows and end-pin / manual scroll can
    /// park the newest message above the chrome. Section footers and
    /// `contentInset.bottom` alone did not expand scroll range here (LLDB).
    /// Subtract inherited system bottom inset so an edge-to-edge host does not
    /// stack the home indicator on top of the measured composer clearance.
    func updateBottomOverlayInset(_ value: CGFloat, curve: MessageListTimelineInsetCurve? = nil) {
        let inset = max(0, value)
        guard abs(bottomOverlayInset - inset) > 0.5 else {
            applyBottomOverlaySafeArea(repinIfNeeded: false)
            return
        }
        bottomOverlayInset = inset
        applyBottomOverlaySafeArea(repinIfNeeded: true, curve: curve)
    }

    override func viewSafeAreaInsetsDidChange() {
        super.viewSafeAreaInsetsDidChange()
        applyBottomOverlaySafeArea(repinIfNeeded: false)
    }

    private func applyBottomOverlaySafeArea(repinIfNeeded: Bool, curve: MessageListTimelineInsetCurve? = nil) {
        guard isViewLoaded else { return }
        let inheritedBottom = max(0, view.safeAreaInsets.bottom - additionalSafeAreaInsets.bottom)
        let inset = max(0, bottomOverlayInset - inheritedBottom)
        // Read before the inset moves the offset: the change itself makes the list
        // look unpinned for a frame.
        let wasPinned = scrollController?.isPinnedToEnd == true
        // An end-pinned list glides to the new inset (a pill row appearing, the keyboard)
        // instead of jumping. Away from the end nothing may move, so nothing glides.
        let insetWillChange = abs(additionalSafeAreaInsets.bottom - inset) > 0.5
        if repinIfNeeded, wasPinned, insetWillChange, let rows = visibleRowOffsets() {
            // UIKit applies the new adjusted inset in a later layout turn, so the rows
            // have not moved yet. Remember where they are and glide once they have.
            pendingGlide = PendingGlide(
                rows: rows,
                adjustedBottom: collectionView.adjustedContentInset.bottom,
                curve: curve
            )
        }
        if insetWillChange {
            if repinIfNeeded, wasPinned { armRepinOnAdjustedInsetChange() }
            var safe = additionalSafeAreaInsets
            safe.bottom = inset
            additionalSafeAreaInsets = safe
        }
        updateBottomAlignmentInset()
        guard repinIfNeeded, wasPinned || scrollController?.isPinnedToEnd == true else { return }
        repinAndGlideForInsetChange()
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            guard wasPinned || self.scrollController?.isPinnedToEnd == true else { return }
            self.repinAndGlideForInsetChange()
        }
    }

    /// Re-pin, then start the inset glide once the new inset has reached the scroll view. Both
    /// land in one transaction, with no implicit animation, so the offset and the glide's
    /// starting transforms draw in the same frame.
    private func repinAndGlideForInsetChange() {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            repinForInsetChange()
            startPendingGlideIfInsetApplied()
        }
        CATransaction.commit()
    }

    /// Re-pins an end-following list after an overlay inset change, in one step. The inset
    /// glide (`glideRows`) animates the change, so it must not go through the follow glide too:
    /// that animated the inset a second time and left the inset glide no shift to animate. A
    /// follow glide in flight keeps its gap to the new end and goes on closing it.
    private func repinForInsetChange() {
        guard !collectionView.isDragging, !collectionView.isDecelerating else { return }
        guard !isHoldingUserScrollPlace else {
            restoreHeldUserPlaceIfNeeded()
            return
        }
        guard !orderedIDs.isEmpty else { return }
        let y = MessageListTimelineMotion.insetRepinOffset(
            end: bottomContentOffsetY(),
            followGlideGap: isFollowGliding ? followGlideGap : 0
        )
        guard abs(collectionView.contentOffset.y - y) > 0.5 else { return }
        collectionView.setContentOffset(CGPoint(x: 0, y: y), animated: false)
        if orderedIDs.count <= 8 {
            updateBottomAlignmentInset()
        }
        reportGeometry()
    }

    /// A visible row captured before an inset change: its item, frame on screen, and a
    /// snapshot that stands in for it if the change scrolls it out of the viewport.
    private struct GlideRow {
        let indexPath: IndexPath
        let frameInViewport: CGRect
        let snapshot: UIView?
    }

    /// Row positions captured before an inset change, and the adjusted bottom inset they had.
    private struct PendingGlide {
        let rows: [GlideRow]
        let adjustedBottom: CGFloat
        /// The curve to glide on; nil uses the inset spring.
        let curve: MessageListTimelineInsetCurve?
    }

    private var pendingGlide: PendingGlide?

    /// Runs the glide once UIKit has applied the new adjusted inset and the list is re-pinned.
    private func startPendingGlideIfInsetApplied() {
        guard let pending = pendingGlide,
              abs(collectionView.adjustedContentInset.bottom - pending.adjustedBottom) > 0.5
        else { return }
        pendingGlide = nil
        glideRows(from: pending.rows, curve: pending.curve)
    }

    /// Each visible row's frame in the collection view's viewport, keyed by item, not cell:
    /// the inset change can hand a cell to another item.
    private func visibleRowOffsets() -> [GlideRow]? {
        guard hasCompletedInitialScroll, hasDrawnInitialRows,
              !UIAccessibility.isReduceMotionEnabled,
              collectionView.bounds.height > 1
        else { return nil }
        let offsetY = collectionView.contentOffset.y
        let rows = collectionView.indexPathsForVisibleItems.compactMap { indexPath -> GlideRow? in
            guard let cell = collectionView.cellForItem(at: indexPath) else { return nil }
            return GlideRow(
                indexPath: indexPath,
                frameInViewport: cell.frame.offsetBy(dx: 0, dy: -offsetY),
                snapshot: cell.snapshotView(afterScreenUpdates: false)
            )
        }
        return rows.isEmpty ? nil : rows
    }

    /// FLIP: the inset change already moved the rows to their final place. An end-pinned list
    /// moves as one block, so every row now on screen (including rows the change revealed)
    /// starts back by the same distance and glides home together. Rows the change scrolled out
    /// glide out as snapshots instead of vanishing. Only transforms move, so the offset,
    /// geometry reports and end-pin logic never see the glide.
    private func glideRows(from rows: [GlideRow], curve: MessageListTimelineInsetCurve?) {
        // Lay out for the new offset first: until then the visible items are still the old
        // ones, and rows scrolled out would get no stand-in and blink away.
        collectionView.layoutIfNeeded()
        let offsetY = collectionView.contentOffset.y
        let shifts = rows.compactMap { row -> CGFloat? in
            guard let cell = collectionView.cellForItem(at: row.indexPath) else { return nil }
            return row.frameInViewport.minY - (cell.frame.minY - offsetY)
        }.sorted()
        guard !shifts.isEmpty else { return }
        let dy = shifts[shifts.count / 2]
        guard abs(dy) > 0.5, abs(dy) < collectionView.bounds.height else { return }

        let glide = InsetGlide(cells: collectionView.visibleCells, shift: dy)
        insetGlide = glide
        glide.cells.forEach { $0.contentView.transform = CGAffineTransform(translationX: 0, y: dy) }
        let visible = Set(collectionView.indexPathsForVisibleItems)
        let leaving: [UIView] = rows.compactMap { row in
            guard !visible.contains(row.indexPath), let snapshot = row.snapshot else { return nil }
            snapshot.frame = row.frameInViewport.offsetBy(dx: 0, dy: offsetY)
            collectionView.addSubview(snapshot)
            return snapshot
        }
        // The inset change arrives inside UIKit's own layout turn, where nested animations
        // can be suppressed. The offsets above are already set (the rows still draw where
        // they were); start the spring from a clean turn.
        DispatchQueue.main.async { [weak self] in
            glide.hasStarted = true
            let settle = {
                glide.cells.forEach { $0.contentView.transform = .identity }
                leaving.forEach { $0.transform = CGAffineTransform(translationX: 0, y: -dy) }
            }
            let finish = {
                leaving.forEach { $0.removeFromSuperview() }
                if self?.insetGlide === glide { self?.insetGlide = nil }
            }
            // Both are layer animations, which a row that joins the glide can copy.
            if let curve {
                let animator = curve.makeAnimator()
                animator.addAnimations(settle)
                animator.addCompletion { _ in finish() }
                animator.startAnimation()
                return
            }
            UIView.animate(
                withDuration: MessageListTimelineDefaults.insetGlideDuration,
                delay: 0,
                usingSpringWithDamping: MessageListTimelineDefaults.insetGlideDamping,
                initialSpringVelocity: 0,
                options: [.allowUserInteraction, .beginFromCurrentState],
                animations: settle,
                completion: { _ in finish() }
            )
        }
    }

    /// The inset glide in flight: the rows it moves, and how far back they started.
    private final class InsetGlide {
        var cells: [UICollectionViewCell]
        let shift: CGFloat
        /// False until the motion starts, one turn after the rows were put back.
        var hasStarted = false

        init(cells: [UICollectionViewCell], shift: CGFloat) {
            self.cells = cells
            self.shift = shift
        }
    }

    private var insetGlide: InsetGlide?

    /// A row displayed during an inset glide takes the same motion. Drawn at its final place it
    /// sat on, or was covered by, neighbours that were still gliding. Returns false when there
    /// is no glide to join.
    private func joinInsetGlide(_ cell: UICollectionViewCell) -> Bool {
        guard let glide = insetGlide else { return false }
        let layer = cell.contentView.layer
        guard glide.hasStarted else {
            layer.removeAllAnimations()
            cell.contentView.transform = CGAffineTransform(translationX: 0, y: glide.shift)
            if !glide.cells.contains(cell) { glide.cells.append(cell) }
            return true
        }
        // The running animations carry their start time, so a copy stays in step with them.
        let running = glide.cells.lazy
            .filter { $0 !== cell && $0.window != nil }
            .map { other -> [(String, CAAnimation)] in
                let source = other.contentView.layer
                return (source.animationKeys() ?? []).compactMap { key in
                    guard let animation = source.animation(forKey: key) as? CAPropertyAnimation,
                          animation.keyPath?.hasPrefix("transform") == true
                    else { return nil }
                    return (key, animation)
                }
            }
            .first { !$0.isEmpty }
        guard let running else { return false }
        layer.removeAllAnimations()
        cell.contentView.transform = .identity
        running.forEach { layer.add($0.1, forKey: $0.0) }
        return true
    }

    /// A new text size redraws every row and drops the cached heights, which no longer fit.
    func updateTextScale(_ scale: CGFloat) {
        guard scale != textScale else { return }
        textScale = scale
        guard dataSource != nil else { return }
        rowHeightCache.retainOnly(ids: [])
        var snapshot = dataSource.snapshot()
        guard !snapshot.itemIdentifiers.isEmpty else { return }
        snapshot.reconfigureItems(snapshot.itemIdentifiers)
        dataSource.apply(snapshot, animatingDifferences: false)
    }

    func updateTopOverlayInset(_ value: CGFloat) {
        let inset = max(0, value)
        guard abs(topOverlayInset - inset) > 0.5 else {
            applyTopOverlaySafeArea(repinIfNeeded: false)
            return
        }
        topOverlayInset = inset
        applyTopOverlaySafeArea(repinIfNeeded: true)
    }

    private func applyTopOverlaySafeArea(repinIfNeeded: Bool) {
        guard isViewLoaded else { return }
        let inset = topOverlayInset
        // Read before the inset moves the offset. A taller top inset (Syncing or
        // branch pill appearing on open) shifts contentOffset by the inset delta,
        // so the list reads as unpinned and skipped the re-pin: one frame drawn
        // ~46pt low, then a jump back.
        let wasPinned = scrollController?.isPinnedToEnd == true
        if abs(additionalSafeAreaInsets.top - inset) > 0.5 {
            if repinIfNeeded, wasPinned { armRepinOnAdjustedInsetChange() }
            var safe = additionalSafeAreaInsets
            safe.top = inset
            additionalSafeAreaInsets = safe
        }
        updateBottomAlignmentInset()
        guard repinIfNeeded, wasPinned || scrollController?.isPinnedToEnd == true else { return }
        performScrollToEnd(animated: false)
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            guard wasPinned || self.scrollController?.isPinnedToEnd == true else { return }
            self.pinToBottomWithoutAnimation()
        }
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
        configureCollectionView()
        configureDataSource()
        updateRefreshControlAvailability()
        observeContentSize()
        applyBottomOverlaySafeArea(repinIfNeeded: false)
        applyTopOverlaySafeArea(repinIfNeeded: false)
    }

    func updateRefreshControlAvailability() {
        configureRefreshControl()
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        isCoveredByNavigation = true
        initialRowsLink?.isPaused = true
        stopFollowGlide()
        if let collectionView {
            // A pending deceleration end or idle check must not read cover
            // geometry as the user reaching the end.
            scrollController?.interruptUserScrolling(contentOffsetY: collectionView.contentOffset.y)
        }
        preserveUnpinnedScrollPositionIfNeeded()
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        isCoveredByNavigation = false
        initialRowsLink?.isPaused = false
        restorePreservedUnpinnedScrollPositionIfNeeded()
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        restorePreservedUnpinnedScrollPositionIfNeeded()
        reportGeometry()
        // Keep the preserved offset through the appear layout turn so an
        // in-flight pin-to-end (queued while covered) cannot win the race.
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            self.restorePreservedUnpinnedScrollPositionIfNeeded()
            self.reportGeometry()
            self.preservedOffsetY = nil
        }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        guard !isCoveredByNavigation else { return }
        restorePreservedUnpinnedScrollPositionIfNeeded()
        updateBottomAlignmentInset()
        restorePreservedUnpinnedScrollPositionIfNeeded()
        reportGeometry()
    }

    func apply(
        items: [Item],
        packet: MessageListTimelineApplyPacket?,
        animatingDifferences: Bool
    ) {
        guard isViewLoaded, dataSource != nil else { return }

        let isActivelyScrolling =
            collectionView.isDragging
            || collectionView.isDecelerating
            || scrollController?.isUserScrolling == true
        // Required applies (load / refresh / post-send) must never pend under drag.
        if isActivelyScrolling, packet?.isRequired != true {
            pendingApplyItems = items
            pendingApplyPacket = MessageListTimelineApplyPacket.coalescing(
                pendingApplyPacket,
                with: packet
            )
            pendingApplyAnimated = animatingDifferences
            return
        }

        pendingApplyItems = nil
        pendingApplyPacket = nil
        performApply(items: items, packet: packet, animatingDifferences: animatingDifferences)
    }

    private func flushPendingApplyIfNeeded() {
        guard let pendingApplyItems else { return }
        let items = pendingApplyItems
        let packet = pendingApplyPacket
        let animated = pendingApplyAnimated
        self.pendingApplyItems = nil
        self.pendingApplyPacket = nil
        performApply(items: items, packet: packet, animatingDifferences: animated)
    }

    private func performApply(
        items: [Item],
        packet: MessageListTimelineApplyPacket?,
        animatingDifferences: Bool
    ) {
        // Diffable data source asserts on duplicate identifiers. Keep last-wins
        // content and a de-duplicated id list for the snapshot.
        var uniqueItems: [Item] = []
        var seenIDs = Set<String>()
        for item in items.reversed() {
            if seenIDs.insert(item.id).inserted {
                uniqueItems.append(item)
            }
        }
        uniqueItems.reverse()
        let newOrderedIDs = uniqueItems.map(\.id)
        let previousOrderedIDs = orderedIDs
        let previousCount = previousOrderedIDs.count
        let previousIDSet = Set(previousOrderedIDs)

        // Declared packet wins. Nil packet is gallery / legacy fallback only.
        // Never synthesize reconfigure-all with an auto-bumped revision while
        // IDs are stable — that used to run on every SwiftUI
        // `updateUIViewController` (status chrome cleared the packet) and
        // froze Diffable apply in a layout→update loop.
        let resolvedPacket: MessageListTimelineApplyPacket
        if let packet {
            resolvedPacket = packet
            lastApplyUsedDeclaredIDs = true
        } else if newOrderedIDs == previousOrderedIDs {
            itemsByID = Dictionary(uniqueKeysWithValues: uniqueItems.map { ($0.id, $0) })
            lastApplyUsedDeclaredIDs = false
            lastReconfiguredIDs = []
            return
        } else {
            resolvedPacket = MessageListTimelineApplyPacket.reconfigureAllSurviving(
                frameRevision: (lastAppliedFrameRevision ?? 0) &+ 1,
                previousIDs: previousIDSet,
                nextIDs: newOrderedIDs
            )
            lastApplyUsedDeclaredIDs = false
        }

        // Skip without list-wide Item Equatable:
        // 1) Same frameRevision already applied (composer/session-info reuse keeps
        //    declared sets from the original timeline publish — do not re-apply).
        // 2) Empty declared sets + identical ID order (no-op projector frame).
        if newOrderedIDs == previousOrderedIDs {
            if let lastRevision = lastAppliedFrameRevision,
               resolvedPacket.frameRevision == lastRevision
            {
                itemsByID = Dictionary(uniqueKeysWithValues: uniqueItems.map { ($0.id, $0) })
                lastReconfiguredIDs = []
                return
            }
            if resolvedPacket.insertedRowIDs.isEmpty,
               resolvedPacket.changedRowIDs.isEmpty,
               resolvedPacket.removedRowIDs.isEmpty,
               resolvedPacket.layoutChangedRowIDs.isEmpty
            {
                itemsByID = Dictionary(uniqueKeysWithValues: uniqueItems.map { ($0.id, $0) })
                lastAppliedFrameRevision = resolvedPacket.frameRevision
                lastReconfiguredIDs = []
                return
            }
        }

        let layoutAffecting = resolvedPacket.layoutAffectingRowIDs
        let structureAffecting = resolvedPacket.structureAffectingRowIDs
        let isDecorateOnly =
            !layoutAffecting.isEmpty
            && structureAffecting.isEmpty
            && resolvedPacket.grewBottomRowIDs.isEmpty
        let isOlderPrepend =
            !previousOrderedIDs.isEmpty
            && newOrderedIDs.count > previousCount
            && previousIDSet.isSubset(of: Set(newOrderedIDs))
            && newOrderedIDs.first != previousOrderedIDs.first
        let shouldCaptureUnarmedAnchor =
            isOlderPrepend
            || (
                hasCompletedInitialScroll
                && !isSettlingInitialLoad
                && scrollController?.isPinnedToEnd != true
                && scrollController?.isProgrammaticScrolling != true
                && (!layoutAffecting.isEmpty || newOrderedIDs != previousOrderedIDs)
            )
        let visibleAnchor = shouldCaptureUnarmedAnchor ? captureVisibleAnchor(surviving: Set(newOrderedIDs)) : nil
        if isOlderPrepend {
            isRestoringOlderPrepend = true
        }
        // Rows new at the newest edge while following: they fade and rise in when displayed.
        // Not on open or while the reader holds a place up the thread. `arrivalIDs` ignores
        // an older page on its own, so an update that prepends a page and appends a row
        // still fades the new row in, as on Android.
        if !UIAccessibility.isReduceMotionEnabled,
           hasCompletedInitialScroll, !isSettlingInitialLoad,
           scrollController?.isPinnedToEnd == true || isFollowGliding
        {
            pendingArrivalIDs = MessageListTimelineMotion.arrivalIDs(
                previous: previousOrderedIDs,
                next: newOrderedIDs
            )
        } else {
            pendingArrivalIDs = []
        }

        itemsByID = Dictionary(uniqueKeysWithValues: uniqueItems.map { ($0.id, $0) })
        orderedIDs = newOrderedIDs
        rowHeightCache.retainOnly(ids: Set(newOrderedIDs))
        lastAppliedFrameRevision = resolvedPacket.frameRevision

        var snapshot = NSDiffableDataSourceSnapshot<String, String>()
        snapshot.appendSections(["main"])
        snapshot.appendItems(orderedIDs, toSection: "main")

        let existingIDs = Set(dataSource.snapshot().itemIdentifiers)
        let reconfigureIDs = orderedIDs.filter { id in
            existingIDs.contains(id) && resolvedPacket.reconfigureRowIDs.contains(id)
        }
        lastReconfiguredIDs = Set(reconfigureIDs)
        if !reconfigureIDs.isEmpty {
            snapshot.reconfigureItems(reconfigureIDs)
        }

        // Difference animations are off for now — initial load and short-thread
        // bottom alignment still fight estimated heights when inserts animate.
        _ = animatingDifferences
        let appendedLocalSend: Bool = {
            guard let isLocalSend, !isOlderPrepend, newOrderedIDs.count > previousCount else { return false }
            return uniqueItems.contains { !previousIDSet.contains($0.id) && isLocalSend($0) }
        }()
        let applySnapshot = { [weak self] in
            guard let self else { return }
            self.dataSource.apply(snapshot, animatingDifferences: false) { [weak self] in
                guard let self else { return }

                let holdingUserPlace = self.isHoldingUserScrollPlace
                let shouldStayPinned =
                    !holdingUserPlace
                    && (
                        !self.hasCompletedInitialScroll
                        || self.isSettlingInitialLoad
                        || self.scrollController?.isPinnedToEnd == true
                        || self.scrollController?.isProgrammaticScrolling == true
                    )
                let isReconfigureOnly =
                    self.hasCompletedInitialScroll
                    && self.orderedIDs.count == previousCount
                    && layoutAffecting.isEmpty
                    && !reconfigureIDs.isEmpty
                // While heights are still settling after open, skip re-pin on
                // identity-stable updates (warm cache-hit). Re-pinning was
                // re-entering self-sizing and blocking scroll for seconds.
                let skipPinDuringSettle =
                    self.isSettlingInitialLoad
                    && self.hasCompletedInitialScroll
                    && self.orderedIDs.count == previousCount
                if isOlderPrepend {
                    self.scrollController?.noteObservedMessageCount(self.orderedIDs.count)
                } else if shouldStayPinned, visibleAnchor == nil, !isReconfigureOnly, !skipPinDuringSettle,
                   !isDecorateOnly
                {
                    self.pinToBottomWithoutAnimation()
                } else {
                    // Do not force layoutIfNeeded while reading history — enrich
                    // reconfigure of off-screen / partially visible markdown cells
                    // was hitching scrolls for multi-second MainActor layout passes.
                    // Same for warm reopen of unchanged identity rows.
                    self.reportGeometry()
                }

                if !self.hasCompletedInitialScroll, !self.orderedIDs.isEmpty, !isOlderPrepend {
                    self.hasCompletedInitialScroll = true
                    self.beginInitialLoadSettling()
                    self.scrollController?.reset(messageCount: self.orderedIDs.count)
                    if let y = self.scrollController?.userUnpinnedContentOffsetY {
                        // Collection view was recreated under a surviving scroll
                        // controller (push/pop). Do not treat that as a fresh open.
                        self.preservedOffsetY = y
                        self.restorePreservedUnpinnedScrollPositionIfNeeded()
                    } else {
                        self.scrollController?.requestScrollToEnd(animated: false)
                    }
                    return
                }

                if isOlderPrepend {
                    self.hasCompletedInitialScroll = true
                    self.scrollController?.noteObservedMessageCount(self.orderedIDs.count)
                    self.isRestoringOlderPrepend = false
                } else if self.orderedIDs.count != previousCount {
                    self.scrollController?.updateMessageCount(
                        self.orderedIDs.count,
                        appendedLocalSend: appendedLocalSend
                    )
                } else if !structureAffecting.isEmpty {
                    // Declared structure growth with stable count — not decorate-only.
                    self.scrollController?.notifyContentGrew()
                }
            }
        }
        diffableSnapshotApplyCount += 1
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            heldRows = captureHeldRows()
            isSettlingUpdate = true
            holdCorrections = 0
            applySnapshot()
            // Both before this frame draws: the completion above runs on a later turn.
            if let visibleAnchor, heldRows?.followsEnd != true {
                settleVisibleAnchor(visibleAnchor)
            } else {
                settleAppliedUpdate()
            }
            isSettlingUpdate = false
        }
        CATransaction.commit()
    }

    // MARK: - Unarmed visible-anchor capture / restore

    private struct VisibleAnchor {
        let itemID: String
        let offsetFromViewportTop: CGFloat
    }

    /// The first visible row that is still there after the update.
    private func captureVisibleAnchor(surviving ids: Set<String>) -> VisibleAnchor? {
        guard let collectionView, !orderedIDs.isEmpty else { return nil }
        let visible = collectionView.indexPathsForVisibleItems.sorted {
            $0.item < $1.item
        }
        let probe = CGPoint(
            x: collectionView.bounds.midX,
            y: collectionView.contentOffset.y + collectionView.adjustedContentInset.top + 1
        )
        let indexPath =
            visible.first { $0.item < orderedIDs.count && ids.contains(orderedIDs[$0.item]) }
            ?? collectionView.indexPathForItem(at: probe)
            ?? IndexPath(item: 0, section: 0)
        guard indexPath.item < orderedIDs.count else { return nil }
        let itemID = orderedIDs[indexPath.item]
        guard let attributes = collectionView.layoutAttributesForItem(at: indexPath) else { return nil }
        let offsetFromViewportTop = attributes.frame.minY - collectionView.contentOffset.y
        return VisibleAnchor(itemID: itemID, offsetFromViewportTop: offsetFromViewportTop)
    }

    private func restoreVisibleAnchor(_ anchor: VisibleAnchor, preservingMomentum: Bool = false) {
        guard let collectionView else { return }
        guard let index = orderedIDs.firstIndex(of: anchor.itemID) else { return }
        let indexPath = IndexPath(item: index, section: 0)
        guard collectionView.numberOfSections > 0,
              collectionView.numberOfItems(inSection: 0) > indexPath.item,
              let attributes = collectionView.layoutAttributesForItem(at: indexPath)
        else { return }

        let targetY = attributes.frame.minY - anchor.offsetFromViewportTop
        let minY = -collectionView.adjustedContentInset.top
        let maxY = bottomContentOffsetY()
        let clamped = min(max(targetY, minY), maxY)
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            if preservingMomentum {
                // Assigning the offset shifts an in-flight fling instead of
                // cancelling it like `setContentOffset(_:animated:)` does.
                collectionView.contentOffset = CGPoint(x: 0, y: clamped)
            } else {
                collectionView.setContentOffset(CGPoint(x: 0, y: clamped), animated: false)
            }
        }
        CATransaction.commit()
        reportGeometry()
    }

    /// Rows enter at the layout's estimated height. Those that land in the
    /// viewport — e.g. in the rubber-band gap while the user is pulled past the
    /// oldest row — self-size on the next pass, and a single restore then drifts
    /// by their estimate error (the list "snapped back" about one turn). Lay out
    /// the visible region and re-anchor until the anchor row holds still.
    private func settleVisibleAnchor(_ anchor: VisibleAnchor) {
        // Only a fling inside the content keeps its momentum. Pulled past the old
        // top edge, the in-flight motion is the bounce back to that edge (it
        // keeps adding its delta and would slide the rows the older page just
        // filled in); setContentOffset ends it.
        let preservingMomentum =
            collectionView.isDecelerating
            && collectionView.contentOffset.y >= -collectionView.adjustedContentInset.top - 0.5
        restoreVisibleAnchor(anchor, preservingMomentum: preservingMomentum)
        for _ in 0..<3 {
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            UIView.performWithoutAnimation {
                collectionView.layoutIfNeeded()
            }
            CATransaction.commit()
            guard let drift = visibleAnchorDrift(anchor), abs(drift) > 0.5 else { return }
            restoreVisibleAnchor(anchor, preservingMomentum: preservingMomentum)
        }
    }

    private func visibleAnchorDrift(_ anchor: VisibleAnchor) -> CGFloat? {
        guard let index = orderedIDs.firstIndex(of: anchor.itemID),
              collectionView.numberOfSections > 0,
              collectionView.numberOfItems(inSection: 0) > index,
              let attributes = collectionView.layoutAttributesForItem(
                  at: IndexPath(item: index, section: 0)
              )
        else { return nil }
        return attributes.frame.minY - collectionView.contentOffset.y - anchor.offsetFromViewportTop
    }

    /// User scrolled away, or we already saved that place for a navigation cover.
    private var isHoldingUserScrollPlace: Bool {
        preservedOffsetY != nil || scrollController?.userUnpinnedContentOffsetY != nil
    }

    private func preserveUnpinnedScrollPositionIfNeeded() {
        if let y = scrollController?.userUnpinnedContentOffsetY {
            preservedOffsetY = y
            return
        }
        guard collectionView.bounds.height > 1 else { return }
        guard scrollController?.isPinnedToEnd != true else {
            preservedOffsetY = nil
            return
        }
        preservedOffsetY = collectionView.contentOffset.y
    }

    private func restorePreservedUnpinnedScrollPositionIfNeeded() {
        guard let y = preservedOffsetY else { return }
        applyUnpinnedOffset(y)
    }

    /// A pin was attempted while the user is holding a place. Put them back if
    /// the offset has already jumped (navigation layout, warm re-apply).
    private func restoreHeldUserPlaceIfNeeded() {
        let y = preservedOffsetY ?? scrollController?.userUnpinnedContentOffsetY
        guard let y else { return }
        guard abs(collectionView.contentOffset.y - y) > 1 else { return }
        applyUnpinnedOffset(y)
    }

    private func applyUnpinnedOffset(_ y: CGFloat) {
        guard collectionView.bounds.height > 1 else { return }
        let minY = -collectionView.adjustedContentInset.top
        let maxY = bottomContentOffsetY()
        let clamped = min(max(y, minY), maxY)
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            collectionView.setContentOffset(CGPoint(x: 0, y: clamped), animated: false)
        }
        CATransaction.commit()
        reportGeometry()
    }

    func performScrollToEnd(animated: Bool) {
        // Pill clears the user anchor first. Follow and inset re-pins do not,
        // so a held place wins over a programmatic snap.
        if scrollController?.userUnpinnedContentOffsetY != nil {
            restoreHeldUserPlaceIfNeeded()
            return
        }
        preservedOffsetY = nil
        guard !orderedIDs.isEmpty else { return }
        // Match content-growth anchoring: never yank the offset under an
        // active user pan or residual deceleration.
        guard !collectionView.isDragging, !collectionView.isDecelerating else { return }

        // Never call layoutIfNeeded here. On tall self-sizing markdown histories
        // it measures off-screen hosting cells and freezes MainActor for seconds
        // (warm Large-reply reopen), which is exactly when users try to scroll.
        //
        // Always pin to true scrollable extent via bottomContentOffsetY — do not
        // prefer scrollToItem(.bottom), which targets estimated last-cell frames
        // and lands short of section bottom inset / adjustedContentInset.
        let bottomOffset = bottomContentOffsetY()
        let remaining = abs(bottomOffset - collectionView.contentOffset.y)
        // Never animate scroll during open settle; pill taps can animate after
        // only for short remaining distances. Animating through tall markdown
        // histories forces self-sizing of many huge cells mid-flight.
        let allowAnimation =
            animated
            && !isSettlingInitialLoad
            && hasCompletedInitialScroll
            && remaining <= max(collectionView.bounds.height * 2.5, 900)

        if allowAnimation {
            stopFollowGlide()
            isAnimatingScrollToEnd = remaining > 0.5
            // Animated scrolls must not sit inside performWithoutAnimation /
            // CATransaction.disableActions or UIKit cancels the animation.
            collectionView.setContentOffset(CGPoint(x: 0, y: bottomOffset), animated: true)
        } else if glideToBottomIfPossible() {
            // Following growth: the glide reaches the end over a few frames.
            return
        } else {
            isAnimatingScrollToEnd = false
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            UIView.performWithoutAnimation {
                collectionView.setContentOffset(CGPoint(x: 0, y: bottomOffset), animated: false)
                if orderedIDs.count <= 8 {
                    updateBottomAlignmentInset()
                }
            }
            CATransaction.commit()
        }
        reportGeometry()

        // Estimated cell heights often resolve on the next turn; re-pin then
        // without a full layout pass.
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            guard !self.collectionView.isDragging, !self.collectionView.isDecelerating else {
                return
            }
            self.pinToBottomWithoutAnimation()
        }
    }

    func performRevealItem(id: String) {
        guard let index = orderedIDs.firstIndex(of: id),
              collectionView.numberOfSections > 0,
              collectionView.numberOfItems(inSection: 0) > index,
              let attributes = collectionView.layoutAttributesForItem(at: IndexPath(item: index, section: 0))
        else { return }
        preservedOffsetY = nil
        pendingRevealID = id
        // A follow glide would drag the offset back to the end and cancel the reveal scroll.
        stopFollowGlide()
        let visible = collectionView.bounds.inset(by: collectionView.adjustedContentInset)
        if visible.contains(attributes.frame) {
            // Already on screen: no scroll animation will end, so flash now.
            finishPendingReveal()
            return
        }
        // The flash waits for the scroll to land (`scrollViewDidEndScrollingAnimation`).
        collectionView.scrollToItem(at: IndexPath(item: index, section: 0), at: .centeredVertically, animated: true)
    }

    /// The reveal landed: hold the place and flash the row it points at.
    private func finishPendingReveal() {
        guard let id = pendingRevealID else { return }
        pendingRevealID = nil
        reportGeometry()
        scrollController?.noteRevealSettled(contentOffsetY: collectionView.contentOffset.y)
        flashRow(id: id)
    }

    /// Brief tint behind a revealed row so the eye finds it. Drawn in the collection
    /// view at the row's layout frame, not in its reusable cell, so a fast scroll that
    /// reuses the cell cannot carry the tint to another row.
    private func flashRow(id: String) {
        guard let index = orderedIDs.firstIndex(of: id),
              let attributes = collectionView.layoutAttributesForItem(at: IndexPath(item: index, section: 0))
        else { return }
        let flash = UIView(frame: attributes.frame)
        flash.backgroundColor = UIColor(OpenCodeColors.error).withAlphaComponent(0.12)
        flash.layer.cornerRadius = 12
        flash.isUserInteractionEnabled = false
        flash.alpha = 0
        if let background = collectionView.backgroundView {
            collectionView.insertSubview(flash, aboveSubview: background)
        } else {
            collectionView.insertSubview(flash, at: 0)
        }
        UIView.animate(withDuration: 0.2) {
            flash.alpha = 1
        } completion: { _ in
            UIView.animate(withDuration: 0.8, delay: 0.9) {
                flash.alpha = 0
            } completion: { _ in
                flash.removeFromSuperview()
            }
        }
    }

    // MARK: - Holding rows in place

    /// Where the rows on screen were drawn, top to bottom, and what the viewport was then.
    private struct HeldRows {
        struct Row {
            let id: String
            let minY: CGFloat
            let height: CGFloat
        }

        let rows: [Row]
        /// Bottom of the area the list rests on, above the composer.
        let restLine: CGFloat
        /// The list was following the end, so it rests there rather than at the reader's place.
        let followsEnd: Bool
    }

    private var restLine: CGFloat {
        collectionView.bounds.height - collectionView.adjustedContentInset.bottom
    }

    /// The list rests at the end and nothing else is moving it.
    private var isRestingAtEnd: Bool {
        scrollController?.isFollowingEnd == true
            && !isHoldingUserScrollPlace
            && pendingRevealID == nil
            && !isAnimatingScrollToEnd
            && !collectionView.isDragging
            && !collectionView.isDecelerating
    }

    /// Whether the last layout pass left the list at the end, or gliding there. Something else
    /// that moved it since (a status bar tap, VoiceOver, a reveal) is not layout's to undo. The
    /// rest line may have moved since too, with or without the offset following yet.
    private var wasLeftAtEnd: Bool {
        guard let laidOutRestLine, !isFollowGliding else { return true }
        let gap = collectionView.contentSize.height - collectionView.contentOffset.y
            - max(restLine, laidOutRestLine)
        return gap <= 1
    }

    private func captureHeldRows() -> HeldRows? {
        guard let collectionView, collectionView.bounds.height > 1 else { return nil }
        // The cells themselves, not layout attributes: those may already be the new ones.
        let viewport = collectionView.bounds
        let rows = collectionView.subviews.compactMap { view -> HeldRows.Row? in
            guard let cell = view as? MessageListTimelineHostCell, !cell.isHidden, let id = cell.itemID,
                  cell.frame.maxY > viewport.minY, cell.frame.minY < viewport.maxY
            else { return nil }
            return HeldRows.Row(id: id, minY: cell.frame.minY - viewport.minY, height: cell.frame.height)
        }
        return HeldRows(
            rows: rows.sorted { $0.minY < $1.minY },
            restLine: restLine,
            followsEnd: isRestingAtEnd && wasLeftAtEnd
        )
    }

    private func holdPlaceBeforeLayout() {
        guard !isSettlingUpdate else { return }
        heldRows = captureHeldRows()
    }

    /// The one rule for where the list rests after an update or a layout pass, applied before
    /// that frame draws. Following the end, the rows on screen move only by what grew below them.
    /// History loading in above, a turn re-keyed when its earlier half joins it, a row resolving
    /// its estimate or a new width leave the newest rows exactly where they were. Going by the
    /// distance to the end instead took all of those for growth at the end: the list dropped by
    /// their height and glided back.
    private func holdPlaceAfterLayout() {
        guard let collectionView, !isCoveredByNavigation, !orderedIDs.isEmpty else { return }
        let width = collectionView.bounds.width
        let widthChanged = lastLaidOutWidth > 0 && abs(width - lastLaidOutWidth) > 0.5
        lastLaidOutWidth = width
        defer { laidOutRestLine = restLine }
        guard let held = heldRows, held.followsEnd, isRestingAtEnd, collectionView.bounds.height > 1 else {
            holdCorrections = 0
            return
        }
        defer { if !widthChanged { easeRowsAboveGrowth(held) } }
        updateBottomAlignmentInset()
        let end = bottomContentOffsetY()
        // A new width wraps every row again: nothing grew, whatever the rows' heights say.
        let growth = widthChanged ? 0 : growthBelow(held, end: end)
        var target = end
        if growth > 0.5, canGlide(over: growth) {
            target = end - growth
            startFollowGlide(gap: growth)
        } else {
            // Nothing left to close, or too far to be worth animating.
            stopFollowGlide()
        }
        guard abs(collectionView.contentOffset.y - target) > 0.5 else {
            holdCorrections = 0
            return
        }
        // A correction can bring in rows that still have to resize, so it may take a few passes.
        // The limit only stops a layout that never settles.
        guard holdCorrections < MessageListTimelineDefaults.holdCorrectionLimit else { return }
        holdCorrections += 1
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            collectionView.setContentOffset(CGPoint(x: 0, y: target), animated: false)
        }
        CATransaction.commit()
        reportGeometry()
    }

    /// Something grew or shrank between rows on screen: a reply streaming above a message that was
    /// just sent, a notice inserted there. The newest row holds its place, so the rows above it
    /// make the whole move, and they ease into it instead of stepping up by a line at a time.
    private func easeRowsAboveGrowth(_ held: HeldRows) {
        guard hasCompletedInitialScroll, !isSettlingInitialLoad, !UIAccessibility.isReduceMotionEnabled else { return }
        var newestShift: CGFloat?
        for row in held.rows.reversed() {
            guard let indexPath = dataSource.indexPath(for: row.id),
                  let attributes = collectionView.layoutAttributesForItem(at: indexPath)
            else { continue }
            let shift = row.minY - (attributes.frame.minY - collectionView.contentOffset.y)
            guard let newestShift else {
                newestShift = shift
                continue
            }
            let distance = shift - newestShift - (easedShifts[row.id] ?? 0)
            guard abs(distance) > 0.5, abs(distance) < collectionView.bounds.height / 2,
                  let cell = collectionView.cellForItem(at: indexPath) as? MessageListTimelineHostCell
            else { continue }
            easedShifts[row.id, default: 0] += distance
            cell.easeIn(from: distance, clipped: attributes.frame.height > row.height + 0.5)
        }
    }

    /// How far resting at `end` would lift the lowest row that is still there: what grew below
    /// its top. Zero when no row survived, so there is nothing on screen to move. A moved
    /// composer or keyboard lifts the rows too, but that is the inset glide's motion.
    private func growthBelow(_ held: HeldRows, end: CGFloat) -> CGFloat {
        for row in held.rows.reversed() {
            guard let indexPath = dataSource.indexPath(for: row.id),
                  let attributes = collectionView.layoutAttributesForItem(at: indexPath)
            else { continue }
            return row.minY - (attributes.frame.minY - end) - (held.restLine - restLine)
        }
        return 0
    }

    /// Lays out an applied snapshot now, with the rows held in place. Diffable runs its completion
    /// on a later turn, and a frame drawn before that showed the list wherever UIKit had left it.
    private func settleAppliedUpdate() {
        guard heldRows != nil, view.window != nil else { return }
        for _ in 0..<MessageListTimelineDefaults.holdCorrectionLimit {
            let offset = collectionView.contentOffset.y
            collectionView.layoutIfNeeded()
            guard abs(collectionView.contentOffset.y - offset) > 0.5 else { return }
        }
    }

    private func armRepinOnAdjustedInsetChange() {
        repinOnAdjustedInsetChange = true
        repinOnAdjustedInsetGeneration &+= 1
        let generation = repinOnAdjustedInsetGeneration
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { [weak self] in
            guard let self, self.repinOnAdjustedInsetGeneration == generation else { return }
            self.repinOnAdjustedInsetChange = false
            self.pendingGlide = nil
        }
    }

    func scrollViewDidChangeAdjustedContentInset(_ scrollView: UIScrollView) {
        guard repinOnAdjustedInsetChange, !isCoveredByNavigation, !isHoldingUserScrollPlace else { return }
        repinAndGlideForInsetChange()
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        // A follow glide reports when it starts and stops (always "at the end"); reporting
        // each of its frames would only republish the same geometry to SwiftUI.
        if !isFollowGliding {
            reportGeometry()
        }
        guard scrollView.isDragging || scrollView.isTracking else { return }
        scrollController?.beginUserScrolling()
        scrollController?.noteUserScrollOffset(scrollView.contentOffset.y)
        scheduleUserScrollEnd()
        noteUserScrollTowardOldestIfNeeded(scrollView)
    }

    func testNotifyNearOldestIfNeeded() {
        notifyNearOldestIfNeeded()
    }

    func testArmUserScrollTowardOldest() {
        pendingOlderLoadFromUserScroll = true
        didFireOlderLoadThisGesture = false
        hasCompletedInitialScroll = true
        isSettlingInitialLoad = false
    }

    private func noteUserScrollTowardOldestIfNeeded(_ scrollView: UIScrollView) {
        guard pendingOlderLoadFromUserScroll, !didFireOlderLoadThisGesture else { return }
        let y = scrollView.contentOffset.y
        let movedTowardOldest = lastUserScrollOffsetY.map { y < $0 - 0.5 } ?? false
        lastUserScrollOffsetY = y
        guard movedTowardOldest else { return }
        notifyNearOldestIfNeeded()
    }

    private func notifyNearOldestIfNeeded() {
        guard canLoadOlder, !orderedIDs.isEmpty, let collectionView else { return }
        guard hasCompletedInitialScroll, !isSettlingInitialLoad else { return }
        guard pendingOlderLoadFromUserScroll, !didFireOlderLoadThisGesture else { return }
        let visible = collectionView.indexPathsForVisibleItems.sorted { $0.item < $1.item }
        let oldestVisible = visible.first?.item == 0
        let nearTop =
            collectionView.contentOffset.y
            <= -collectionView.adjustedContentInset.top + MessageListTimelineDefaults.autoFollowTolerance
        guard oldestVisible || nearTop else { return }
        didFireOlderLoadThisGesture = true
        onNearOldestVisible?()
    }

    func scrollViewWillBeginDragging(_ scrollView: UIScrollView) {
        stopFollowGlide()
        onUserScrollDismissKeyboard?()
        scrollController?.beginUserScrolling()
        pendingOlderLoadFromUserScroll = true
        didFireOlderLoadThisGesture = false
        lastUserScrollOffsetY = scrollView.contentOffset.y
        repinOnAdjustedInsetChange = false
        pendingGlide = nil
        // The user took over before the reveal landed: no flash.
        pendingRevealID = nil
        isAnimatingScrollToEnd = false
    }

    func scrollViewDidEndDragging(_ scrollView: UIScrollView, willDecelerate decelerate: Bool) {
        if !decelerate {
            finishUserScroll(scrollView)
        }
    }

    func scrollViewDidEndDecelerating(_ scrollView: UIScrollView) {
        finishUserScroll(scrollView)
    }

    func performEndUserScroll() {
        // isDragging stays true through the coast; isTracking is the finger.
        guard !collectionView.isTracking else { return }
        if collectionView.isDecelerating {
            // Setting the current offset stops the coast where it is.
            collectionView.setContentOffset(collectionView.contentOffset, animated: false)
        }
        finishUserScroll(collectionView)
    }

    private func finishUserScroll(_ scrollView: UIScrollView) {
        scrollController?.endUserScrolling(contentOffsetY: scrollView.contentOffset.y)
        flushPendingApplyIfNeeded()
    }

    func scrollViewDidEndScrollingAnimation(_ scrollView: UIScrollView) {
        isAnimatingScrollToEnd = false
        reportGeometry()
        finishPendingReveal()
    }

    private func configureCollectionView() {
        let layout = UICollectionViewCompositionalLayout { [weak self] _, environment in
            guard let self else { return nil }

            let itemSize = NSCollectionLayoutSize(
                widthDimension: .fractionalWidth(1),
                heightDimension: .estimated(MessageListTimelineDefaults.estimatedRowHeight)
            )
            let item = NSCollectionLayoutItem(layoutSize: itemSize)
            let group = NSCollectionLayoutGroup.vertical(layoutSize: itemSize, subitems: [item])
            let section = NSCollectionLayoutSection(group: group)
            section.interGroupSpacing = self.interItemSpacing
            section.contentInsets = NSDirectionalEdgeInsets(
                top: self.topContentPadding,
                leading: self.horizontalContentPadding,
                bottom: self.bottomContentPadding,
                trailing: self.horizontalContentPadding
            )
            _ = environment
            return section
        }

        let collectionView = MessageListTimelineCollectionView(frame: view.bounds, collectionViewLayout: layout)
        collectionView.onWillLayout = { [weak self] in self?.holdPlaceBeforeLayout() }
        collectionView.onDidLayout = { [weak self] in self?.holdPlaceAfterLayout() }
        collectionView.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        collectionView.backgroundColor = .clear
        collectionView.alwaysBounceVertical = true
        collectionView.contentInsetAdjustmentBehavior = .automatic
        collectionView.delegate = self
        collectionView.keyboardDismissMode = .onDrag
        collectionView.decelerationRate = MessageListTimelineDefaults.decelerationRate
        // Prefer lighter invalidation: including constraints re-measured tall
        // markdown cells aggressively during open and blocked scrolling.
        collectionView.selfSizingInvalidation = .enabled
        view.addSubview(collectionView)
        self.collectionView = collectionView
    }

    private func configureDataSource() {
        let cellRegistration = UICollectionView.CellRegistration<
            MessageListTimelineHostCell,
            String
        > { [weak self] cell, _, itemID in
            guard let self, let item = self.itemsByID[itemID] else { return }
            cell.itemID = itemID
            cell.heightCache = self.rowHeightCache
            cell.estimatedHeightSeed = self.estimatedHeightSeed(for: item)
            let focusGroup = self.focusGroup
            let textScale = self.textScale
            cell.contentConfiguration = UIHostingConfiguration {
                self.itemContent(item)
                    .openCodeFocusGroup(focusGroup)
                    .openCodeLibraryTheme()
                    .environment(\.openCodeTextScale, textScale)
                    // Its own height even in a cell that is too short, so the cell can tell.
                    .fixedSize(horizontal: false, vertical: true)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { [weak cell] height in
                        cell?.noteContentHeight(height, for: itemID)
                    }
            }
            .margins(.all, 0)
            .minSize(width: 0, height: 0)
        }

        dataSource = UICollectionViewDiffableDataSource<String, String>(
            collectionView: collectionView
        ) { collectionView, indexPath, itemID in
            collectionView.dequeueConfiguredReusableCell(
                using: cellRegistration,
                for: indexPath,
                item: itemID
            )
        }
    }

    private func estimatedHeightSeed(for item: Item) -> CGFloat {
        if let estimating = item as? any MessageListTimelineHeightEstimating {
            return estimating.timelineRowHeightEstimate
        }
        return MessageListTimelineDefaults.estimatedRowHeight
    }

    private func configureRefreshControl() {
        guard onRefresh != nil else {
            collectionView.refreshControl = nil
            refreshControl = nil
            return
        }

        if refreshControl == nil {
            let control = UIRefreshControl()
            control.addTarget(self, action: #selector(handleRefresh), for: .valueChanged)
            refreshControl = control
        }
        collectionView.refreshControl = refreshControl
    }

    @objc
    private func handleRefresh() {
        guard let onRefresh else {
            refreshControl?.endRefreshing()
            return
        }

        Task { @MainActor in
            await onRefresh()
            refreshControl?.endRefreshing()
        }
    }

    private func observeContentSize() {
        contentSizeObservation = collectionView.observe(\.contentSize, options: [.old, .new]) {
            [weak self] _, change in
            guard let self else { return }
            let newHeight = change.newValue?.height ?? 0
            let oldHeight = change.oldValue?.height ?? 0
            // Must run synchronously on the main thread. Hopping through Task
            // leaves a visible frame where the prior message slides in.
            if Thread.isMainThread {
                MainActor.assumeIsolated {
                    self.handleContentSizeChange(newHeight: newHeight, oldHeight: oldHeight)
                }
            } else {
                Task { @MainActor [weak self] in
                    self?.handleContentSizeChange(newHeight: newHeight, oldHeight: oldHeight)
                }
            }
        }
    }

    private func handleContentSizeChange(newHeight: CGFloat, oldHeight: CGFloat) {
        let previousHeight = lastContentHeight
        lastContentHeight = newHeight
        let grewBy = newHeight - max(previousHeight, oldHeight)
        if isRestoringOlderPrepend {
            reportGeometry()
            return
        }
        updateBottomAlignmentInset()
        // `holdPlaceAfterLayout` places a list that rests at the end once the pass is done.
        if grewBy > 0.5, heldRows?.followsEnd != true || !isRestingAtEnd {
            // Anchor as soon as we have items, including before the first
            // scroll-to-end completion callback runs.
            if hasCompletedInitialScroll
                || (!orderedIDs.isEmpty && scrollController?.isProgrammaticScrolling == true)
            {
                anchorBottomForContentGrowth(delta: grewBy)
            } else if !orderedIDs.isEmpty {
                pinToBottomWithoutAnimation()
            }
        }
        reportGeometry()
        guard grewBy > 0.5, hasCompletedInitialScroll else { return }
        scrollController?.notifyContentGrew()
    }

    private func reportGeometry() {
        guard !isCoveredByNavigation else { return }
        guard let collectionView else { return }
        let viewportHeight = collectionView.bounds.height
        guard viewportHeight > 1 else { return }
        let contentHeight = collectionView.contentSize.height
        // A follow glide is on its way to the end: report it there, so the gap it is closing
        // never reads as the reader scrolling away (which would disarm follow).
        let distanceFromBottom = isFollowGliding ? 0 : max(
            0,
            contentHeight
                - collectionView.contentOffset.y
                - viewportHeight
                + collectionView.adjustedContentInset.bottom
        )
        let previousViewportHeight = lastViewportHeight
        lastViewportHeight = viewportHeight
        scrollController?.updateGeometry(
            distanceFromBottom: distanceFromBottom,
            viewportHeight: viewportHeight,
            contentHeight: contentHeight
        )

        guard hasCompletedInitialScroll else { return }
        if previousViewportHeight > 0, viewportHeight + 0.5 < previousViewportHeight {
            scrollController?.notifyContentGrew()
        }
    }

    private func bottomContentOffsetY() -> CGFloat {
        MessageListTimelineBottomOffset.y(
            contentHeight: collectionView.contentSize.height,
            viewportHeight: collectionView.bounds.height,
            adjustedTopInset: collectionView.adjustedContentInset.top,
            adjustedBottomInset: collectionView.adjustedContentInset.bottom
        )
    }

    private func updateBottomAlignmentInset() {
        guard collectionView.bounds.height > 0 else { return }
        // Avoid layoutIfNeeded here: viewDidLayoutSubviews + pin paths already
        // call this frequently, and full self-sizing of large histories hangs UI.

        let systemTopInset = max(0, collectionView.adjustedContentInset.top - bottomAlignmentTopInset)
        let bottomInset = collectionView.adjustedContentInset.bottom
        let availableHeight = collectionView.bounds.height - systemTopInset - bottomInset
        let targetInset = max(0, availableHeight - collectionView.contentSize.height)
        guard abs(targetInset - bottomAlignmentTopInset) > 0.5 else { return }

        let keepPinned =
            !isHoldingUserScrollPlace
            && !isRestoringOlderPrepend
            && (
                !hasCompletedInitialScroll
                || scrollController?.isPinnedToEnd == true
                || scrollController?.isProgrammaticScrolling == true
                || orderedIDs.count <= 1
            )

        bottomAlignmentTopInset = targetInset
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            collectionView.contentInset.top = targetInset
            collectionView.verticalScrollIndicatorInsets.top = targetInset
            if keepPinned,
               !orderedIDs.isEmpty,
               !collectionView.isDragging,
               !collectionView.isDecelerating
            {
                collectionView.setContentOffset(
                    CGPoint(x: 0, y: bottomContentOffsetY()),
                    animated: false
                )
            }
        }
        CATransaction.commit()
    }

    private func pinToBottomWithoutAnimation() {
        guard !collectionView.isDragging, !collectionView.isDecelerating else { return }
        guard !isHoldingUserScrollPlace else {
            restoreHeldUserPlaceIfNeeded()
            return
        }
        guard !orderedIDs.isEmpty else { return }
        if glideToBottomIfPossible() { return }

        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            // True scrollable extent — not scrollToItem(.bottom), which misses
            // section bottom padding and fights estimated last-cell frames.
            collectionView.setContentOffset(
                CGPoint(x: 0, y: bottomContentOffsetY()),
                animated: false
            )
            // Short threads still need the top inset so content sits on the bottom edge.
            if orderedIDs.count <= 8 {
                updateBottomAlignmentInset()
            }
        }
        CATransaction.commit()
        reportGeometry()
    }

    private func anchorBottomForContentGrowth(delta: CGFloat) {
        guard !isHoldingUserScrollPlace else { return }
        let shouldAnchor =
            !hasCompletedInitialScroll
            || scrollController?.isPinnedToEnd == true
            || scrollController?.isProgrammaticScrolling == true
        guard shouldAnchor, !collectionView.isDragging, !collectionView.isDecelerating else {
            return
        }
        if glideToBottomIfPossible() { return }

        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            collectionView.contentOffset.y += delta
        }
        CATransaction.commit()
    }

    // MARK: - Follow glide

    private var followGlideLink: CADisplayLink?
    private var followGlideLastTimestamp: CFTimeInterval = 0
    /// Points per second toward the end, kept when a new batch moves the target mid-glide.
    private var followGlideVelocity: CGFloat = 0
    /// How far the glide still is from the end, as of its last frame or retarget. An inset
    /// change re-pins to this gap from the new end, whether or not UIKit has already clamped
    /// the offset for the new inset.
    private var followGlideGap: CGFloat = 0
    private var isFollowGliding: Bool { followGlideLink != nil }

    /// Following the end in a list taller than the viewport, with nobody touching it.
    /// Short threads keep the bottom-alignment inset path; open settle keeps snapping.
    private var canFollowGlide: Bool {
        !UIAccessibility.isReduceMotionEnabled
            && hasCompletedInitialScroll
            && !isSettlingInitialLoad
            && !isRestoringOlderPrepend
            && pendingRevealID == nil
            && !isHoldingUserScrollPlace
            && !isCoveredByNavigation
            && bottomAlignmentTopInset < 0.5
            && !collectionView.isDragging
            && !collectionView.isDecelerating
    }

    /// Starts (or retargets) a glide to the end. False when the caller should snap instead.
    private func glideToBottomIfPossible() -> Bool {
        guard canFollowGlide else {
            stopFollowGlide()
            return false
        }
        let distance = bottomContentOffsetY() - collectionView.contentOffset.y
        let limit = collectionView.bounds.height * MessageListTimelineMotion.followGlideMaxViewports
        guard distance > 0.5, distance <= limit else {
            // Already there (keep any glide in flight), or too far to be worth animating.
            if distance > limit { stopFollowGlide() }
            return isFollowGliding && distance > 0.5
        }
        startFollowGlide(gap: distance)
        return true
    }

    private func canGlide(over distance: CGFloat) -> Bool {
        canFollowGlide && distance <= collectionView.bounds.height * MessageListTimelineMotion.followGlideMaxViewports
    }

    private func startFollowGlide(gap: CGFloat) {
        followGlideGap = gap
        isAnimatingScrollToEnd = false
        if followGlideLink == nil {
            let proxy = MessageListTimelineDisplayLinkProxy(owner: self) { owner, link in
                owner.stepFollowGlide(link)
            }
            let link = CADisplayLink(
                target: proxy,
                selector: #selector(MessageListTimelineDisplayLinkProxy.step(_:))
            )
            link.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 120, preferred: 120)
            followGlideLastTimestamp = 0
            followGlideVelocity = 0
            link.add(to: .main, forMode: .common)
            followGlideLink = link
            reportGeometry()
        }
    }

    private func stepFollowGlide(_ link: CADisplayLink) {
        guard canFollowGlide else {
            stopFollowGlide()
            return
        }
        let target = bottomContentOffsetY()
        let y = collectionView.contentOffset.y
        let dt = followGlideLastTimestamp == 0
            ? link.targetTimestamp - link.timestamp
            : link.timestamp - followGlideLastTimestamp
        followGlideLastTimestamp = link.timestamp
        let step = MessageListTimelineMotion.followGlideStep(
            from: y,
            to: target,
            velocity: followGlideVelocity,
            dt: dt
        )
        let next = step.offset
        followGlideVelocity = step.velocity
        followGlideGap = target - next
        let done = next == target
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        UIView.performWithoutAnimation {
            collectionView.contentOffset.y = next
        }
        CATransaction.commit()
        if done { stopFollowGlide() }
    }

    private func stopFollowGlide() {
        guard let link = followGlideLink else { return }
        link.invalidate()
        followGlideLink = nil
        followGlideGap = 0
        reportGeometry()
    }

    // MARK: - Row arrival

    /// Rows inserted at the newest edge while following; each fades and rises in once.
    private var pendingArrivalIDs: Set<String> = []

    func collectionView(
        _ collectionView: UICollectionView,
        willDisplay cell: UICollectionViewCell,
        forItemAt indexPath: IndexPath
    ) {
        guard let id = dataSource.itemIdentifier(for: indexPath),
              pendingArrivalIDs.remove(id) != nil
        else {
            // A reused cell may still carry an unfinished arrival.
            if joinInsetGlide(cell) {
                cell.contentView.alpha = 1
            } else if cell.contentView.alpha < 1 || cell.contentView.transform != .identity {
                cell.contentView.layer.removeAllAnimations()
                cell.contentView.alpha = 1
                cell.contentView.transform = .identity
            }
            return
        }
        // During an inset glide the row moves with its neighbours and only fades in.
        let joinedGlide = joinInsetGlide(cell)
        cell.contentView.alpha = 0
        if !joinedGlide {
            cell.contentView.transform = CGAffineTransform(translationX: 0, y: MessageListTimelineMotion.arrivalRise)
        }
        // willDisplay runs inside the apply's performWithoutAnimation; animate on the next turn.
        DispatchQueue.main.async { [weak self, weak cell] in
            guard let self, let cell else { return }
            // The cell may have been reused for another row before this turn: settle it
            // without animating rather than fade in the wrong row.
            guard let indexPath = self.collectionView.indexPath(for: cell),
                  self.dataSource.itemIdentifier(for: indexPath) == id
            else {
                cell.contentView.alpha = 1
                cell.contentView.transform = .identity
                return
            }
            UIView.animate(
                withDuration: MessageListTimelineMotion.arrivalDuration,
                delay: 0,
                options: [.curveEaseOut, .allowUserInteraction, .beginFromCurrentState]
            ) {
                cell.contentView.alpha = 1
                if !joinedGlide { cell.contentView.transform = .identity }
            }
        }
    }

    private func scheduleUserScrollEnd() {
        userScrollEndTask?.cancel()
        userScrollEndTask = Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(200))
            guard !Task.isCancelled else { return }
            guard let collectionView,
                  !collectionView.isDragging,
                  !collectionView.isDecelerating
            else { return }
            scrollController?.endUserScrolling(contentOffsetY: collectionView.contentOffset.y)
            flushPendingApplyIfNeeded()
        }
    }

    /// Waits until the rows have been on screen for a frame: insets still being measured for
    /// that first frame (the composer) are applied at once.
    private func noteInitialRowsDrawn() {
        hasDrawnInitialRows = false
        initialRowsLink?.invalidate()
        var frames = 0
        let proxy = MessageListTimelineDisplayLinkProxy(owner: self) { owner, link in
            guard owner.viewIfLoaded?.window != nil else { return }
            frames += 1
            guard frames >= MessageListTimelineDefaults.initialRowsDrawnFrames else { return }
            owner.hasDrawnInitialRows = true
            owner.initialRowsLink = nil
            link.invalidate()
        }
        let link = CADisplayLink(target: proxy, selector: #selector(MessageListTimelineDisplayLinkProxy.step(_:)))
        link.add(to: .main, forMode: .common)
        initialRowsLink = link
    }

    private func beginInitialLoadSettling() {
        isSettlingInitialLoad = true
        noteInitialRowsDrawn()
        initialLoadSettlingTask?.cancel()
        initialLoadSettlingTask = Task { @MainActor in
            try? await Task.sleep(for: self.initialLoadSettlingDuration)
            guard !Task.isCancelled else { return }
            self.isSettlingInitialLoad = false
        }
    }
}
