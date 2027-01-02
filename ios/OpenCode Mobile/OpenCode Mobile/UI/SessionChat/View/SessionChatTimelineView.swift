import SwiftUI
import UIKit

struct SessionChatTimelineViewProps {
    let timeline: SessionChatTimelineState
    let messages: [SessionChatRow]
    let timelineFrame: TimelineFrame
    let isRefreshing: Bool
    let hasOlder: Bool
    let isLoadingOlder: Bool
    let errorMessage: String?
    let sessionBranchPill: SessionChatBranchPillUiState?
    let syncingIndicatorLabel: String?
    let workingIndicatorLabel: SessionTurnLabel?
    let workingIndicatorFading: Bool
    /// A thought streams at the end of the turn: the turn pill reads Thinking and opens it (#1118).
    let isThinking: Bool
    /// The turn is running and not waiting on the user: what makes a rail or card live.
    let isTurnWorking: Bool
    /// The server reports the session busy (or compacting), whether or not the turn waits on the user.
    let isTurnActive: Bool
    /// A permission or question waits on the user.
    let isAwaitingUser: Bool
    let sessionTodosVisible: Bool
    let sessionTodoCompletedCount: Int
    let sessionTodoTotalCount: Int
    let sessionTodoActivePreview: String?
    let hideFloatStack: Bool
    /// Hide rate-limit and quota marks while the composer retry status is showing.
    let hideLiveRetryFailures: Bool
    /// The session is retrying: the composer owns the countdown, so failure marks show none.
    let hideRetryCountdown: Bool
    /// Extra bottom inset so the timeline can scroll under a floating composer.
    let bottomOverlayInset: CGFloat
    /// Set while the composer morphs between modes: the end-pinned list follows its edge on this curve.
    let bottomOverlayCurve: MessageListTimelineInsetCurve?
    /// Solid height of the composer scrim, drawn over the list and under the floating pills.
    /// Nil when the composer style has no scrim.
    let composerScrimHeight: CGFloat?
    /// Bottom-left live activity from the screen (btw, queued). The timeline adds request failed.
    let activityItems: [SessionChatActivityItem]
    /// The keyboard is up: the activity pill goes compact and the other corners hide.
    let keyboardVisible: Bool
    let onActivityTap: (SessionChatActivityItem) -> Void
    let onActivityClose: (SessionChatActivityItem) -> Void
    let onRefresh: () async -> Void
    let onRetry: () async -> Void
    let onLoadOlder: () -> Void
    let onSessionBranchTap: () -> Void
    let onSessionBranchCopied: () -> Void
    let onSessionTodosTap: () -> Void
    let onMessageActionsTap: (SessionChatMessageActionsTarget) -> Void
    let onToolDetailTap: (SessionChatToolDetailTarget) -> Void
    let onToolGroupTap: (SessionChatToolGroupTarget) -> Void
    let onChildSessionTap: (String, String) -> Void
    let onChangesReviewTap: (String, String?) -> Void
    let onUserScrollDismissKeyboard: () -> Void
    let supportsSessionMessageDiff: Bool
    /// Step rails whose earlier settled steps are unfolded (Screen Model state).
    let unfoldedStepRails: Set<String>
    let onToggleStepRailFold: (String) -> Void
    /// The activity card whose live sheet is open (Screen Model state).
    let presentedActivityCard: String?
    /// The presented card's step whose detail the sheet shows (Screen Model state).
    let activityCardDetailStepId: String?
    /// Observed activity of running child sessions on activity cards, by child session id.
    let childActivities: [String: SessionChatChildActivity]
    /// What the trailing activity card's footer band shows after the footer hold (Screen Model state).
    let activityCardFooters: [String: SessionChatActivityFooter]
    /// In-flight steps not rendered yet (Screen Model's step entry debounce).
    let debouncedStepIDs: Set<String>
    let onOpenActivityCard: (String) -> Void
    let onDismissActivityCard: () -> Void
    let onOpenActivityCardStep: (String) -> Void
    let onCloseActivityCardStep: () -> Void
    /// Catalog names for model-switch notices.
    let noticeModelNames: TimelineNoticeModelNames
    /// The session's `/goal`: pill, Goal set rows and status row.
    let goal: SessionChatGoalTimelineContext

    init(
        timeline: SessionChatTimelineState,
        messages: [SessionChatRow],
        timelineFrame: TimelineFrame = .empty,
        isRefreshing: Bool,
        hasOlder: Bool = false,
        isLoadingOlder: Bool = false,
        errorMessage: String?,
        sessionBranchPill: SessionChatBranchPillUiState? = nil,
        syncingIndicatorLabel: String? = nil,
        workingIndicatorLabel: SessionTurnLabel? = nil,
        workingIndicatorFading: Bool = false,
        isThinking: Bool = false,
        isTurnWorking: Bool = false,
        isTurnActive: Bool = false,
        isAwaitingUser: Bool = false,
        sessionTodosVisible: Bool = false,
        sessionTodoCompletedCount: Int = 0,
        sessionTodoTotalCount: Int = 0,
        sessionTodoActivePreview: String? = nil,
        hideFloatStack: Bool = false,
        hideLiveRetryFailures: Bool = false,
        hideRetryCountdown: Bool = false,
        bottomOverlayInset: CGFloat = 0,
        bottomOverlayCurve: MessageListTimelineInsetCurve? = nil,
        composerScrimHeight: CGFloat? = nil,
        activityItems: [SessionChatActivityItem] = [],
        keyboardVisible: Bool = false,
        onActivityTap: @escaping (SessionChatActivityItem) -> Void = { _ in },
        onActivityClose: @escaping (SessionChatActivityItem) -> Void = { _ in },
        onRefresh: @escaping () async -> Void,
        onRetry: @escaping () async -> Void = {},
        onLoadOlder: @escaping () -> Void = {},
        onSessionBranchTap: @escaping () -> Void = {},
        onSessionBranchCopied: @escaping () -> Void = {},
        onSessionTodosTap: @escaping () -> Void = {},
        onMessageActionsTap: @escaping (SessionChatMessageActionsTarget) -> Void,
        onToolDetailTap: @escaping (SessionChatToolDetailTarget) -> Void = { _ in },
        onToolGroupTap: @escaping (SessionChatToolGroupTarget) -> Void = { _ in },
        onChildSessionTap: @escaping (String, String) -> Void = { _, _ in },
        onChangesReviewTap: @escaping (String, String?) -> Void = { _, _ in },
        onUserScrollDismissKeyboard: @escaping () -> Void = {},
        supportsSessionMessageDiff: Bool = true,
        unfoldedStepRails: Set<String> = [],
        onToggleStepRailFold: @escaping (String) -> Void = { _ in },
        presentedActivityCard: String? = nil,
        activityCardDetailStepId: String? = nil,
        childActivities: [String: SessionChatChildActivity] = [:],
        activityCardFooters: [String: SessionChatActivityFooter] = [:],
        debouncedStepIDs: Set<String> = [],
        onOpenActivityCard: @escaping (String) -> Void = { _ in },
        onDismissActivityCard: @escaping () -> Void = {},
        onOpenActivityCardStep: @escaping (String) -> Void = { _ in },
        onCloseActivityCardStep: @escaping () -> Void = {},
        noticeModelNames: TimelineNoticeModelNames = .empty,
        goal: SessionChatGoalTimelineContext = .none
    ) {
        self.timeline = timeline
        self.messages = messages
        self.timelineFrame = timelineFrame
        self.isRefreshing = isRefreshing
        self.hasOlder = hasOlder
        self.isLoadingOlder = isLoadingOlder
        self.errorMessage = errorMessage
        self.sessionBranchPill = sessionBranchPill
        self.syncingIndicatorLabel = syncingIndicatorLabel
        self.workingIndicatorLabel = workingIndicatorLabel
        self.workingIndicatorFading = workingIndicatorFading
        self.isThinking = isThinking
        self.isTurnWorking = isTurnWorking
        self.isTurnActive = isTurnActive
        self.isAwaitingUser = isAwaitingUser
        self.sessionTodosVisible = sessionTodosVisible
        self.sessionTodoCompletedCount = sessionTodoCompletedCount
        self.sessionTodoTotalCount = sessionTodoTotalCount
        self.sessionTodoActivePreview = sessionTodoActivePreview
        self.hideFloatStack = hideFloatStack
        self.hideLiveRetryFailures = hideLiveRetryFailures
        self.hideRetryCountdown = hideRetryCountdown
        self.bottomOverlayInset = bottomOverlayInset
        self.bottomOverlayCurve = bottomOverlayCurve
        self.composerScrimHeight = composerScrimHeight
        self.activityItems = activityItems
        self.keyboardVisible = keyboardVisible
        self.onActivityTap = onActivityTap
        self.onActivityClose = onActivityClose
        self.onRefresh = onRefresh
        self.onRetry = onRetry
        self.onLoadOlder = onLoadOlder
        self.onSessionBranchTap = onSessionBranchTap
        self.onSessionBranchCopied = onSessionBranchCopied
        self.onSessionTodosTap = onSessionTodosTap
        self.onMessageActionsTap = onMessageActionsTap
        self.onToolDetailTap = onToolDetailTap
        self.onToolGroupTap = onToolGroupTap
        self.onChildSessionTap = onChildSessionTap
        self.onChangesReviewTap = onChangesReviewTap
        self.onUserScrollDismissKeyboard = onUserScrollDismissKeyboard
        self.supportsSessionMessageDiff = supportsSessionMessageDiff
        self.unfoldedStepRails = unfoldedStepRails
        self.onToggleStepRailFold = onToggleStepRailFold
        self.presentedActivityCard = presentedActivityCard
        self.activityCardDetailStepId = activityCardDetailStepId
        self.childActivities = childActivities
        self.activityCardFooters = activityCardFooters
        self.debouncedStepIDs = debouncedStepIDs
        self.onOpenActivityCard = onOpenActivityCard
        self.onDismissActivityCard = onDismissActivityCard
        self.onOpenActivityCardStep = onOpenActivityCardStep
        self.onCloseActivityCardStep = onCloseActivityCardStep
        self.noticeModelNames = noticeModelNames
        self.goal = goal
    }
}

struct SessionChatTimelineView: View {
    let props: SessionChatTimelineViewProps

    var body: some View {
        Group {
            switch props.timeline {
            case .creating:
                OpenCodeStatusStack(
                    title: "timeline.state.creating_title",
                    subtitle: "timeline.state.creating_subtitle",
                    accessibilityIdentifier: "sessionChatCreating"
                )
            case .loading:
                OpenCodeStatusStack(
                    title: "timeline.state.loading_title",
                    subtitle: "timeline.state.loading_subtitle",
                    accessibilityIdentifier: "sessionChatLoading"
                )
            case .empty:
                VStack {
                    Spacer()
                    Text("timeline.state.empty")
                        .font(OpenCodeTypography.body)
                        .foregroundStyle(OpenCodeColors.textBase)
                        .padding(.horizontal, 16)
                    Spacer()
                }
            case .error:
                OpenCodeEmptyState(
                    title: "timeline.state.error_title",
                    message: .verbatim(props.errorMessage, fallback: "timeline.state.error_fallback"),
                    primaryAction: OpenCodeEmptyStateAction(title: "timeline.state.retry") {
                        Task { await props.onRetry() }
                    }
                )
            case .ready:
                SessionChatTimelineReadyView(props: props)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .padding(.bottom, props.timeline == .ready ? 0 : props.bottomOverlayInset)
        .overlay(alignment: .bottom) {
            // The ready timeline draws its own, under its pills.
            if props.timeline != .ready, let height = props.composerScrimHeight {
                OpenCodeSessionComposerScrim(solidHeight: height)
            }
        }
        .overlay(alignment: .bottomLeading) {
            if props.timeline != .ready {
                SessionChatTimelineActivityOnlySlot(props: props)
            }
        }
        .environment(\.hideLiveRetryFailures, props.hideLiveRetryFailures)
        .environment(
            \.retryCountdownBlockID,
            props.hideRetryCountdown ? nil : SessionChatTimelineBlocks.retryCountdownBlockID(in: props.messages)
        )
        .environment(\.endingFailureBlockID, SessionChatPillSlots.endingFailure(in: props.messages)?.blockID)
    }
}

private struct HideLiveRetryFailuresKey: EnvironmentKey {
    static let defaultValue = false
}

private struct RetryCountdownBlockIDKey: EnvironmentKey {
    static let defaultValue: String? = nil
}

/// The failure that ended the last turn; every other failure caption is history and drawn weak.
private struct EndingFailureBlockIDKey: EnvironmentKey {
    static let defaultValue: String? = nil
}

private extension EnvironmentValues {
    var hideLiveRetryFailures: Bool {
        get { self[HideLiveRetryFailuresKey.self] }
        set { self[HideLiveRetryFailuresKey.self] = newValue }
    }

    var retryCountdownBlockID: String? {
        get { self[RetryCountdownBlockIDKey.self] }
        set { self[RetryCountdownBlockIDKey.self] = newValue }
    }

    var endingFailureBlockID: String? {
        get { self[EndingFailureBlockIDKey.self] }
        set { self[EndingFailureBlockIDKey.self] = newValue }
    }
}

private struct SessionChatTimelineReadyView: View {
    let props: SessionChatTimelineViewProps

    @State private var scrollController = TimelineScrollController()
    /// The "+N" stack of the bottom-left activity slot is open.
    @State private var activityStackOpen = false
    /// Request-failed pills the user closed, by failure block id.
    @State private var dismissedFailureBlockIDs: Set<String> = []
    /// Newest row when the reader left the end; rows after it count as "N new".
    @State private var newMessagesBaselineID: String?
    /// Whether the pill row was reserved when the reader left the end.
    @State private var heldPillRowReserve = false
    @State private var pillRowWidth: CGFloat = 0
    @State private var trailingPillsWidth: CGFloat = 0
    @State private var previousStepRailState: SessionChatStepRailViewState = .empty
    @State private var previousNoticeModelNames: TimelineNoticeModelNames = .empty
    @State private var previousGoalRowKeys: [String: String] = [:]
    @State private var topOverlayInset: CGFloat = 0
    /// Syncing label the bottom-right slot shows, lagging the prop by the show delay
    /// and minimum visible time in `SessionChatSyncingPillTiming`.
    @State private var displayedSyncingLabel: String?
    @State private var syncingShownAt: ContinuousClock.Instant?
    @State private var syncingPillTask: Task<Void, Never>?

    private var showScrollToEnd: Bool {
        scrollController.shouldShowScrollToEnd
    }

    /// Stays up while a sheet is open: the pill that opened it should not vanish,
    /// and its measured top inset keeps the timeline from shifting under the sheet.
    private var contextItems: [SessionChatContextItem] {
        SessionChatPillSlots.context(
            goal: props.goal.state?.pill,
            todos: props.sessionTodosVisible
                ? (props.sessionTodoCompletedCount, props.sessionTodoTotalCount)
                : nil,
            branch: props.sessionBranchPill
        )
    }

    private var showTopOverlayStack: Bool {
        !contextItems.isEmpty
    }

    private var latestFailure: (rowID: String, blockID: String, isUsageLimit: Bool)? {
        SessionChatPillSlots.latestFailure(in: props.messages, isRetrying: props.hideRetryCountdown)
    }

    private var activityItems: [SessionChatActivityItem] {
        var items: [SessionChatActivityItem] = []
        if let failure = latestFailure, !dismissedFailureBlockIDs.contains(failure.blockID) {
            items.append(.requestFailed(rowID: failure.rowID, blockID: failure.blockID, isUsageLimit: failure.isUsageLimit))
        }
        items.append(contentsOf: props.activityItems)
        return items
    }

    private var activitySlot: SessionChatActivitySlot {
        SessionChatPillSlots.activity(
            items: activityItems,
            keyboardVisible: props.keyboardVisible,
            awayFromEnd: showScrollToEnd
        )
    }

    private var turnStatusSlot: SessionChatTurnStatusSlot? {
        SessionChatPillSlots.turnStatus(
            label: props.workingIndicatorLabel,
            fading: props.workingIndicatorFading,
            isAwaitingUser: props.isAwaitingUser,
            items: activityItems,
            keyboardVisible: props.keyboardVisible,
            awayFromEnd: showScrollToEnd,
            thinking: props.isThinking
        )
    }

    private var trailingSlotState: SessionChatTrailingSlotState {
        SessionChatTrailingSlotState(
            syncingLabel: displayedSyncingLabel,
            syncingCompact: SessionChatPillSlots.syncingIsCompact(
                awayFromEnd: showScrollToEnd,
                keyboardVisible: props.keyboardVisible
            ),
            navigation: navigationPill
        )
    }

    private var navigationPill: SessionChatNavigationPill? {
        guard !props.hideFloatStack else { return nil }
        return SessionChatPillSlots.navigation(
            awayFromEnd: showScrollToEnd,
            newCount: SessionChatPillSlots.newMessageCount(
                rowIDs: props.messages.map(\.id),
                baselineLastID: newMessagesBaselineID
            ),
            keyboardVisible: props.keyboardVisible
        )
    }

    /// Scroll clearance under the composer plus the bottom pill row, so no pill covers the last message.
    private var listBottomInset: CGFloat {
        props.bottomOverlayInset
            + SessionChatCornerSlotsLayout.reservedHeight(
                hasActivity: SessionChatPillSlots.reservesPillRow(
                    wanted: wantsPillRowReserve,
                    held: heldPillRowReserve,
                    awayFromEnd: showScrollToEnd
                )
            )
    }

    private var wantsPillRowReserve: Bool {
        activitySlot.primary != nil || turnStatusSlot?.reservesRow == true
    }

    /// The step rail or activity card that carries live status. Follows the running turn, not
    /// the pill's label, which also holds through a settle and while waiting on the user.
    private var liveStepRailID: String? {
        SessionChatTimelineBlocks.liveStepRunID(in: props.messages, sessionWorking: props.isTurnWorking)
    }

    /// The activity card stays live while the turn waits on the user: its steps are still in flight.
    private var liveActivityCardID: String? {
        SessionChatTimelineBlocks.liveActivityCardID(
            in: props.messages,
            footerLiveID: liveStepRailID,
            isTurnActive: props.isTurnActive
        )
    }

    private var stepRailState: SessionChatStepRailViewState {
        SessionChatStepRailViewState(
            unfolded: props.unfoldedStepRails,
            childActions: SessionChatActivityCardPresentation.childActions(
                in: props.messages,
                liveCardID: liveActivityCardID,
                activities: props.childActivities
            ),
            liveRailID: liveStepRailID,
            liveCardID: liveActivityCardID,
            awaitingUser: props.isAwaitingUser,
            activityFooters: props.activityCardFooters,
            debouncedStepIDs: props.debouncedStepIDs
        )
    }

    private var displayMessages: [SessionChatRow] {
        SessionChatGoalTimeline.withStatusRow(props.messages, goal: props.goal.state)
    }

    /// Goal set and status rows keyed by how the goal makes them look.
    private var goalRowKeys: [String: String] {
        SessionChatGoalTimeline.renderKeys(rows: displayMessages, goal: props.goal.state)
    }

    /// List identity per row: a server echo keeps the cell of the optimistic row it replaced.
    private var listItems: [SessionChatTimelineListItem] {
        let aliases = props.timelineFrame.listIDAliases
        return displayMessages.map { row in
            SessionChatTimelineListItem(id: aliases[row.id] ?? row.id, row: row)
        }
    }

    var body: some View {
        timelineContent
            .sessionChatActivitySheet(
                cardID: props.presentedActivityCard,
                detailStepID: props.activityCardDetailStepId,
                rows: props.messages,
                liveCardID: liveActivityCardID,
                childActivities: props.childActivities,
                awaitingUser: props.isAwaitingUser,
                supportsSessionMessageDiff: props.supportsSessionMessageDiff,
                onChildSessionTap: props.onChildSessionTap,
                onChangesReviewTap: props.onChangesReviewTap,
                onOpenStep: props.onOpenActivityCardStep,
                onCloseStep: props.onCloseActivityCardStep,
                onDismiss: props.onDismissActivityCard
            )
    }

    private var timelineContent: some View {
        ZStack(alignment: .bottom) {
            MessageListTimelineHost(
                items: listItems,
                applyPacket: MessageListTimelineApplyPacket.from(props.timelineFrame)
                .addingStepRailState(
                    rows: props.messages,
                    state: stepRailState,
                    previous: previousStepRailState
                )
                .addingNoticeModelNames(
                    rows: props.messages,
                    names: props.noticeModelNames,
                    previous: previousNoticeModelNames
                )
                .addingGoalRows(keys: goalRowKeys, previous: previousGoalRowKeys)
                .aliasingRowIDs(props.timelineFrame.listIDAliases),
                scrollController: scrollController,
                onRefresh: props.onRefresh,
                onUserScrollDismissKeyboard: props.onUserScrollDismissKeyboard,
                canLoadOlder: props.hasOlder && !props.isLoadingOlder,
                onNearOldestVisible: props.onLoadOlder,
                bottomContentPadding: 0,
                bottomOverlayInset: listBottomInset,
                bottomOverlayCurve: props.bottomOverlayCurve,
                topOverlayInset: topOverlayInset,
                isLocalSend: { $0.row.role == .user && $0.row.isPending }
            ) { item in
                SessionChatTimelineHostRow(
                    message: item.row,
                    onMessageActionsTap: props.onMessageActionsTap,
                    onToolDetailTap: props.onToolDetailTap,
                    onToolGroupTap: props.onToolGroupTap,
                    onChildSessionTap: props.onChildSessionTap,
                    onChangesReviewTap: props.onChangesReviewTap,
                    supportsSessionMessageDiff: props.supportsSessionMessageDiff,
                    stepRailState: stepRailState,
                    onToggleStepRailFold: props.onToggleStepRailFold,
                    onOpenActivityCard: props.onOpenActivityCard,
                    noticeModelNames: props.noticeModelNames,
                    goal: props.goal
                )
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            // Keep pill/pin animation state from animating hosted cells on open.
            .transaction { $0.animation = nil }
            .overlay {
                if props.isRefreshing {
                    OpenCodeStatusStack(spinner: "timeline.state.refreshing")
                }
            }
            .overlay(alignment: .topLeading) {
                if showTopOverlayStack {
                    topOverlayContent
                        // Hidden, not removed, with the keyboard up: the measured top inset stays.
                        .opacity(SessionChatPillSlots.showsContext(keyboardVisible: props.keyboardVisible) ? 1 : 0)
                        .allowsHitTesting(SessionChatPillSlots.showsContext(keyboardVisible: props.keyboardVisible))
                        .accessibilityHidden(!SessionChatPillSlots.showsContext(keyboardVisible: props.keyboardVisible))
                        .padding(.horizontal, SessionChatCornerSlotsLayout.horizontalPadding)
                        .padding(.top, 10)
                        .background {
                            GeometryReader { geometry in
                                Color.clear
                                    .onAppear { updateMeasuredTopOverlayInset(geometry.size.height) }
                                    .onChange(of: geometry.size.height) { _, height in
                                        updateMeasuredTopOverlayInset(height)
                                    }
                            }
                        }
                }
            }
            .onChange(of: showTopOverlayStack) { _, visible in
                if !visible { updateMeasuredTopOverlayInset(0) }
            }
            .onChange(of: props.timelineFrame.frameRevision) { _, rev in
                let layoutIDs = props.timelineFrame.layoutAffectingRowIDs
                if !layoutIDs.isEmpty {
                    logScroll(
                        "layoutAffecting count=\(layoutIDs.count) rev=\(rev)"
                    )
                }
            }

        }
        // An overlay, not a ZStack child: the row's bottom padding (composer + keyboard)
        // must not set a minimum height, or the keyboard-shrunk timeline overflows under
        // the top bar.
        .overlay(alignment: .bottom) {
            if let height = props.composerScrimHeight {
                OpenCodeSessionComposerScrim(solidHeight: height, awayFromEnd: showScrollToEnd)
            }
        }
        .overlay(alignment: .bottom) { bottomSlots }
        .onChange(of: showScrollToEnd, initial: true) { _, away in
            newMessagesBaselineID = away ? props.messages.last?.id : nil
            if !away { heldPillRowReserve = wantsPillRowReserve }
        }
        .onChange(of: wantsPillRowReserve) { _, wanted in
            if !showScrollToEnd { heldPillRowReserve = wanted }
        }
        .onAppear {
            previousStepRailState = stepRailState
            previousNoticeModelNames = props.noticeModelNames
            previousGoalRowKeys = goalRowKeys
            updateDisplayedSyncingLabel(props.syncingIndicatorLabel)
            scrollController.autoFollowEnabled = true
            logScroll("appear count=\(props.messages.count) pinned=\(scrollController.isPinnedToEnd)")
        }
        .onChange(of: props.syncingIndicatorLabel) { _, label in
            updateDisplayedSyncingLabel(label)
        }
        .onDisappear {
            syncingPillTask?.cancel()
        }
        .onChange(of: stepRailState) { _, newValue in
            previousStepRailState = newValue
        }
        .onChange(of: props.noticeModelNames) { _, newValue in
            previousNoticeModelNames = newValue
        }
        .onChange(of: goalRowKeys) { _, newValue in
            previousGoalRowKeys = newValue
        }
        .onChange(of: props.messages.count) { _, newCount in
            logScroll("message-count changed count=\(newCount)")
        }
    }

    private func logScroll(_ message: String) {
        OpenCodeLog.sessionChat.debug("scroll \(message)")
    }

    @ViewBuilder
    private var topOverlayContent: some View {
        let pills = SessionChatContextSlotView(
            items: contextItems,
            todosAccessibilityLabel: sessionTodosPillAccessibilityLabel(
                completedCount: props.sessionTodoCompletedCount,
                totalCount: props.sessionTodoTotalCount,
                activePreview: props.sessionTodoActivePreview
            ),
            onTodosTap: props.onSessionTodosTap,
            onBranchTap: props.onSessionBranchTap,
            onBranchCopied: props.onSessionBranchCopied,
            onGoalTap: props.goal.onOpen
        )

        if #available(iOS 26, *) {
            GlassEffectContainer {
                pills
            }
        } else {
            pills
        }
    }

    /// Bottom left live activity and bottom right Syncing and navigation, just above the composer.
    private var bottomSlots: some View {
        HStack(alignment: .bottom, spacing: 0) {
            SessionChatActivitySlotView(
                slot: activitySlot,
                turnStatus: turnStatusSlot,
                rowWidth: pillRowWidth,
                trailingWidth: trailingPillsWidth,
                stackOpen: $activityStackOpen,
                onTap: handleActivityTap,
                onClose: handleActivityClose
            )
            Spacer(minLength: 0)
            SessionChatTrailingSlotView(state: trailingSlotState) {
                logScroll("pill-click count=\(props.messages.count)")
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.sessionChat,
                    actionId: ProductAnalytics.Action.chatScrollToEnd
                )
                scrollController.scrollToEndAnimated()
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { trailingPillsWidth = $0 }
        }
        // minWidth 0: an overflowing row must still report the width it was given, or it never folds.
        .frame(minWidth: 0, maxWidth: .infinity, alignment: .leading)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { pillRowWidth = $0 }
        .padding(.horizontal, SessionChatCornerSlotsLayout.horizontalPadding)
        .padding(.bottom, SessionChatCornerSlotsLayout.rowBottom(overlayInset: props.bottomOverlayInset))
    }

    private func handleActivityTap(_ item: SessionChatActivityItem) {
        if case let .requestFailed(rowID, _, _) = item {
            let listID = props.timelineFrame.listIDAliases[rowID] ?? rowID
            scrollController.revealItem(id: listID)
            return
        }
        props.onActivityTap(item)
    }

    private func handleActivityClose(_ item: SessionChatActivityItem) {
        if case let .requestFailed(_, blockID, _) = item {
            dismissedFailureBlockIDs.insert(blockID)
            return
        }
        props.onActivityClose(item)
    }

    private func updateDisplayedSyncingLabel(_ label: String?) {
        syncingPillTask?.cancel()
        syncingPillTask = nil
        if let label {
            guard displayedSyncingLabel == nil else {
                displayedSyncingLabel = label
                return
            }
            syncingPillTask = Task { @MainActor in
                try? await Task.sleep(for: SessionChatSyncingPillTiming.showDelay)
                guard !Task.isCancelled else { return }
                displayedSyncingLabel = label
                syncingShownAt = .now
            }
            return
        }
        guard displayedSyncingLabel != nil else { return }
        let remaining = SessionChatSyncingPillTiming.minimumVisible
            - (syncingShownAt.map { ContinuousClock.now - $0 } ?? SessionChatSyncingPillTiming.minimumVisible)
        guard remaining > .zero else {
            displayedSyncingLabel = nil
            return
        }
        syncingPillTask = Task { @MainActor in
            try? await Task.sleep(for: remaining)
            guard !Task.isCancelled else { return }
            displayedSyncingLabel = nil
        }
    }

    private func updateMeasuredTopOverlayInset(_ height: CGFloat) {
        let inset = max(0, height)
        guard abs(topOverlayInset - inset) > 0.5 else { return }
        topOverlayInset = inset
    }
}

private struct SessionChatTimelineHostRow: View {
    let message: SessionChatRow
    let onMessageActionsTap: (SessionChatMessageActionsTarget) -> Void
    let onToolDetailTap: (SessionChatToolDetailTarget) -> Void
    let onToolGroupTap: (SessionChatToolGroupTarget) -> Void
    let onChildSessionTap: (String, String) -> Void
    let onChangesReviewTap: (String, String?) -> Void
    let supportsSessionMessageDiff: Bool
    let stepRailState: SessionChatStepRailViewState
    let onToggleStepRailFold: (String) -> Void
    let onOpenActivityCard: (String) -> Void
    let noticeModelNames: TimelineNoticeModelNames
    var goal: SessionChatGoalTimelineContext = .none

    var body: some View {
        if SessionChatGoalTimeline.isStatusRow(message) {
            if let state = goal.state, state.hasStatusRow {
                SessionChatGoalStatusRow(state: state, onAction: goal.onAction, onNewGoal: goal.onNewGoal)
            }
        } else if message.role == .notice {
            SessionChatNoticeRow(blocks: message.blocks, modelNames: noticeModelNames, goal: goal)
        } else {
            HStack {
                if message.role == .assistant || message.role == .command || message.role == .tool || message.role == .unknown {
                    SessionChatMessageRow(
                        message: message,
                        onMessageActionsTap: onMessageActionsTap,
                        onToolDetailTap: onToolDetailTap,
                        onToolGroupTap: onToolGroupTap,
                        onChildSessionTap: onChildSessionTap,
                        onChangesReviewTap: onChangesReviewTap,
                        supportsSessionMessageDiff: supportsSessionMessageDiff,
                        stepRailState: stepRailState,
                        onToggleStepRailFold: onToggleStepRailFold,
                        onOpenActivityCard: onOpenActivityCard
                    )
                    Spacer(minLength: 0)
                } else {
                    Spacer(minLength: 0)
                    SessionChatMessageRow(
                        message: message,
                        onMessageActionsTap: onMessageActionsTap,
                        onToolDetailTap: onToolDetailTap,
                        onToolGroupTap: onToolGroupTap,
                        onChildSessionTap: onChildSessionTap,
                        onChangesReviewTap: onChangesReviewTap,
                        supportsSessionMessageDiff: supportsSessionMessageDiff,
                        stepRailState: stepRailState,
                        onToggleStepRailFold: onToggleStepRailFold,
                        onOpenActivityCard: onOpenActivityCard
                    )
                }
            }
        }
    }
}

private struct SessionChatMessageRow: View {
    let message: SessionChatRow
    let onMessageActionsTap: (SessionChatMessageActionsTarget) -> Void
    let onToolDetailTap: (SessionChatToolDetailTarget) -> Void
    let onToolGroupTap: (SessionChatToolGroupTarget) -> Void
    let onChildSessionTap: (String, String) -> Void
    let onChangesReviewTap: (String, String?) -> Void
    let supportsSessionMessageDiff: Bool
    let stepRailState: SessionChatStepRailViewState
    let onToggleStepRailFold: (String) -> Void
    let onOpenActivityCard: (String) -> Void

    @Environment(\.attachmentImageLoading) private var imageLoader
    @Environment(\.attachmentImageDirectory) private var imageDirectory
    @Environment(\.openImageViewer) private var openImageViewer
    @Environment(\.openFullMessage) private var openFullMessage

    private func openMessageActions(showsRevertMessage: Bool, codeBlock: String? = nil) {
        onMessageActionsTap(message.messageActionsTarget(showsRevertMessage: showsRevertMessage, codeBlock: codeBlock))
    }

    var body: some View {
        Group {
            switch message.role {
            case .user where goalKickoffObjective != nil:
                // A `/goal` kickoff with attachments: the objective only, never the server's
                // instruction text.
                OpenCodeOutgoingMessage(
                    content: outgoingMedia + [.text(id: "goal-objective", text: goalKickoffObjective ?? "")],
                    metadataLabel: message.metadataLabel,
                    sentAt: message.sentAtEpochMs.map { Date(timeIntervalSince1970: TimeInterval($0) / 1_000) },
                    header: .goal(label: SessionChatGoalCopy.bubbleLabel)
                )
                .frame(maxWidth: .infinity, alignment: .trailing)
            case .user:
                OpenCodeOutgoingMessage(
                    content: outgoingContent,
                    renderedMarkdown: message.renderedMarkdown,
                    metadataLabel: message.metadataLabel,
                    sentAt: message.sentAtEpochMs.map { Date(timeIntervalSince1970: TimeInterval($0) / 1_000) },
                    steering: message.outgoingSteering,
                    // A pending steer has no message actions; the Up next sheet owns it.
                    onTap: {
                        if message.renderedMarkdown == nil, message.steer?.isPending != true {
                            return { openMessageActions(showsRevertMessage: true) }
                        }
                        return nil
                    }(),
                    onLongPress: {
                        guard message.renderedMarkdown != nil, message.steer?.isPending != true else { return nil }
                        return { openMessageActions(showsRevertMessage: true) }
                    }(),
                    links: SessionChatLinkCards.links(
                        document: message.renderedMarkdown,
                        enabled: SessionChatDisplayPreferences.shared.linkCards
                    )
                )
                .frame(maxWidth: .infinity, alignment: .trailing)
            case .assistant:
                AssistantMessageContent(
                    message: message,
                    onOpenMessageActions: { target in
                        switch target {
                        case .text:
                            openMessageActions(showsRevertMessage: false)
                        case .codeBlock(let code):
                            openMessageActions(showsRevertMessage: false, codeBlock: code)
                        }
                    },
                    onToolDetailTap: onToolDetailTap,
                    onToolGroupTap: onToolGroupTap,
                    onChildSessionTap: onChildSessionTap,
                    onChangesReviewTap: onChangesReviewTap,
                    supportsSessionMessageDiff: supportsSessionMessageDiff,
                    stepRailState: stepRailState,
                    onToggleStepRailFold: onToggleStepRailFold,
                    onOpenActivityCard: onOpenActivityCard
                )
                .frame(maxWidth: .infinity, alignment: .leading)
            case .notice:
                SessionChatNoticeRow(blocks: message.blocks, modelNames: .empty)
            case .command, .tool, .unknown:
                FallbackMessageBubble(
                    roleLabel: message.role.displayLabel,
                    text: message.text
                )
            }
        }
    }
}

private extension SessionChatMessageRow {
    /// The objective of a `/goal` kickoff the server sent as the user's prompt (it had
    /// attachments); nil for any other prompt.
    var goalKickoffObjective: String? {
        // Rows carry no message metadata, so the kickoff is known by its instruction text and
        // the objective is the one inside it.
        SessionGoalKickoff.displayObjective(kickoffText: message.text, goalID: nil, current: nil)
    }

    /// The attachments of a user row, without its text.
    var outgoingMedia: [OpenCodeOutgoingMessageContent] {
        outgoingContent.filter { item in
            if case .text = item { return false }
            return true
        }
    }
}

extension SessionChatRow {
    /// The Message sheet acts on the whole message: Copy message and Select text never see the
    /// part a cut message shows (#1043).
    func messageActionsTarget(showsRevertMessage: Bool, codeBlock: String? = nil) -> SessionChatMessageActionsTarget {
        SessionChatMessageActionsTarget(
            id: id,
            text: text,
            showsRevertMessage: showsRevertMessage,
            codeBlock: codeBlock
        )
    }

    /// What Show full message opens: the whole text, titled Full message.
    var fullMessageTarget: SessionChatSelectTextTarget {
        .fullMessage(id: id, text: text)
    }
}

private extension SessionChatRow {
    var outgoingSteering: OpenCodeOutgoingMessageSteering? {
        guard let steer else { return nil }
        return steer.isPending ? .pending(showsLabel: steer.showsLabel) : .delivered(showsLabel: steer.showsLabel)
    }
}

private extension SessionChatMessageRow {
    /// Attachments and image galleries sit above the text in the bubble.
    var outgoingContent: [OpenCodeOutgoingMessageContent] {
        var media: [OpenCodeOutgoingMessageContent] = []
        var texts: [OpenCodeOutgoingMessageContent] = []
        for block in message.blocks {
            switch block {
            case .text(let blockID, let text, _):
                texts.append(.text(id: blockID, text: text))
            case .limitedText(let blockID, let text, let limit):
                texts.append(.text(id: blockID, text: text, limit: outgoingLimit(limit)))
            case .attachment(let blockID, let file):
                media.append(
                    file.isViewableImage ? images(id: blockID, [file]) : .attachment(file.attachmentPresentation)
                )
            case .imageGallery(let blockID, let gallery):
                media.append(images(id: blockID, gallery.images))
            case .toolCard, .toolGroup, .childSessionRow, .reasoning, .stepRail, .activityCard, .stopNote,
                 .failureLine,
                 .notice:
                break
            }
        }
        let content = media + texts
        return content.isEmpty
            ? [.text(id: PresentationBlockId.messageFallback(message.id), text: message.text)]
            : content
    }

    /// The row under a cut message opens its whole text, the text Copy message copies.
    private func outgoingLimit(_ limit: SessionChatTextLimit) -> OpenCodeOutgoingMessageLimit {
        OpenCodeOutgoingMessageLimit(
            shownCharacters: limit.shownCharacters,
            totalCharacters: limit.totalCharacters,
            onShowFull: openFullMessage.map { open in { open(message.fullMessageTarget) } }
        )
    }

    private func images(id: String, _ files: [FilePart]) -> OpenCodeOutgoingMessageContent {
        .images(
            id: id,
            items: files.map { $0.galleryItem(loader: imageLoader, directory: imageDirectory) },
            onOpen: openImageViewer.map { open in { index in open(files, index: index, messageID: message.id) } }
        )
    }
}

private struct SessionChatMessageActionsGestureModifier: ViewModifier {
    let renderedMarkdown: NativeMarkdownDocument?
    let accessibilityLabel: LocalizedStringResource
    let onOpenMessageActions: (OpenCodeMessageTapTarget) -> Void

    func body(content: Content) -> some View {
        if renderedMarkdown != nil {
            content
                .environment(\.markdownCodeBlockTapAction) { code in onOpenMessageActions(.codeBlock(code)) }
                .onLongPressGesture { onOpenMessageActions(.text) }
                .openCodeMessageSecondaryClick(onOpenMessageActions)
                // Without a container the label replaces that of every text and button inside.
                .accessibilityElement(children: .contain)
                .accessibilityLabel(Text(accessibilityLabel))
                .accessibilityHint(Text("timeline.message.actions_hint_long_press"))
        } else {
            content
                .onTapGesture { onOpenMessageActions(.text) }
                .openCodeSecondaryClick { onOpenMessageActions(.text) }
                .accessibilityLabel(Text(accessibilityLabel))
                .accessibilityHint(Text("timeline.message.actions_hint"))
        }
    }
}

private struct AssistantMessageContent: View {
    let message: SessionChatRow
    let onOpenMessageActions: (OpenCodeMessageTapTarget) -> Void
    let onToolDetailTap: (SessionChatToolDetailTarget) -> Void
    @Environment(\.hideLiveRetryFailures) private var hideLiveRetryFailures
    @Environment(\.retryCountdownBlockID) private var retryCountdownBlockID
    @Environment(\.endingFailureBlockID) private var endingFailureBlockID
    let onToolGroupTap: (SessionChatToolGroupTarget) -> Void
    let onChildSessionTap: (String, String) -> Void
    let onChangesReviewTap: (String, String?) -> Void
    let supportsSessionMessageDiff: Bool
    let stepRailState: SessionChatStepRailViewState
    let onToggleStepRailFold: (String) -> Void
    let onOpenActivityCard: (String) -> Void

    /// Rows never render empty — unpaintable blocks are filtered and an empty
    /// result falls back to the live placeholder. An activity card takes its
    /// liveness here, and a settled single-step card becomes its standard block.
    private var blocks: [SessionChatTimelineBlock] {
        SessionChatTimelineBlocks.paintedBlocks(for: message).map { block in
            guard case .activityCard(_, let card) = block else { return block }
            return SessionChatTimelineBlocks.activityCardDisplayBlock(
                card.withLive(card.id == stepRailState.liveCardID)
            )
        }
    }

    /// Migration bridge: prefer per-block markdown; fall back to message-root
    /// only when the block has none and exactly one text block remains.
    private var textBlockCount: Int {
        blocks.reduce(0) { count, block in
            block.textContent != nil ? count + 1 : count
        }
    }

    private func renderedMarkdown(for blockMarkdown: NativeMarkdownDocument?) -> NativeMarkdownDocument? {
        if let blockMarkdown { return blockMarkdown }
        return textBlockCount == 1 ? message.renderedMarkdown : nil
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(blocks, id: \.blockID) { block in
                switch block {
                case .text(_, let text, let blockMarkdown):
                    let markdown = renderedMarkdown(for: blockMarkdown)
                    AssistantMessageBubble(
                        text: text,
                        renderedMarkdown: markdown,
                        isStreaming: message.isStreaming
                    )
                    .modifier(
                        SessionChatMessageActionsGestureModifier(
                            renderedMarkdown: markdown,
                            accessibilityLabel: "timeline.message.assistant",
                            onOpenMessageActions: onOpenMessageActions
                        )
                    )
                case .limitedText(_, let text, _):
                    // Only user messages are cut; shown as plain text if one ever reaches here.
                    AssistantMessageBubble(text: text, renderedMarkdown: nil, isStreaming: message.isStreaming)
                case .attachment(_, let file):
                    if file.isViewableImage {
                        SessionChatImageGalleryView(images: [file], messageID: message.id)
                    } else {
                        OpenCodeMessageAttachment(attachment: file.attachmentPresentation)
                    }
                case .imageGallery(_, let gallery):
                    SessionChatImageGalleryView(images: gallery.images, messageID: message.id)
                case .toolCard(_, let card):
                    // OpenCodeToolCallCard takes String; the timeline resolves its text here.
                    OpenCodeToolCallCard(
                        status: card.status.toolCallCardStatus(interrupted: card.isInterrupted),
                        title: card.title.resolved,
                        subtitle: card.subtitle?.resolved,
                        additions: card.additions,
                        deletions: card.deletions,
                        errorText: card.errorTextWithDeclineNote,
                        action: toolCardAction(for: card)
                    )
                case .toolGroup(let blockID, let group):
                    OpenCodeToolCallCard(
                        status: group.status.toolCallCardStatus(interrupted: false),
                        title: group.title.resolved,
                        subtitle: group.subtitle?.resolved,
                        errorText: group.errorText?.resolved,
                        action: {
                            onToolGroupTap(
                                SessionChatToolGroupTarget(
                                    blockID: blockID,
                                    title: group.title,
                                    subtitle: group.subtitle,
                                    members: group.members,
                                    messageID: message.id
                                )
                            )
                        }
                    )
                case .childSessionRow(_, let row):
                    SessionChatChildSessionRow(
                        agentName: row.agentName,
                        isBackground: row.isBackground,
                        secondLine: row.secondLine,
                        timeStartEpochMs: row.timeStartEpochMs,
                        action: row.childSessionId.map { id in
                            { onChildSessionTap(id, row.agentName) }
                        }
                    )
                case .reasoning(_, let text, _, let durationMs):
                    OpenCodeReasoningRow(
                        state: .expanded,
                        durationLabel: SessionChatTimelineBlocks.thoughtDurationLabel(durationMs),
                        action: text.isEmpty
                            ? nil
                            : {
                                onToolDetailTap(
                                    SessionChatStepTapActions.thoughtDetail(
                                        text: text,
                                        durationLabel: SessionChatTimelineBlocks.thoughtDurationLabel(durationMs)
                                    )
                                )
                            }
                    )
                case .stopNote(_, let reason):
                    OpenCodeMessageNote(variant: reason == .length ? .truncated : .interrupted)
                case .notice(_, let notice):
                    SessionChatNoticeLine(notice: notice, modelNames: .empty)
                case .failureLine(
                    let id, let text, let providerBody, let isNeutral, let action, let actionLabel, let covered, let retryAt,
                    let info
                ):
                    if !(hideLiveRetryFailures && covered) {
                        FailureLineBlock(
                            text: text,
                            providerBody: providerBody,
                            isNeutral: isNeutral || id != endingFailureBlockID,
                            action: action,
                            actionLabel: actionLabel,
                            retryAtEpochMs: id == retryCountdownBlockID ? retryAt : nil,
                            repeatInfo: info.repeatInfo,
                            onToolDetailTap: onToolDetailTap
                        )
                    }
                case .stepRail(_, let block):
                    stepRail(block.withLive(block.id == stepRailState.liveRailID))
                case .activityCard(_, let block):
                    switch block.style {
                    case .card: activityCard(block)
                    case .minimal: minimalLine(block)
                    }
                }
            }
        }
    }

    /// Step rail (#779): fold rows in from the Screen Model's unfolded set; taps
    /// reuse the standard card actions, a thought opens its text.
    private func stepRail(_ block: SessionChatStepRailBlock) -> some View {
        // Steps seen in flight for under 300 ms are not drawn yet; Thinking stays until a drawn step runs.
        let rail = block.hiding(stepRailState.debouncedStepIDs)
        let rows = SessionChatTimelineBlocks.stepRailRows(
            rail,
            unfolded: stepRailState.unfolded.contains(rail.id)
        )
        let stepsByID = Dictionary(rail.steps.map { ($0.id, $0) }, uniquingKeysWith: { _, latest in latest })
        return OpenCodeStepRail(
            steps: rows.map { row in row.railItem(actionable: { stepAction(for: $0) != nil }) },
            isLive: rail.isLive,
            thinking: false,
            onStepTap: { id in stepsByID[id].flatMap(stepAction(for:))?() },
            onFoldTap: { onToggleStepRailFold(rail.id) },
            onChildSessionTap: { id in stepsByID[id].flatMap(stepAction(for:))?() }
        )
    }

    /// Activity card (#779): the header, footer and settled line open the live
    /// activity sheet; an agent row pushes its child session.
    private func activityCard(_ card: SessionChatActivityCardBlock) -> some View {
        let presentation = SessionChatActivityCardPresentation(
            card: card,
            childActions: stepRailState.childActions,
            awaitingUser: stepRailState.awaitingUser,
            footer: stepRailState.activityFooters[card.id]
        )
        return OpenCodeActivityCard(
            state: presentation.state,
            summary: presentation.summary,
            agents: presentation.agents,
            current: presentation.current,
            idleText: presentation.idleText,
            onAgentTap: { id in card.steps.first { $0.id == id }.flatMap(stepAction(for:))?() },
            onOpen: { onOpenActivityCard(card.id) }
        )
    }

    /// Minimal (#1403): the run's line opens the same activity sheet; a running child session's
    /// line pushes that session, or opens the sheet until its session is known.
    private func minimalLine(_ card: SessionChatActivityCardBlock) -> some View {
        let line = SessionChatMinimalLine(
            card: card,
            childActions: stepRailState.childActions,
            footer: stepRailState.activityFooters[card.id]
        )
        let openActivity = { onOpenActivityCard(card.id) }
        return OpenCodeActivityLineStack {
            // One view for both states, so the line stays put when the run settles.
            if let run = line.run {
                OpenCodeActivityLine(text: run.text.resolved, state: run.state, onTap: openActivity)
            }
            ForEach(line.children) { child in
                let openChild = card.steps.first { $0.id == child.id }.flatMap(stepAction(for:))
                OpenCodeActivityLine(
                    text: child.text.resolved,
                    state: .running(startedAtMs: child.startedAtMs),
                    destination: openChild == nil ? .activity : .childSession,
                    onTap: openChild ?? openActivity
                )
            }
        }
    }

    private var tapActions: SessionChatStepTapActions {
        SessionChatStepTapActions(
            messageID: message.id,
            supportsSessionMessageDiff: supportsSessionMessageDiff,
            onToolDetailTap: onToolDetailTap,
            onChildSessionTap: onChildSessionTap,
            onChangesReviewTap: onChangesReviewTap
        )
    }

    private func stepAction(for step: SessionChatStep) -> (() -> Void)? {
        tapActions.action(for: step)
    }

    private func toolCardAction(for card: SessionChatToolCardBlock) -> (() -> Void)? {
        tapActions.action(for: card)
    }
}

/// What tapping a step or tool card does: the same for timeline rows and the
/// activity sheet.
struct SessionChatStepTapActions {
    let messageID: String
    let supportsSessionMessageDiff: Bool
    let onToolDetailTap: (SessionChatToolDetailTarget) -> Void
    let onChildSessionTap: (String, String) -> Void
    let onChangesReviewTap: (String, String?) -> Void

    func action(for step: SessionChatStep) -> (() -> Void)? {
        if step.kind == .thought {
            guard let target = Self.detailTarget(for: step, supportsSessionMessageDiff: supportsSessionMessageDiff) else {
                return nil
            }
            return { onToolDetailTap(target) }
        }
        return step.card.flatMap(action(for:))
    }

    func action(for card: SessionChatToolCardBlock) -> (() -> Void)? {
        if let childSessionId = card.childSessionId {
            // A child session card's title is its agent name (server content).
            return { onChildSessionTap(childSessionId, card.title.resolved) }
        }
        if card.opensChangesReview, supportsSessionMessageDiff {
            return { onChangesReviewTap(messageID, card.changesInitialFilePath) }
        }
        // Checked without building it; the detail and its inspector are built on tap (#1033).
        if card.opensDetail {
            return {
                if let target = Self.detailTarget(for: card) { onToolDetailTap(target) }
            }
        }
        return nil
    }

    /// The tap pushes a screen (child session, Changes) instead of presenting a sheet.
    func navigates(_ step: SessionChatStep) -> Bool {
        Self.navigates(step, supportsSessionMessageDiff: supportsSessionMessageDiff)
    }

    static func navigates(_ step: SessionChatStep, supportsSessionMessageDiff: Bool) -> Bool {
        guard step.kind != .thought, let card = step.card else { return false }
        return card.childSessionId != nil || (card.opensChangesReview && supportsSessionMessageDiff)
    }

    /// What a tap on `step` shows as a detail (thought text, tool output);
    /// nil when the tap navigates or there is nothing to show.
    static func detailTarget(for step: SessionChatStep, supportsSessionMessageDiff: Bool) -> SessionChatToolDetailTarget? {
        if step.kind == .thought {
            guard let text = step.thoughtText else { return nil }
            return thoughtDetail(text: text, durationLabel: thoughtDurationLabel(for: step))
        }
        guard let card = step.card, !navigates(step, supportsSessionMessageDiff: supportsSessionMessageDiff) else {
            return nil
        }
        return detailTarget(for: card)
    }

    static func thoughtDetail(text: String, durationLabel: String?) -> SessionChatToolDetailTarget {
        let thought = ToolResultInspector.thought(text: text, durationLabel: durationLabel)
        return SessionChatToolDetailTarget(
            title: thought?.title ?? .app("tool.title.thought", "Thought"),
            body: text,
            presentation: thought.map(ToolResultPresentation.thought)
        )
    }

    static func detailTarget(for card: SessionChatToolCardBlock) -> SessionChatToolDetailTarget? {
        let presentation = card.detailIsMarkdown ? nil : card.presentation
        let text = card.detailText
        guard presentation != nil || text != nil else { return nil }
        return SessionChatToolDetailTarget(
            title: presentation?.title ?? card.title,
            body: text ?? presentation?.raw ?? "",
            bodyIsMarkdown: card.detailIsMarkdown,
            presentation: presentation
        )
    }

    private static func thoughtDurationLabel(for step: SessionChatStep) -> String? {
        guard let start = step.startedAtMs, let end = step.endedAtMs, end >= start else { return nil }
        return SessionChatTimelineBlocks.thoughtDurationLabel(end - start)
    }
}

private extension SessionChatStepRailRow {
    func railItem(actionable: (SessionChatStep) -> Bool) -> OpenCodeStepRailItem {
        switch self {
        case .fold(let count, let status):
            return .fold(count: count, status: status == .failed ? .failed : .completed)
        case .thinking:
            return .thinking
        case .step(let step):
            let status = step.railStatus
            let startedAtMs = ToolStartTime.normalizeEpochMs(step.startedAtMs)
            let endedAtMs = ToolStartTime.normalizeEpochMs(step.endedAtMs)
            if step.kind == .childSession {
                return .childSession(
                    id: step.id,
                    agent: step.childSession?.agent ?? step.title.resolved,
                    description: step.childSession?.description,
                    status: status,
                    startedAtMs: startedAtMs,
                    endedAtMs: endedAtMs,
                    detail: step.detail?.resolved,
                    isActionable: actionable(step)
                )
            }
            return .step(
                id: step.id,
                title: step.title.resolved,
                detail: step.detail?.resolved,
                status: status,
                additions: step.additions,
                deletions: step.deletions,
                startedAtMs: step.kind == .thought ? nil : startedAtMs,
                endedAtMs: endedAtMs,
                isBranch: step.isBranch,
                isActionable: actionable(step),
                note: step.card?.declineNote?.resolved
            )
        }
    }
}

private extension SessionChatStep {
    var railStatus: OpenCodeStepRailStatus {
        switch status {
        case .pending: .pending
        case .running: .running
        case .completed: .completed
        case .failed: isInterrupted ? .interrupted : .failed
        }
    }
}

private extension FilePart {
    var attachmentPresentation: OpenCodeAttachmentPresentation {
        AttachmentPresentationMapper.presentation(from: self)
    }
}

private struct AssistantMessageBubble: View {
    /// Huge markdown trees can stall layout when a doc arrives on an already
    /// visible plain bubble. Defer ≥3k only in that late-arrival path — not
    /// when markdown is already prepared on first appear.
    static let deferredMarkdownCharacterThreshold = 3_000

    let text: String
    let renderedMarkdown: NativeMarkdownDocument?
    var isStreaming: Bool = false
    var presentation: OpenCodeAssistantMessagePresentation = .bubble

    @State private var paintMarkdown: Bool

    init(
        text: String,
        renderedMarkdown: NativeMarkdownDocument?,
        isStreaming: Bool = false,
        presentation: OpenCodeAssistantMessagePresentation = .bubble
    ) {
        self.text = text
        self.renderedMarkdown = renderedMarkdown
        self.isStreaming = isStreaming
        self.presentation = presentation
        // If the pipeline already prepared markdown (including hold-ready open),
        // paint it immediately. Defer only applies when a doc arrives later on an
        // already-visible plain bubble (enrich / stream) — see .task below.
        _paintMarkdown = State(initialValue: renderedMarkdown != nil)
    }

    var body: some View {
        OpenCodeAssistantMessage(
            text: text,
            renderedMarkdown: paintMarkdown ? renderedMarkdown : nil,
            isStreaming: isStreaming,
            presentation: presentation,
            links: SessionChatLinkCards.links(
                document: paintMarkdown ? renderedMarkdown : nil,
                enabled: SessionChatDisplayPreferences.shared.linkCards,
                isStreaming: isStreaming
            )
        )
        .task(id: paintTaskID) {
            guard renderedMarkdown != nil, !paintMarkdown else { return }
            // Doc arrived after plain paint (enrich while visible). Let the open
            // frame finish so scroll stays responsive before hosting highlighted trees.
            guard text.count >= Self.deferredMarkdownCharacterThreshold else {
                paintMarkdown = true
                return
            }
            await Task.yield()
            try? await Task.sleep(for: .milliseconds(32))
            guard !Task.isCancelled else { return }
            paintMarkdown = true
        }
    }

    private var paintTaskID: String {
        "\(text.count):\(renderedMarkdown?.sourceHash ?? 0):\(renderedMarkdown?.renderTreeVersion ?? 0)"
    }
}

private extension ToolStatus {
    func toolCallCardStatus(interrupted: Bool) -> OpenCodeToolCallCardStatus {
        switch self {
        case .pending: .pending
        case .running: .running
        case .completed: .completed
        case .error: interrupted ? .interrupted : .error
        }
    }
}

/// Quiet mark under a failed reply. A body or an action opens the detail sheet.
private struct FailureLineBlock: View {
    let text: TimelineText
    let providerBody: String?
    /// Draws the dot weak: a denied permission, or a failure a later one replaced.
    let isNeutral: Bool
    let action: FailureAction?
    let actionLabel: TimelineText?
    /// Adds a "Try again in …" line below the caption until this time passes.
    let retryAtEpochMs: Int64?
    /// Adds how often the failure ended a run in a row, and from when to when.
    let repeatInfo: SessionChatFailureRepeat?
    let onToolDetailTap: (SessionChatToolDetailTarget) -> Void

    private static let dotSize: CGFloat = 6
    private static let dotGap: CGFloat = 8

    var body: some View {
        let target = SessionChatToolDetailTarget.failure(
            text: text,
            providerBody: providerBody,
            action: action,
            actionLabel: actionLabel
        )
        VStack(alignment: .leading, spacing: 2) {
            HStack(alignment: .center, spacing: Self.dotGap) {
                Circle()
                    .fill(isNeutral ? OpenCodeColors.textWeak : OpenCodeColors.error)
                    .frame(width: Self.dotSize, height: Self.dotSize)
                Text(openCode: text.openCode)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .lineLimit(3)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if let repeatInfo {
                Text(repeatInfo.label())
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .lineLimit(1)
                    .padding(.leading, Self.dotSize + Self.dotGap)
            }
            if let retryAtEpochMs {
                FailureRetryAfterLine(retryAtEpochMs: retryAtEpochMs)
                    .padding(.leading, Self.dotSize + Self.dotGap)
            }
        }
        .padding(.horizontal, 4)
        .contentShape(Rectangle())
        .modifier(FailureMarkTap(target: target, onToolDetailTap: onToolDetailTap))
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(target == nil ? [] : .isButton)
    }
}

extension SessionChatFailureRepeat {
    /// "5 times · 15:30 – 15:40"; the count alone when the times are missing or within one minute.
    func label(calendar: Calendar = .current, locale: Locale = .current) -> String {
        let times = String(localized: "timeline.failure.repeat_count", defaultValue: "\(count) times")
        guard let firstAtEpochMs, let lastAtEpochMs else { return times }
        let from = OpenCodeMessageTime(sentAtEpochMs: firstAtEpochMs, calendar: calendar, locale: locale).time
        let to = OpenCodeMessageTime(sentAtEpochMs: lastAtEpochMs, calendar: calendar, locale: locale).time
        guard from != to else { return times }
        return String(localized: "timeline.failure.repeat_span", defaultValue: "\(times) · \(from) – \(to)")
    }
}

/// Counts down to `retryAtEpochMs` and disappears at zero.
private struct FailureRetryAfterLine: View {
    let retryAtEpochMs: Int64

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { context in
            let nowMs = Int64(context.date.timeIntervalSince1970 * 1_000)
            if let label = SessionFailure.retryAfterLabel(remainingMs: retryAtEpochMs - nowMs) {
                Text(label)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .lineLimit(1)
            }
        }
    }
}

private struct FailureMarkTap: ViewModifier {
    let target: SessionChatToolDetailTarget?
    let onToolDetailTap: (SessionChatToolDetailTarget) -> Void

    func body(content: Content) -> some View {
        if let target {
            content.onTapGesture { onToolDetailTap(target) }
        } else {
            content
        }
    }
}

/// A notice row: one Design System notice line per notice, full width and leading.
private struct SessionChatNoticeRow: View {
    let blocks: [SessionChatTimelineBlock]
    let modelNames: TimelineNoticeModelNames
    var goal: SessionChatGoalTimelineContext = .none

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(blocks, id: \.blockID) { block in
                if case .notice(_, let notice) = block {
                    if case let .goalSet(goalID, description) = notice.kind {
                        SessionChatGoalSetLine(goalID: goalID, description: description, goal: goal)
                    } else {
                        SessionChatNoticeLine(notice: notice, modelNames: modelNames)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// A `/goal` kickoff row. The current goal's row opens the goal sheet; an earlier goal's row
/// is dimmed, tagged "ended", and not tappable.
private struct SessionChatGoalSetLine: View {
    let goalID: String
    let description: String
    let goal: SessionChatGoalTimelineContext

    var body: some View {
        let isCurrent = goal.state?.goal.id == goalID
        OpenCodeTimelineNotice(
            variant: isCurrent ? .goal : .goalEnded,
            label: SessionChatGoalCopy.goalSet,
            value: SessionChatGoalCopy.goalSetValue(description),
            onActivate: isCurrent ? goal.onOpen : nil,
            tag: isCurrent ? nil : SessionChatGoalCopy.ended
        )
    }
}

/// Expansion is local view state: it only changes how much of the value shows.
private struct SessionChatNoticeLine: View {
    let notice: TimelineNotice
    let modelNames: TimelineNoticeModelNames
    @State private var state: OpenCodeTimelineNoticeState = .collapsed

    var body: some View {
        let presentation = TimelineNoticeCopy.presentation(for: notice, modelNames: modelNames)
        OpenCodeTimelineNotice(
            variant: presentation.isMove ? .moved : .plain,
            label: presentation.label.resolved,
            value: presentation.value?.resolved,
            state: state,
            onToggle: { state = state.toggled }
        )
        .id(notice.id)
    }
}

private struct FallbackMessageBubble: View {
    let roleLabel: String
    let text: String

    /// Role label, then the message text (content, verbatim).
    private var fallbackLine: LocalizedStringResource {
        let shown = text.isEmpty ? "…" : text
        return LocalizedStringResource("timeline.fallback_message", defaultValue: "\(roleLabel): \(shown)")
    }

    var body: some View {
        Text(fallbackLine)
            .font(OpenCodeTypography.caption)
            .foregroundStyle(OpenCodeColors.textBase)
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: OpenCodeRadius.medium))
    }
}

/// Host item keyed by list identity rather than the row's message id.
struct SessionChatTimelineListItem: Identifiable {
    let id: String
    let row: SessionChatRow
}
