package dev.opencode.mobile.ui.sessionchat.view

import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.featureflags.SessionComposerStyle
import dev.opencode.mobile.domain.goal.SessionGoalAction
import dev.opencode.mobile.domain.text.UiTextLookup
import dev.opencode.mobile.ui.components.OpenCodeComposerScrim
import dev.opencode.mobile.domain.message.TimelineNotice
import dev.opencode.mobile.domain.preferences.AppearanceTextRegion
import dev.opencode.mobile.domain.preferences.SessionChatDisplayPreferences
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.theme.OpenCodeTextRegion
import dev.opencode.mobile.ui.components.OpenCodeOutgoingMessageLabel
import dev.opencode.mobile.ui.sessionchat.SessionChatGoalTimeline
import dev.opencode.mobile.ui.sessionchat.SessionChatGoalUiState
import dev.opencode.mobile.ui.text.ResourcesUiTextLookup
import dev.opencode.mobile.ui.text.currentLocale
import dev.opencode.mobile.ui.text.rememberUiTextLookup
import dev.opencode.mobile.ui.text.resolve
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.message.MessageStopReason
import dev.opencode.mobile.domain.message.ToolStatus
import dev.opencode.mobile.markdown.MarkdownDocument
import dev.opencode.mobile.theme.OpenCodeMediumShape
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeEmptyState
import dev.opencode.mobile.ui.components.OpenCodeEmptyStateAction
import dev.opencode.mobile.ui.components.OpenCodeAssistantMessage
import dev.opencode.mobile.ui.components.LocalOpenCodeUserScrollInProgress
import dev.opencode.mobile.ui.components.OpenCodeMessageTapTarget
import dev.opencode.mobile.ui.components.OpenCodeAssistantMessagePresentation
import dev.opencode.mobile.ui.components.OpenCodeMessageAttachment
import dev.opencode.mobile.ui.components.OpenCodeImageGallery
import dev.opencode.mobile.ui.components.LocalOpenCodeAttachmentImageLoader
import dev.opencode.mobile.ui.components.LocalOpenCodeGalleryImageLoader
import dev.opencode.mobile.ui.components.rememberOpenCodeMessageTime
import dev.opencode.mobile.ui.sessionchat.LocalSessionChatFullImageLoader
import dev.opencode.mobile.ui.sessionchat.SessionChatGalleryImageLoader
import dev.opencode.mobile.ui.sessionchat.SessionChatImageGalleries
import dev.opencode.mobile.ui.sessionchat.SessionChatImageViewerState
import dev.opencode.mobile.ui.components.OpenCodeMessageNote
import dev.opencode.mobile.ui.components.OpenCodeOutgoingMessageSteering
import dev.opencode.mobile.ui.components.OpenCodeMessageNoteVariant
import dev.opencode.mobile.ui.components.OpenCodeChatActivityState
import dev.opencode.mobile.ui.components.OpenCodeOutgoingMessage
import dev.opencode.mobile.ui.components.OpenCodeOutgoingMessageContent
import dev.opencode.mobile.ui.components.OpenCodeOutgoingMessageLimit
import dev.opencode.mobile.ui.components.OpenCodeStatusStack
import dev.opencode.mobile.ui.components.OpenCodeActivityAgentRow
import dev.opencode.mobile.ui.components.OpenCodeActivityCard
import dev.opencode.mobile.ui.components.OpenCodeActivityLine
import dev.opencode.mobile.ui.components.OpenCodeActivityLineDestination
import dev.opencode.mobile.ui.components.OpenCodeActivityLineStack
import dev.opencode.mobile.ui.components.OpenCodeActivityLineState
import dev.opencode.mobile.ui.components.OpenCodeActivityCardState
import dev.opencode.mobile.ui.components.OpenCodeActivityCurrentRow
import dev.opencode.mobile.ui.components.OpenCodeActivityIcon
import dev.opencode.mobile.ui.components.OpenCodeActivitySheet
import dev.opencode.mobile.ui.components.OpenCodeActivitySheetAgent
import dev.opencode.mobile.ui.components.OpenCodeActivitySheetDetail
import dev.opencode.mobile.ui.components.OpenCodeActivitySheetStep
import dev.opencode.mobile.ui.components.OpenCodeActivitySheetSubStep
import dev.opencode.mobile.ui.components.OpenCodeActivityStatus
import dev.opencode.mobile.ui.components.OpenCodeStepRail
import dev.opencode.mobile.ui.components.OpenCodeStepRailItem
import dev.opencode.mobile.ui.components.OpenCodeStepRailStatus
import dev.opencode.mobile.ui.components.OpenCodeTimelineNotice
import dev.opencode.mobile.ui.components.OpenCodeTimelineNoticeState
import dev.opencode.mobile.ui.components.OpenCodeTimelineNoticeVariant
import dev.opencode.mobile.ui.components.OpenCodeToolCallCard
import dev.opencode.mobile.ui.components.OpenCodeToolCallCardStatus
import dev.opencode.mobile.ui.components.OpenCodeReasoningRow
import dev.opencode.mobile.ui.components.OpenCodeFloatingPillLayout
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.scroll.MessageListOlderHistory
import dev.opencode.mobile.ui.scroll.MessageListOlderLoadIntent
import dev.opencode.mobile.ui.scroll.MessageListReversedTimelineColumn
import dev.opencode.mobile.ui.scroll.MessageListTimelineApplyHold
import dev.opencode.mobile.ui.scroll.MessageListTimelineDefaults
import dev.opencode.mobile.ui.scroll.messageListAnimateLastMessageSize
import dev.opencode.mobile.ui.scroll.messageListTimelineItemSpacing
import dev.opencode.mobile.ui.scroll.rememberMessageListTimeline
import dev.opencode.mobile.ui.scroll.rememberMessageListUserScroll
import dev.opencode.mobile.ui.sessionchat.AttachmentPresentationMapper
import dev.opencode.mobile.ui.sessionchat.SessionBranchPillUiState
import dev.opencode.mobile.ui.sessionchat.SessionChatFailureRepeat
import dev.opencode.mobile.ui.sessionchat.SessionChatMessageItem
import dev.opencode.mobile.ui.sessionchat.SessionChatNoticeCopy
import dev.opencode.mobile.ui.sessionchat.SessionChatNoticeModelNames
import dev.opencode.mobile.ui.sessionchat.SessionChatActivityCard
import dev.opencode.mobile.ui.sessionchat.SessionChatActivityCardStyle
import dev.opencode.mobile.ui.sessionchat.SessionChatMinimalLine
import dev.opencode.mobile.ui.sessionchat.SessionChatActivityFooter
import dev.opencode.mobile.ui.sessionchat.SessionChatActivityItem
import dev.opencode.mobile.ui.sessionchat.SessionChatActivitySheetContent
import dev.opencode.mobile.ui.sessionchat.SessionChatChildActivity
import dev.opencode.mobile.ui.sessionchat.SessionChatNavigationPill
import dev.opencode.mobile.ui.sessionchat.SessionChatPillSlots
import dev.opencode.mobile.ui.sessionchat.SessionChatStep
import dev.opencode.mobile.ui.sessionchat.SessionChatStepFamily
import dev.opencode.mobile.ui.sessionchat.SessionChatStepKind
import dev.opencode.mobile.ui.sessionchat.SessionChatStepRail
import dev.opencode.mobile.ui.sessionchat.SessionChatStepStatus
import dev.opencode.mobile.ui.sessionchat.SessionChatSyncingPillTiming
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineBlock
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineBlocks
import dev.opencode.mobile.ui.sessionchat.ToolResultInspector
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineState
import dev.opencode.mobile.ui.sessionchat.TimelineApply
import dev.opencode.mobile.ui.sessionchat.TimelineFrame
import dev.opencode.mobile.ui.sessionchat.displayLabelRes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield
import java.util.Locale

private val LocalHideLiveRetryFailures = staticCompositionLocalOf { false }
private val LocalRetryCountdownBlockId = staticCompositionLocalOf<String?> { null }

/** The failure that ended the last turn; every other failure caption is history and drawn weak. */
private val LocalEndingFailureBlockId = staticCompositionLocalOf<String?> { null }
private val LocalNoticeModelNames = staticCompositionLocalOf { SessionChatNoticeModelNames() }

/** Opens the image viewer on a timeline gallery block and page; null in previews without a host. */
private val LocalOpenImageViewer = staticCompositionLocalOf<((galleryId: String, index: Int) -> Unit)?> { null }

/** Opens the Select text sheet over a cut message's whole text (#1043); null in previews without a host. */
private val LocalOpenFullMessage = staticCompositionLocalOf<((SessionChatMessageActionsTarget) -> Unit)?> { null }

internal data class SessionChatTimelineViewProps(
    val timeline: SessionChatTimelineState,
    val messages: List<SessionChatMessageItem>,
    val timelineFrame: TimelineFrame? = null,
    val isRefreshing: Boolean,
    val hasOlder: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val errorMessage: String?,
    val sessionBranchPill: SessionBranchPillUiState? = null,
    val syncingIndicatorLabel: UiText? = null,
    val workingIndicatorLabel: UiText? = null,
    val workingIndicatorFading: Boolean = false,
    /** A thought streams at the end of the turn: the turn pill reads Thinking and opens it (#1118). */
    val isThinking: Boolean = false,
    val sessionTodosVisible: Boolean = false,
    val sessionTodoCompletedCount: Int = 0,
    val sessionTodoTotalCount: Int = 0,
    val sessionTodoActivePreview: String? = null,
    val hideFloatStack: Boolean = false,
    /** Hide rate-limit and quota marks while the composer retry status is showing. */
    val hideLiveRetryFailures: Boolean = false,
    /** The session is retrying: the composer owns the countdown, so failure marks show none. */
    val hideRetryCountdown: Boolean = false,
    /** Model display names a "Switched to" notice shows; the model id when absent. */
    val noticeModelNames: SessionChatNoticeModelNames = SessionChatNoticeModelNames(),
    /** Extra bottom inset so the timeline can scroll under a floating composer. */
    val bottomOverlayInset: Dp = 0.dp,
    /** Session Composer style: Outline and fade draws its scrim between the list and the pills. */
    val composerStyle: SessionComposerStyle = SessionComposerStyle.OutlineFade,
    /** Measured composer height, including its bottom inset; sizes the composer scrim. */
    val composerHeight: Dp = 0.dp,
    /** Bottom-left live activity from the screen (requests, btw, queued). The timeline adds syncing and request failed. */
    val activityItems: List<SessionChatActivityItem> = emptyList(),
    /** A permission or question waits, even with its dock collapsed: the turn pill says so. */
    val isAwaitingUser: Boolean = false,
    /** The keyboard is up: the activity pill goes compact and the other corners hide. */
    val keyboardVisible: Boolean = false,
    val onActivityClick: (SessionChatActivityItem) -> Unit = {},
    val onActivityClose: (SessionChatActivityItem) -> Unit = {},
    val onRefresh: () -> Unit,
    val onRetry: () -> Unit = {},
    val onLoadOlder: () -> Unit = {},
    val onSessionBranchClick: () -> Unit = {},
    val onSessionBranchCopied: () -> Unit = {},
    val onSessionTodosClick: () -> Unit = {},
    val onMessageActionsTap: (SessionChatMessageActionsTarget) -> Unit,
    val onToolDetailTap: (SessionChatToolDetailTarget) -> Unit = {},
    val onToolGroupTap: (SessionChatToolGroupTarget) -> Unit = {},
    val onChildSessionTap: (sessionId: String, sessionTitle: String) -> Unit = { _, _ -> },
    val onChangesReviewTap: (assistantMessageId: String, initialFilePath: String?) -> Unit = { _, _ -> },
    val supportsSessionMessageDiff: Boolean = true,
    /** Step rails unfolded past `N earlier steps` (#779); owned by the Session Chat screen model. */
    val unfoldedStepRails: Set<String> = emptySet(),
    val onToggleStepRailFold: (railId: String) -> Unit = {},
    /** Activity card whose live sheet is open (#779); owned by the Session Chat screen model. */
    val presentedActivityCard: String? = null,
    /** What running child sessions on activity cards are doing, by child session id. */
    val activityCardChildren: Map<String, SessionChatChildActivity> = emptyMap(),
    val activityCardFooters: Map<String, SessionChatActivityFooter> = emptyMap(),
    val debouncedStepIds: Set<String> = emptySet(),
    val onOpenActivityCard: (blockId: String) -> Unit = {},
    val onDismissActivityCard: () -> Unit = {},
    /** Step of [presentedActivityCard] whose detail the sheet shows in place of its list. */
    val activityCardDetailStepId: String? = null,
    val onOpenActivityCardStep: (stepId: String) -> Unit = {},
    val onCloseActivityCardStep: () -> Unit = {},
    /** Gallery open in the full-screen image viewer, and its page; owned by the Session Chat screen model. */
    val imageViewer: SessionChatImageViewerState? = null,
    val onOpenImageViewer: (galleryId: String, index: Int) -> Unit = { _, _ -> },
    /** Show full message on a cut user message: the whole text for the Select text sheet. */
    val onShowFullMessage: ((SessionChatMessageActionsTarget) -> Unit)? = null,
    val onImageViewerPageChange: (index: Int) -> Unit = {},
    val onDismissImageViewer: () -> Unit = {},
    /** The session's `/goal`: the first context pill, its timeline rows and status row (#1007). */
    val goal: SessionChatGoalUiState? = null,
    val onGoalClick: () -> Unit = {},
    val onGoalAction: (SessionGoalAction) -> Unit = {},
    val onNewGoal: () -> Unit = {},
)

@Composable
internal fun SessionChatTimelineView(
    props: SessionChatTimelineViewProps,
    modifier: Modifier = Modifier,
) {
    if (props.timeline == SessionChatTimelineState.Ready) {
        SessionChatTimelineStateContent(props = props, modifier = modifier)
        return
    }
    // Loading, empty and failed timelines still show live activity: a collapsed
    // request or queued prompts must stay reachable.
    Box(modifier = modifier) {
        SessionChatTimelineStateContent(props = props, modifier = Modifier.fillMaxSize())
        if (props.composerStyle == SessionComposerStyle.OutlineFade) {
            OpenCodeComposerScrim(props.composerHeight, Modifier.align(Alignment.BottomCenter))
        }
        SessionChatTimelineActivityOnlySlot(props = props, modifier = Modifier.align(Alignment.BottomStart))
    }
}

/** Activity slot for timelines that are not ready yet (loading, empty, failed): no scroll, no failure pill. */
@Composable
private fun SessionChatTimelineActivityOnlySlot(
    props: SessionChatTimelineViewProps,
    modifier: Modifier = Modifier,
) {
    var stackOpen by remember { mutableStateOf(false) }
    var rowWidthPx by remember { mutableIntStateOf(0) }
    val slot = SessionChatPillSlots.activity(props.activityItems, props.keyboardVisible)
    val turnStatus =
        SessionChatPillSlots.turnStatus(
            label = props.workingIndicatorLabel,
            fading = props.workingIndicatorFading,
            isAwaitingUser = props.isAwaitingUser,
            items = props.activityItems,
            keyboardVisible = props.keyboardVisible,
            awayFromEnd = false,
            text = ResourcesUiTextLookup(LocalResources.current),
            thinking = props.isThinking,
        )
    val fold = rememberSessionChatPillRowFold(turnStatus, slot, trailing = emptyList(), availablePx = rowWidthPx)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = SessionChatCornerSlotsLayout.HorizontalPadding)
                .padding(bottom = SessionChatCornerSlotsLayout.rowBottom(props.bottomOverlayInset))
                .onSizeChanged { rowWidthPx = it.width },
    ) {
        SessionChatActivitySlotView(
            slot = slot,
            turnStatus = turnStatus,
            fold = fold,
            stackOpen = stackOpen,
            onStackOpenChange = { stackOpen = it },
            onClick = props.onActivityClick,
            onClose = props.onActivityClose,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionChatTimelineStateContent(
    props: SessionChatTimelineViewProps,
    modifier: Modifier,
) {
    when (props.timeline) {
        // The screen shows the draft's Run session in card instead of a timeline.
        SessionChatTimelineState.Draft -> Box(modifier = modifier.fillMaxSize())

        SessionChatTimelineState.Loading ->
            OpenCodeStatusStack(
                title = stringResource(R.string.timeline_state_loading_title),
                subtitle = stringResource(R.string.timeline_state_loading_subtitle),
                testTag = "sessionChatLoading",
                modifier = modifier.fillMaxSize(),
            )

        SessionChatTimelineState.Error ->
            OpenCodeEmptyState(
                title = stringResource(R.string.timeline_state_error_title),
                message = props.errorMessage?.takeIf { it.isNotBlank() } ?: stringResource(R.string.timeline_state_error_fallback),
                primaryAction =
                    OpenCodeEmptyStateAction(title = stringResource(R.string.timeline_state_retry)) {
                        props.onRetry()
                    },
                modifier = modifier.fillMaxSize(),
            )

        SessionChatTimelineState.Empty ->
            Box(
                modifier =
                    modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.timeline_state_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

        SessionChatTimelineState.Ready -> {
            val retryCountdownBlockId =
                remember(props.messages, props.hideRetryCountdown) {
                    if (props.hideRetryCountdown) null else SessionChatTimelineBlocks.retryCountdownBlockId(props.messages)
                }
            val endingFailureBlockId =
                remember(props.messages) { SessionChatPillSlots.endingFailure(props.messages)?.line?.blockID }
            val serverImageLoader = LocalOpenCodeAttachmentImageLoader.current
            val fullImageLoader = LocalSessionChatFullImageLoader.current
            val galleryLoader =
                remember(serverImageLoader, fullImageLoader) {
                    SessionChatGalleryImageLoader(fullImageLoader = fullImageLoader, serverLoader = serverImageLoader)
                }
            // Swaps what the loader can resolve without recomposing the timeline for it.
            galleryLoader.update(props.messages)
            val timelineMessages =
                remember(props.messages, props.goal) { SessionChatGoalTimeline.withStatusRow(props.messages, props.goal) }
            val goalContext =
                SessionChatGoalTimelineContext(
                    goal = props.goal,
                    onOpenSheet = props.onGoalClick,
                    onAction = props.onGoalAction,
                    onNewGoal = props.onNewGoal,
                )
            CompositionLocalProvider(
                LocalSessionChatGoal provides goalContext,
                LocalHideLiveRetryFailures provides props.hideLiveRetryFailures,
                LocalRetryCountdownBlockId provides retryCountdownBlockId,
                LocalEndingFailureBlockId provides endingFailureBlockId,
                LocalNoticeModelNames provides props.noticeModelNames,
                LocalOpenCodeGalleryImageLoader provides galleryLoader,
                LocalOpenImageViewer provides props.onOpenImageViewer,
                LocalOpenFullMessage provides props.onShowFullMessage,
            ) {
            SessionChatTimelineReadyView(
                messages = timelineMessages,
                timelineFrame = props.timelineFrame,
                isRefreshing = props.isRefreshing,
                hasOlder = props.hasOlder,
                isLoadingOlder = props.isLoadingOlder,
                sessionBranchPill = props.sessionBranchPill,
                syncingIndicatorLabel = props.syncingIndicatorLabel?.resolve(),
                workingIndicatorLabel = props.workingIndicatorLabel,
                workingIndicatorFading = props.workingIndicatorFading,
                isThinking = props.isThinking,
                sessionTodosVisible = props.sessionTodosVisible,
                sessionTodoCompletedCount = props.sessionTodoCompletedCount,
                sessionTodoTotalCount = props.sessionTodoTotalCount,
                sessionTodoActivePreview = props.sessionTodoActivePreview,
                hideFloatStack = props.hideFloatStack,
                bottomOverlayInset = props.bottomOverlayInset,
                composerStyle = props.composerStyle,
                composerHeight = props.composerHeight,
                activityItems = props.activityItems,
                isAwaitingUser = props.isAwaitingUser,
                keyboardVisible = props.keyboardVisible,
                isRetrying = props.hideRetryCountdown,
                onActivityClick = props.onActivityClick,
                onActivityClose = props.onActivityClose,
                onRefresh = props.onRefresh,
                onLoadOlder = props.onLoadOlder,
                onSessionBranchClick = props.onSessionBranchClick,
                onSessionBranchCopied = props.onSessionBranchCopied,
                onSessionTodosClick = props.onSessionTodosClick,
                onMessageActionsTap = props.onMessageActionsTap,
                onToolDetailTap = props.onToolDetailTap,
                onToolGroupTap = props.onToolGroupTap,
                onChildSessionTap = props.onChildSessionTap,
                onChangesReviewTap = props.onChangesReviewTap,
                supportsSessionMessageDiff = props.supportsSessionMessageDiff,
                unfoldedStepRails = props.unfoldedStepRails,
                onToggleStepRailFold = props.onToggleStepRailFold,
                activityCardChildren = props.activityCardChildren,
                activityCardFooters = props.activityCardFooters,
                debouncedStepIds = props.debouncedStepIds,
                onOpenActivityCard = props.onOpenActivityCard,
                goal = props.goal,
                onGoalClick = props.onGoalClick,
                modifier = modifier,
            )
            ActivityCardSheet(props = props)
            SessionChatImageViewerHost(
                state = props.imageViewer,
                images = props.imageViewer?.let { SessionChatImageGalleries.images(props.messages, it.galleryId) },
                loader = galleryLoader,
                onPageChange = props.onImageViewerPageChange,
                onDismiss = props.onDismissImageViewer,
            )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionChatTimelineReadyView(
    messages: List<SessionChatMessageItem>,
    timelineFrame: TimelineFrame?,
    isRefreshing: Boolean,
    hasOlder: Boolean,
    isLoadingOlder: Boolean,
    sessionBranchPill: SessionBranchPillUiState?,
    syncingIndicatorLabel: String?,
    workingIndicatorLabel: UiText?,
    workingIndicatorFading: Boolean,
    isThinking: Boolean,
    sessionTodosVisible: Boolean,
    sessionTodoCompletedCount: Int,
    sessionTodoTotalCount: Int,
    sessionTodoActivePreview: String?,
    hideFloatStack: Boolean,
    bottomOverlayInset: Dp,
    composerStyle: SessionComposerStyle,
    composerHeight: Dp,
    activityItems: List<SessionChatActivityItem>,
    isAwaitingUser: Boolean,
    keyboardVisible: Boolean,
    isRetrying: Boolean,
    onActivityClick: (SessionChatActivityItem) -> Unit,
    onActivityClose: (SessionChatActivityItem) -> Unit,
    onRefresh: () -> Unit,
    onLoadOlder: () -> Unit,
    onSessionBranchClick: () -> Unit,
    onSessionBranchCopied: () -> Unit,
    onSessionTodosClick: () -> Unit,
    onMessageActionsTap: (SessionChatMessageActionsTarget) -> Unit,
    onToolDetailTap: (SessionChatToolDetailTarget) -> Unit,
    onToolGroupTap: (SessionChatToolGroupTarget) -> Unit,
    onChildSessionTap: (sessionId: String, sessionTitle: String) -> Unit,
    onChangesReviewTap: (assistantMessageId: String, initialFilePath: String?) -> Unit,
    supportsSessionMessageDiff: Boolean,
    unfoldedStepRails: Set<String>,
    onToggleStepRailFold: (railId: String) -> Unit,
    activityCardChildren: Map<String, SessionChatChildActivity>,
    activityCardFooters: Map<String, SessionChatActivityFooter>,
    debouncedStepIds: Set<String>,
    onOpenActivityCard: (blockId: String) -> Unit,
    goal: SessionChatGoalUiState?,
    onGoalClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    var topOverlayInsetPx by remember { mutableIntStateOf(0) }
    val topOverlayInset = with(density) { topOverlayInsetPx.toDp() }
    // Corner slots: "+N" stack, closed failure pills, the reader's place for "N new", the revealed row.
    var activityStackOpen by remember { mutableStateOf(false) }
    var dismissedFailureBlockIds by remember { mutableStateOf(emptySet<String>()) }
    var newMessagesBaselineId by remember { mutableStateOf<String?>(null) }
    var revealed by remember { mutableStateOf<SessionChatReveal?>(null) }
    var pillRowWidthPx by remember { mutableIntStateOf(0) }
    val pillText = ResourcesUiTextLookup(LocalResources.current)
    val displayedSyncingLabel = rememberDisplayedSyncingLabel(syncingIndicatorLabel)
    val latestFailure = remember(messages, isRetrying) { SessionChatPillSlots.latestFailure(messages, isRetrying) }
    val allActivityItems =
        buildList {
            latestFailure?.takeIf { it.blockId !in dismissedFailureBlockIds }?.let(::add)
            addAll(activityItems)
        }
    val activitySlot = SessionChatPillSlots.activity(allActivityItems, keyboardVisible)
    // Whether the list reserves the activity pill row. It follows the pill only at the end
    // of the chat: with reverseLayout the reserve is before-content padding, so changing it
    // while scrolled away would move every visible row.
    // The turn pill's fold does not change whether it holds the row, so "away" is irrelevant here.
    val turnStatusHoldsRow =
        SessionChatPillSlots
            .turnStatus(
                label = workingIndicatorLabel,
                fading = workingIndicatorFading,
                isAwaitingUser = isAwaitingUser,
                items = allActivityItems,
                keyboardVisible = keyboardVisible,
                awayFromEnd = false,
                text = pillText,
                thinking = isThinking,
            )?.reservesRow == true
    val hasActivityRow = activitySlot.primary != null || turnStatusHoldsRow
    var reservesActivityRow by remember { mutableStateOf(hasActivityRow) }
    // Springs to the new reserve so a pinned list glides instead of jumping. Away from the end
    // the reserve never changes (reservesActivityRow), so nothing moves.
    val animatedReserve by animateDpAsState(
        targetValue = SessionChatCornerSlotsLayout.reservedHeight(hasActivity = reservesActivityRow),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = PILL_RESERVE_ANIMATION_LABEL,
    )
    val listBottomInset = bottomOverlayInset + animatedReserve.coerceAtLeast(0.dp)
    // Only user drag/fling holds applies — not programmatic auto-follow
    // (listState.isScrollInProgress is true for both; iOS holds on isDragging /
    // isDecelerating / isUserScrolling only).
    val userScroll = rememberMessageListUserScroll(listState)
    val isUserScrollInProgress = userScroll.inProgress
    // isScrollInProgress drops the moment a fling ends; userScroll filters out auto-follow.
    val latestUserScroll = rememberUpdatedState(isUserScrollInProgress)
    val userScrollProbe = remember(listState) { { listState.isScrollInProgress && latestUserScroll.value } }

    // Host-side latest-wins hold under user drag/fling (iOS pendingApply parity).
    // Required frames flush immediately; other kinds keep the committed snapshot.
    var committedMessages by remember { mutableStateOf(messages) }
    var committedFrame by remember { mutableStateOf(timelineFrame) }
    LaunchedEffect(
        messages,
        timelineFrame,
        isUserScrollInProgress,
    ) {
        val hold =
            MessageListTimelineApplyHold.shouldHold(
                isUserScrollInProgress = isUserScrollInProgress,
                isRequired = timelineFrame?.isRequired == true,
            )
        if (!hold) {
            committedMessages = messages
            committedFrame = timelineFrame
        } else {
            runCatching {
                Log.d(
                    "SessionChatScroll",
                    "timelineApplyHold userScroll=true required=false " +
                        "incomingCount=${messages.size} committedCount=${committedMessages.size}",
                )
            }
        }
    }

    val apply = committedFrame?.let(TimelineApply::classify)
    val layoutAffectingRevision = apply?.layoutAffectingRevision ?: 0L
    val structureAffectingRevision = apply?.structureAffectingRevision ?: 0L
    val growBottomRevision = apply?.growBottomRevision ?: 0L
    // List keys, not row ids: visible-anchor restore matches them against item keys.
    val messageIds =
        remember(committedMessages, committedFrame) {
            committedMessages.map { committedFrame?.listKey(it.id) ?: it.id }
        }
    // Optimistic rows of a send from this device: their arrival scrolls to the end.
    val localSendIds =
        remember(committedMessages, committedFrame) {
            committedMessages
                .filter { it.role == MessageRole.User && it.isPending }
                .mapTo(mutableSetOf()) { committedFrame?.listKey(it.id) ?: it.id }
        }
    val timeline =
        rememberMessageListTimeline(
            messageCount = committedMessages.size,
            layoutAffectingRevision = layoutAffectingRevision,
            structureAffectingRevision = structureAffectingRevision,
            growBottomRevision = growBottomRevision,
            localSendIds = localSendIds,
            autoFollowEnabled = true,
            messageIdsChronological = messageIds,
            listState = listState,
            userScroll = userScroll,
        )

    // The newest row, and the reply still streaming above prompts sent while it runs.
    val growingRowIds = remember(committedMessages) { sessionChatGrowingRowIds(committedMessages) }

    LaunchedEffect(hasActivityRow, timeline.isPinnedToEnd) {
        reservesActivityRow =
            SessionChatPillSlots.reservesActivityRow(
                reserved = reservesActivityRow,
                hasActivity = hasActivityRow,
                pinnedToEnd = timeline.isPinnedToEnd,
            )
    }

    LaunchedEffect(timeline.showScrollToEnd) {
        newMessagesBaselineId = if (timeline.showScrollToEnd) messages.lastOrNull()?.id else null
    }

    val oldestMessageId = committedMessages.firstOrNull()?.id
    val oldestMessageKey = oldestMessageId?.let { committedFrame?.listKey(it) ?: it }
    val oldestVisible by remember(listState, oldestMessageKey) {
        derivedStateOf {
            oldestMessageId != null &&
                listState.layoutInfo.visibleItemsInfo.any { it.key == oldestMessageKey }
        }
    }
    val olderLoadIntent = remember { MessageListOlderLoadIntent() }
    var lastVisibleIndex by remember { mutableIntStateOf(listState.firstVisibleItemIndex) }
    var lastVisibleOffset by remember { mutableIntStateOf(listState.firstVisibleItemScrollOffset) }
    var olderLoadArmed by remember { mutableStateOf(false) }
    val latestOnLoadOlder by rememberUpdatedState(onLoadOlder)
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        withFrameNanos { }
        olderLoadIntent.markPresentationSettled()
    }
    LaunchedEffect(listState, userScroll.inProgress, oldestVisible, hasOlder, isLoadingOlder) {
        snapshotFlow {
            Triple(
                userScroll.inProgress,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }.collect { (inProgress, index, offset) ->
            val towardOldest =
                MessageListOlderHistory.isTowardOldest(
                    previousIndex = lastVisibleIndex,
                    previousOffset = lastVisibleOffset,
                    index = index,
                    offset = offset,
                )
            lastVisibleIndex = index
            lastVisibleOffset = offset
            olderLoadIntent.onUserScroll(
                inProgress = inProgress,
                towardOldest = towardOldest,
            )
            olderLoadArmed =
                olderLoadIntent.shouldLoadOlder(
                    hasOlder = hasOlder,
                    isLoadingOlder = isLoadingOlder,
                    oldestVisible = oldestVisible,
                )
        }
    }
    LaunchedEffect(oldestVisible, hasOlder, isLoadingOlder, olderLoadArmed) {
        if (
            olderLoadIntent.shouldLoadOlder(
                hasOlder = hasOlder,
                isLoadingOlder = isLoadingOlder,
                oldestVisible = oldestVisible,
            )
        ) {
            olderLoadIntent.consume()
            olderLoadArmed = false
            latestOnLoadOlder()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            CompositionLocalProvider(LocalOpenCodeUserScrollInProgress provides userScrollProbe) {
                MessageListReversedTimelineColumn(
                    timeline = timeline,
                    items = committedMessages,
                    bottomAnchorKey = SESSION_CHAT_BOTTOM_ANCHOR_KEY,
                    modifier =
                        Modifier.fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top =
                                MessageListTimelineDefaults.contentPadding.calculateTopPadding() +
                                    topOverlayInset,
                            // reverseLayout: bottom padding is beforeContent (visual bottom).
                            // Overlay inset is composer height + 16 end-pin gap — do not also
                            // add the default 12 or the resting gap becomes 28. The activity
                            // pill row adds its own clearance so it never covers the last message.
                            bottom = listBottomInset,
                        ),
                    // A server echo keeps the item slot of the optimistic row it replaced.
                    key = { message -> committedFrame?.listKey(message.id) ?: message.id },
                ) { message, isNewestMessage, onContentSizeSettled ->
                    val revealAlpha =
                        rememberRevealHighlightAlpha(
                            token = revealed?.takeIf { it.messageId == message.id }?.token,
                            // Flash once: a row scrolled back into view must not flash again.
                            onFinished = { token -> if (revealed?.token == token) revealed = null },
                        )
                    val revealColor = openCodeColor("error")
                    SessionChatMessageRow(
                        message = message,
                        onMessageActionsTap = onMessageActionsTap,
                        onToolDetailTap = onToolDetailTap,
                        onToolGroupTap = onToolGroupTap,
                        onChildSessionTap = onChildSessionTap,
                        onChangesReviewTap = onChangesReviewTap,
                        supportsSessionMessageDiff = supportsSessionMessageDiff,
                        unfoldedStepRails = unfoldedStepRails,
                        onToggleStepRailFold = onToggleStepRailFold,
                        activityCardChildren = activityCardChildren,
                        activityCardFooters = activityCardFooters,
                        debouncedStepIds = debouncedStepIds,
                        onOpenActivityCard = onOpenActivityCard,
                        // While following the end, the newest rows' height glides as text
                        // streams in, so each batch slides the thread up instead of jumping it.
                        // Off the end nothing animates: the reader's place must not move.
                        animateSizeChanges =
                            timeline.isPinnedToEnd &&
                                message.id in growingRowIds,
                        onContentSizeAnimationFinished = onContentSizeSettled,
                        modifier =
                            Modifier
                                .messageListTimelineItemSpacing(isNewestMessage)
                                .drawBehind {
                                    val alpha = revealAlpha.value
                                    if (alpha > 0f) {
                                        drawRoundRect(
                                            color = revealColor.copy(alpha = REVEAL_HIGHLIGHT_ALPHA * alpha),
                                            cornerRadius = CornerRadius(12.dp.toPx()),
                                        )
                                    }
                                },
                    )
                }
            }
        }

        if (composerStyle == SessionComposerStyle.OutlineFade) {
            OpenCodeComposerScrim(
                composerHeight = composerHeight,
                modifier = Modifier.align(Alignment.BottomCenter),
                awayFromEnd = timeline.showScrollToEnd,
            )
        }

        // Stays up while a sheet is open: the pill that opened it should not vanish,
        // and its measured top inset keeps the timeline from shifting under the sheet.
        val contextItems =
            SessionChatPillSlots.context(
                todosCompleted = sessionTodoCompletedCount.takeIf { sessionTodosVisible },
                todosTotal = sessionTodoTotalCount.takeIf { sessionTodosVisible },
                branch = sessionBranchPill,
                goal = goal,
            )
        LaunchedEffect(contextItems.isEmpty()) {
            if (contextItems.isEmpty()) {
                topOverlayInsetPx = 0
            }
        }
        // Hidden, not removed, with the keyboard up: topOverlayInsetPx keeps its last height.
        if (contextItems.isNotEmpty() && SessionChatPillSlots.showsContext(keyboardVisible)) {
            SessionChatContextSlotView(
                items = contextItems,
                todosActivePreview = sessionTodoActivePreview,
                onTodosClick = onSessionTodosClick,
                onBranchClick = onSessionBranchClick,
                onBranchCopied = onSessionBranchCopied,
                onGoalClick = onGoalClick,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .onGloballyPositioned { coordinates ->
                            val height = coordinates.size.height
                            if (height != topOverlayInsetPx) {
                                topOverlayInsetPx = height
                            }
                        }.padding(top = 10.dp)
                        .padding(horizontal = SessionChatCornerSlotsLayout.HorizontalPadding),
            )
        }

        val navigationPill =
            if (hideFloatStack) {
                null
            } else {
                SessionChatPillSlots.navigation(
                    awayFromEnd = timeline.showScrollToEnd,
                    newCount = SessionChatPillSlots.newMessageCount(messages.map { it.id }, newMessagesBaselineId),
                    keyboardVisible = keyboardVisible,
                )
            }
        // Away from the end the left side folds into one round pill; Syncing shrinks to a circle.
        val awayFromEnd = timeline.showScrollToEnd
        val displayedActivitySlot =
            SessionChatPillSlots.activity(allActivityItems, keyboardVisible, awayFromEnd = awayFromEnd)
        val turnStatusSlot =
            SessionChatPillSlots.turnStatus(
                label = workingIndicatorLabel,
                fading = workingIndicatorFading,
                isAwaitingUser = isAwaitingUser,
                items = allActivityItems,
                keyboardVisible = keyboardVisible,
                awayFromEnd = awayFromEnd,
                text = pillText,
                thinking = isThinking,
            )
        // Kept while Syncing animates out, so it does not flash the default text on exit.
        val syncingText = rememberLastNonNull(displayedSyncingLabel, stringResource(R.string.timeline_syncing))
        val navigationText = rememberLastNonNull(navigationPill, SessionChatNavigationPill(0))
        val trailingPills =
            buildList {
                displayedSyncingLabel?.let {
                    add(OpenCodeFloatingPillLayout.Counter(it) to SessionChatPillSlots.syncingCompact(awayFromEnd, keyboardVisible))
                }
                navigationPill?.let {
                    add(
                        OpenCodeFloatingPillLayout.IconLabel(OpenCodeIcons.ArrowDownward, SessionChatNavigationCopy.label(it).resolve()) to false,
                    )
                }
            }
        val pillRowFold =
            rememberSessionChatPillRowFold(
                turnStatusSlot,
                displayedActivitySlot,
                trailingPills,
                pillRowWidthPx,
                hasNavigation = navigationPill != null,
            )
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = SessionChatCornerSlotsLayout.HorizontalPadding)
                    .padding(bottom = SessionChatCornerSlotsLayout.rowBottom(bottomOverlayInset))
                    .onSizeChanged { pillRowWidthPx = it.width },
            horizontalArrangement = Arrangement.spacedBy(SessionChatCornerSlotsLayout.Spacing),
            verticalAlignment = Alignment.Bottom,
        ) {
            SessionChatActivitySlotView(
                slot = displayedActivitySlot,
                turnStatus = turnStatusSlot,
                fold = pillRowFold,
                stackOpen = activityStackOpen,
                onStackOpenChange = { activityStackOpen = it },
                onClick = { item ->
                    if (item is SessionChatActivityItem.RequestFailed) {
                        val chronological = committedMessages.indexOfFirst { it.id == item.messageId }
                        if (chronological >= 0) {
                            // Lazy order: bottom anchor, then messages newest first.
                            timeline.scrollController.revealItem(
                                index = 1 + (committedMessages.size - 1 - chronological),
                                messageCount = timeline.messageCount,
                                tolerancePx = timeline.autoFollowTolerancePx,
                                bottomAnchorHeightPx = timeline.bottomAnchorHeightPx,
                            )
                            revealed = SessionChatReveal(item.messageId, (revealed?.token ?: 0) + 1)
                        }
                    } else {
                        onActivityClick(item)
                    }
                },
                onClose = { item ->
                    if (item is SessionChatActivityItem.RequestFailed) {
                        dismissedFailureBlockIds = dismissedFailureBlockIds + item.blockId
                    } else {
                        onActivityClose(item)
                    }
                },
            )
            Spacer(modifier = Modifier.weight(1f))
            // Bottom right, overlay only: Syncing left of scroll-to-end. Neither reserves list space.
            // The gap lives inside the scroll-to-end reveal so it grows and shrinks with that pill.
            Row(verticalAlignment = Alignment.Bottom) {
                SessionChatPillReveal(visible = displayedSyncingLabel != null) {
                    SessionChatSyncingSlotView(
                        label = syncingText,
                        compact = SessionChatPillSlots.syncingCompact(awayFromEnd, keyboardVisible),
                    )
                }
                SessionChatPillReveal(visible = navigationPill != null) {
                    SessionChatNavigationSlotView(
                        modifier = Modifier.padding(start = SessionChatCornerSlotsLayout.Spacing),
                        pill = navigationText,
                        onClick = {
                            ProductAnalytics.logUserAction(
                                screenId = ProductAnalytics.Screen.SESSION_CHAT,
                                actionId = ProductAnalytics.Action.CHAT_SCROLL_TO_END,
                            )
                            timeline.scrollController.animateToEnd(
                                messageCount = timeline.messageCount,
                                tolerancePx = timeline.autoFollowTolerancePx,
                                bottomAnchorHeightPx = timeline.bottomAnchorHeightPx,
                                autoFollowEnabled = true,
                            )
                        },
                    )
                }
            }
        }
    }
}

/** A row the activity pill scrolled to; [token] restarts the flash on a repeat tap. */
private data class SessionChatReveal(
    val messageId: String,
    val token: Int,
)

private const val REVEAL_HIGHLIGHT_ALPHA = 0.12f

/**
 * Rows whose height glides while the list follows the end: the newest one, and the reply that
 * goes on streaming above prompts sent while it runs.
 */
internal fun sessionChatGrowingRowIds(messages: List<SessionChatMessageItem>): Set<String> {
    val reply = messages.lastOrNull { it.role != MessageRole.User && it.role != MessageRole.Notice }
    return setOfNotNull(messages.lastOrNull()?.id, reply?.id)
}

/** Fades a revealed row's tint in, holds it, fades it out, then reports [onFinished] with its token. */
@Composable
private fun rememberRevealHighlightAlpha(
    token: Int?,
    onFinished: (token: Int) -> Unit,
): Animatable<Float, AnimationVector1D> {
    val alpha = remember { Animatable(0f) }
    val latestOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(token) {
        if (token == null) {
            alpha.snapTo(0f)
            return@LaunchedEffect
        }
        alpha.animateTo(1f, tween(durationMillis = 200))
        delay(900)
        alpha.animateTo(0f, tween(durationMillis = 800))
        latestOnFinished(token)
    }
    return alpha
}

@Composable
private fun SessionChatMessageRow(
    message: SessionChatMessageItem,
    onMessageActionsTap: (SessionChatMessageActionsTarget) -> Unit,
    onToolDetailTap: (SessionChatToolDetailTarget) -> Unit,
    onToolGroupTap: (SessionChatToolGroupTarget) -> Unit,
    onChildSessionTap: (sessionId: String, sessionTitle: String) -> Unit,
    onChangesReviewTap: (assistantMessageId: String, initialFilePath: String?) -> Unit,
    supportsSessionMessageDiff: Boolean,
    unfoldedStepRails: Set<String>,
    onToggleStepRailFold: (railId: String) -> Unit,
    activityCardChildren: Map<String, SessionChatChildActivity>,
    activityCardFooters: Map<String, SessionChatActivityFooter>,
    debouncedStepIds: Set<String>,
    onOpenActivityCard: (blockId: String) -> Unit,
    animateSizeChanges: Boolean,
    onContentSizeAnimationFinished: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Session Chat text size (#1044): messages, inline code, code blocks, tool lines.
    OpenCodeTextRegion(AppearanceTextRegion.SessionChat) {
        SessionChatMessageRowContent(
            message = message,
            onMessageActionsTap = onMessageActionsTap,
            onToolDetailTap = onToolDetailTap,
            onToolGroupTap = onToolGroupTap,
            onChildSessionTap = onChildSessionTap,
            onChangesReviewTap = onChangesReviewTap,
            supportsSessionMessageDiff = supportsSessionMessageDiff,
            unfoldedStepRails = unfoldedStepRails,
            onToggleStepRailFold = onToggleStepRailFold,
            activityCardChildren = activityCardChildren,
            activityCardFooters = activityCardFooters,
            debouncedStepIds = debouncedStepIds,
            onOpenActivityCard = onOpenActivityCard,
            animateSizeChanges = animateSizeChanges,
            onContentSizeAnimationFinished = onContentSizeAnimationFinished,
            modifier = modifier,
        )
    }
}

@Composable
private fun SessionChatMessageRowContent(
    message: SessionChatMessageItem,
    onMessageActionsTap: (SessionChatMessageActionsTarget) -> Unit,
    onToolDetailTap: (SessionChatToolDetailTarget) -> Unit,
    onToolGroupTap: (SessionChatToolGroupTarget) -> Unit,
    onChildSessionTap: (sessionId: String, sessionTitle: String) -> Unit,
    onChangesReviewTap: (assistantMessageId: String, initialFilePath: String?) -> Unit,
    supportsSessionMessageDiff: Boolean,
    unfoldedStepRails: Set<String>,
    onToggleStepRailFold: (railId: String) -> Unit,
    activityCardChildren: Map<String, SessionChatChildActivity>,
    activityCardFooters: Map<String, SessionChatActivityFooter>,
    debouncedStepIds: Set<String>,
    onOpenActivityCard: (blockId: String) -> Unit,
    animateSizeChanges: Boolean,
    onContentSizeAnimationFinished: (() -> Unit)?,
    modifier: Modifier,
) {
    fun openMessageActions(
        showsRevertMessage: Boolean,
        codeBlock: String? = null,
    ) {
        onMessageActionsTap(message.messageActionsTarget(showsRevertMessage = showsRevertMessage, codeBlock = codeBlock))
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .messageListAnimateLastMessageSize(
                    animateSizeChanges = animateSizeChanges,
                    onContentSizeAnimationFinished = onContentSizeAnimationFinished,
                ),
        horizontalAlignment =
            if (message.role == MessageRole.User) {
                Alignment.End
            } else {
                Alignment.Start
            },
    ) {
        when (message.role) {
            MessageRole.User ->
                OpenCodeOutgoingMessage(
                    text = message.text,
                    renderedMarkdown = message.renderedMarkdown,
                    metadataLabel = message.metadataLabel,
                    sentAtEpochMs = message.sentAtEpochMs,
                    content = message.outgoingContent(onShowFullMessage = LocalOpenFullMessage.current),
                    steering = message.outgoingSteering(),
                    modifier = Modifier.fillMaxWidth(),
                    // A pending steer has no message actions; the Up next sheet owns it.
                    onClick =
                        if (message.steer?.isPending == true) {
                            null
                        } else {
                            { openMessageActions(showsRevertMessage = true) }
                        },
                    onImageClick = LocalOpenImageViewer.current,
                    label =
                        message.goalKickoffId?.let {
                            OpenCodeOutgoingMessageLabel(stringResource(R.string.session_chat_goal_bubble_label), SessionChatGoalIcon)
                        },
                    links = sessionChatLinkCards(message.renderedMarkdown, enabled = SessionChatDisplayPreferences.linkCards),
                )

            MessageRole.Assistant ->
                AssistantMessageContent(
                    message = message,
                    onOpenMessageActions = { target ->
                        openMessageActions(
                            showsRevertMessage = false,
                            codeBlock = (target as? OpenCodeMessageTapTarget.CodeBlock)?.code,
                        )
                    },
                    onToolDetailTap = onToolDetailTap,
                    onToolGroupTap = onToolGroupTap,
                    onChildSessionTap = onChildSessionTap,
                    onChangesReviewTap = onChangesReviewTap,
                    supportsSessionMessageDiff = supportsSessionMessageDiff,
                    unfoldedStepRails = unfoldedStepRails,
                    onToggleStepRailFold = onToggleStepRailFold,
                    activityCardChildren = activityCardChildren,
                    activityCardFooters = activityCardFooters,
                    debouncedStepIds = debouncedStepIds,
                    onOpenActivityCard = onOpenActivityCard,
                )

            MessageRole.Notice ->
                message.blocks.forEach { block ->
                    when {
                        block is SessionChatTimelineBlock.GoalStatus -> key(block.blockID) { SessionChatGoalStatusRow() }
                        block is SessionChatTimelineBlock.Notice && block.notice is TimelineNotice.GoalSet ->
                            key(block.blockID) { SessionChatGoalSetRow(block.notice) }
                        block is SessionChatTimelineBlock.Notice -> key(block.blockID) { TimelineNoticeBlock(block) }
                    }
                }

            MessageRole.Command, MessageRole.Tool, MessageRole.Unknown ->
                FallbackMessageBubble(
                    roleLabel = stringResource(message.role.displayLabelRes()),
                    text = message.text,
                )
        }
    }
}

private fun SessionChatMessageItem.outgoingSteering(): OpenCodeOutgoingMessageSteering? =
    steer?.let { mark ->
        if (mark.isPending) {
            OpenCodeOutgoingMessageSteering.Pending(showsLabel = mark.showsLabel)
        } else {
            OpenCodeOutgoingMessageSteering.Delivered(showsLabel = mark.showsLabel)
        }
    }

/**
 * The Message sheet acts on the whole message: Copy message and Select text never see the part a
 * cut message shows (#1043).
 */
internal fun SessionChatMessageItem.messageActionsTarget(
    showsRevertMessage: Boolean,
    codeBlock: String? = null,
): SessionChatMessageActionsTarget =
    SessionChatMessageActionsTarget(
        id = id,
        text = text,
        showsRevertMessage = showsRevertMessage,
        codeBlock = codeBlock,
    )

/** What Show full message opens: the whole text, titled Full message. */
internal fun SessionChatMessageItem.fullMessageTarget(): SessionChatMessageActionsTarget =
    SessionChatMessageActionsTarget(
        id = id,
        text = text,
        showsRevertMessage = false,
        isFullMessage = true,
    )

internal fun SessionChatMessageItem.outgoingContent(
    onShowFullMessage: ((SessionChatMessageActionsTarget) -> Unit)?,
): List<OpenCodeOutgoingMessageContent> {
    val textBlockCount = blocks.count { it is SessionChatTimelineBlock.Text }
    // Sent attachments and image galleries sit above the text they came with, as on iOS.
    val (media, rest) =
        blocks.partition {
            it is SessionChatTimelineBlock.ImageGallery || it is SessionChatTimelineBlock.Attachment
        }
    val ordered = media + rest
    return ordered.mapNotNull { block ->
        when (block) {
            is SessionChatTimelineBlock.Text ->
                OpenCodeOutgoingMessageContent.Text(
                    text = block.text,
                    renderedMarkdown =
                        if (block.limit != null) {
                            // Only a document parsed from the shown part rides on a cut text.
                            block.renderedMarkdown
                        } else {
                            block.renderedMarkdown ?: renderedMarkdown.takeIf { textBlockCount == 1 }
                        },
                    limit =
                        block.limit?.let { limit ->
                            OpenCodeOutgoingMessageLimit(
                                shownCharacters = limit.shownCharacters,
                                totalCharacters = limit.totalCharacters,
                                onShowFull = onShowFullMessage?.let { open -> { open(fullMessageTarget()) } },
                            )
                        },
                )
            is SessionChatTimelineBlock.Attachment ->
                OpenCodeOutgoingMessageContent.Attachment(AttachmentPresentationMapper.from(block.attachment), id = block.blockID)
            is SessionChatTimelineBlock.ImageGallery ->
                OpenCodeOutgoingMessageContent.ImageGallery(
                    id = block.blockID,
                    images = block.images.map(SessionChatImageGalleries::galleryImage),
                )
            is SessionChatTimelineBlock.ToolCard, is SessionChatTimelineBlock.ToolGroup,
            is SessionChatTimelineBlock.ChildSessionRow,
            is SessionChatTimelineBlock.Reasoning,
            is SessionChatTimelineBlock.StepRail,
            is SessionChatTimelineBlock.ActivityCard,
            is SessionChatTimelineBlock.StopNote,
            is SessionChatTimelineBlock.FailureLine,
            is SessionChatTimelineBlock.Notice,
            is SessionChatTimelineBlock.GoalStatus,
            -> null
        }
    }
}

@Composable
private fun AssistantMessageContent(
    message: SessionChatMessageItem,
    onOpenMessageActions: (OpenCodeMessageTapTarget) -> Unit,
    onToolDetailTap: (SessionChatToolDetailTarget) -> Unit,
    onToolGroupTap: (SessionChatToolGroupTarget) -> Unit,
    onChildSessionTap: (sessionId: String, sessionTitle: String) -> Unit,
    onChangesReviewTap: (assistantMessageId: String, initialFilePath: String?) -> Unit,
    supportsSessionMessageDiff: Boolean,
    unfoldedStepRails: Set<String>,
    onToggleStepRailFold: (railId: String) -> Unit,
    activityCardChildren: Map<String, SessionChatChildActivity>,
    activityCardFooters: Map<String, SessionChatActivityFooter>,
    debouncedStepIds: Set<String>,
    onOpenActivityCard: (blockId: String) -> Unit,
) {
    // Rows never render empty — unpaintable blocks are filtered and an empty
    // result falls back to the live placeholder.
    val blocks = SessionChatTimelineBlocks.paintedBlocks(message)
    // A sole text block takes the message-scoped markdown.
    val textBlockCount = blocks.count { it.markdownText != null }

    val toolTaps =
        ToolTapTargets(
            messageId = message.id,
            supportsSessionMessageDiff = supportsSessionMessageDiff,
            onChildSessionTap = onChildSessionTap,
            onChangesReviewTap = onChangesReviewTap,
            onToolDetailTap = onToolDetailTap,
            toolDetails = LocalSessionChatToolDetailResolver.current,
            text = rememberUiTextLookup(),
        )

    fun toolCardAction(block: SessionChatTimelineBlock.ToolCard): (() -> Unit)? = toolTaps.toolCardAction(block)

    fun stepAction(step: SessionChatStep): (() -> Unit)? = toolTaps.stepAction(step)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        blocks.forEach { block ->
            key(block.blockID) {
                when (block) {
                    is SessionChatTimelineBlock.Text -> {
                        val renderedMarkdown =
                            block.renderedMarkdown
                                ?: message.renderedMarkdown.takeIf { textBlockCount == 1 }
                        AssistantMessageBubble(
                            text = block.text,
                            renderedMarkdown = renderedMarkdown,
                            isStreaming = message.isStreaming,
                            onTextTap = onOpenMessageActions,
                        )
                    }
                    is SessionChatTimelineBlock.Attachment -> {
                        val openViewer = LocalOpenImageViewer.current
                        OpenCodeMessageAttachment(
                            AttachmentPresentationMapper.from(block.attachment),
                            onOpenImage = openViewer?.let { open -> { open(block.blockID, 0) } },
                        )
                    }
                    is SessionChatTimelineBlock.ImageGallery -> {
                        val openViewer = LocalOpenImageViewer.current
                        OpenCodeImageGallery(
                            images = block.images.map(SessionChatImageGalleries::galleryImage),
                            onImageClick = { index -> openViewer?.invoke(block.blockID, index) },
                        )
                    }
                    is SessionChatTimelineBlock.ToolCard ->
                        OpenCodeToolCallCard(
                            status = block.status.toToolCallCardStatus(interrupted = block.isInterrupted),
                            title = block.title.resolve(),
                            subtitle = block.subtitle?.resolve(),
                            additions = block.additions,
                            deletions = block.deletions,
                            errorText = block.errorText?.resolve(),
                            noteText = block.noteText?.resolve(),
                            onClick = toolCardAction(block),
                        )
                    is SessionChatTimelineBlock.ToolGroup ->
                        OpenCodeToolCallCard(
                            status = block.status.toToolCallCardStatus(),
                            title = block.title.resolve(),
                            subtitle = block.subtitle?.resolve(),
                            errorText = block.errorText?.resolve(),
                            onClick = {
                                onToolGroupTap(
                                    SessionChatToolGroupTarget(
                                        blockID = block.blockID,
                                        title = block.title,
                                        subtitle = block.subtitle,
                                        members = block.members,
                                        messageId = message.id,
                                    ),
                                )
                            },
                        )
                    is SessionChatTimelineBlock.ChildSessionRow ->
                        SessionChatChildSessionRow(
                            agentName = block.agentName,
                            isBackground = block.isBackground,
                            secondLine = block.secondLine,
                            timeStartEpochMs = block.timeStartEpochMs,
                            onClick =
                                block.childSessionId?.let { childSessionId ->
                                    {
                                        onChildSessionTap(childSessionId, block.agentName)
                                    }
                                },
                        )
                    is SessionChatTimelineBlock.Reasoning -> {
                        val durationLabel = SessionChatTimelineBlocks.thoughtDurationLabel(block.durationMs, rememberUiTextLookup())
                        OpenCodeReasoningRow(
                            state = OpenCodeChatActivityState.Expanded,
                            durationLabel = durationLabel,
                            onClick =
                                block.text.takeIf { it.isNotBlank() }?.let { body ->
                                    {
                                        onToolDetailTap(
                                            thoughtDetailTarget(body, durationLabel),
                                        )
                                    }
                                },
                        )
                    }
                    is SessionChatTimelineBlock.StopNote ->
                        OpenCodeMessageNote(
                            variant =
                                when (block.reason) {
                                    MessageStopReason.Length -> OpenCodeMessageNoteVariant.Truncated
                                    MessageStopReason.Interrupted -> OpenCodeMessageNoteVariant.Interrupted
                                },
                        )
                    is SessionChatTimelineBlock.Notice -> TimelineNoticeBlock(block)
                    is SessionChatTimelineBlock.GoalStatus -> Unit
                    is SessionChatTimelineBlock.FailureLine -> {
                        if (!LocalHideLiveRetryFailures.current || !block.coveredByLiveRetry) {
                            FailureLineBlock(
                                block = block,
                                onToolDetailTap = onToolDetailTap,
                            )
                        }
                    }
                    is SessionChatTimelineBlock.StepRail ->
                        StepRailBlock(
                            block = block,
                            unfolded = block.blockID in unfoldedStepRails,
                            debouncedStepIds = debouncedStepIds,
                            onToggleFold = { onToggleStepRailFold(block.blockID) },
                            stepAction = ::stepAction,
                        )
                    is SessionChatTimelineBlock.ActivityCard ->
                        when (block.style) {
                            SessionChatActivityCardStyle.Card ->
                                ActivityCardBlock(
                                    block = block,
                                    children = activityCardChildren,
                                    footer = activityCardFooters[block.blockID],
                                    onOpen = { onOpenActivityCard(block.blockID) },
                                    stepAction = ::stepAction,
                                )
                            SessionChatActivityCardStyle.Minimal ->
                                MinimalLineBlock(
                                    block = block,
                                    children = activityCardChildren,
                                    footer = activityCardFooters[block.blockID],
                                    onOpen = { onOpenActivityCard(block.blockID) },
                                    stepAction = ::stepAction,
                                )
                        }
                }
            }
        }
    }
}

/**
 * Step rail timeline (#779): folds the rail at render time and maps steps onto
 * [OpenCodeStepRail]. [stepAction] is the standard timeline's tap target for
 * the step's tool card (child session, changes review, detail sheet).
 */
@Composable
private fun StepRailBlock(
    block: SessionChatTimelineBlock.StepRail,
    unfolded: Boolean,
    debouncedStepIds: Set<String>,
    onToggleFold: () -> Unit,
    stepAction: (SessionChatStep) -> (() -> Unit)?,
) {
    // Steps seen in flight for under 300 ms are not drawn yet; Thinking stays until a drawn step runs.
    val visible = remember(block.steps, debouncedStepIds) { SessionChatStepRail.visibleSteps(block.steps, debouncedStepIds) }
    val entries = remember(visible, unfolded) { SessionChatStepRail.entries(visible, unfolded) }
    val actions = entries.mapNotNull { (it as? SessionChatStepRail.Entry.Step)?.step }.associate { it.id to stepAction(it) }
    val items = entries.map { entry -> entry.toStepRailItem(tappable = { id -> actions[id] != null }) }
    OpenCodeStepRail(
        steps = items,
        isLive = block.isLive,
        thinking = block.isLive && visible.none { it.status.isInFlight },
        onStepTap = { id -> actions[id]?.invoke() },
        onFoldTap = onToggleFold,
        onChildSessionTap = { id -> actions[id]?.invoke() },
    )
}

@Composable
private fun SessionChatStepRail.Entry.toStepRailItem(tappable: (String) -> Boolean): OpenCodeStepRailItem =
    when (this) {
        is SessionChatStepRail.Entry.Fold -> OpenCodeStepRailItem.Fold(count = count, status = status.toStepRailStatus())
        is SessionChatStepRail.Entry.Step ->
            when (step.kind) {
                SessionChatStepKind.ChildSession ->
                    OpenCodeStepRailItem.ChildSession(
                        id = step.id,
                        agent = step.title.resolve(),
                        description = step.childSession?.description,
                        status = step.status.toStepRailStatus(),
                        startedAtMs = step.startedAtMs,
                        endedAtMs = step.endedAtMs,
                        detail = step.detail?.resolve(),
                        tappable = tappable(step.id),
                    )
                SessionChatStepKind.Tool, SessionChatStepKind.Thought ->
                    OpenCodeStepRailItem.Step(
                        id = step.id,
                        title = step.title.resolve(),
                        detail = step.detail?.resolve(),
                        status = step.status.toStepRailStatus(),
                        additions = step.additions,
                        deletions = step.deletions,
                        startedAtMs = step.startedAtMs,
                        endedAtMs = step.endedAtMs,
                        isBranch = step.isBranch,
                        interrupted = step.isInterrupted,
                        tappable = tappable(step.id),
                    )
            }
    }

private fun SessionChatStepStatus.toStepRailStatus(): OpenCodeStepRailStatus =
    when (this) {
        SessionChatStepStatus.Pending -> OpenCodeStepRailStatus.Pending
        SessionChatStepStatus.Running -> OpenCodeStepRailStatus.Running
        SessionChatStepStatus.Completed -> OpenCodeStepRailStatus.Completed
        SessionChatStepStatus.Failed -> OpenCodeStepRailStatus.Failed
    }

/**
 * What a tool card or step tap opens in the standard timeline: the child
 * session, the owning turn's Changes, or the detail sheet. [messageId] owns
 * the tool.
 */
private class ToolTapTargets(
    val messageId: String,
    val supportsSessionMessageDiff: Boolean,
    val onChildSessionTap: (sessionId: String, sessionTitle: String) -> Unit,
    val onChangesReviewTap: (assistantMessageId: String, initialFilePath: String?) -> Unit,
    val onToolDetailTap: (SessionChatToolDetailTarget) -> Unit,
    val toolDetails: SessionChatToolDetailResolver,
    val text: UiTextLookup,
) {
    fun toolCardAction(block: SessionChatTimelineBlock.ToolCard): (() -> Unit)? =
        when {
            block.childSessionId != null -> {
                {
                    onChildSessionTap(block.childSessionId, block.childSessionTitle)
                }
            }
            block.opensChangesReview && supportsSessionMessageDiff -> {
                {
                    onChangesReviewTap(messageId, block.changesInitialFilePath)
                }
            }
            // Built on tap from the tool part, not carried by the card (#1033).
            SessionChatToolDetails.opensDetail(block) -> {
                { toolDetails.detail(block)?.let(onToolDetailTap) }
            }
            else -> null
        }

    // A rail or activity card step opens what the standard timeline opens for its tool card.
    fun stepAction(step: SessionChatStep): (() -> Unit)? {
        val card = step.card
        return when {
            card != null -> toolCardAction(card)
            stepOpensDetail(step, supportsSessionMessageDiff) -> {
                { sessionChatStepDetail(step, supportsSessionMessageDiff, toolDetails, text)?.let(onToolDetailTap) }
            }
            else -> null
        }
    }
}

internal fun thoughtDetailTarget(
    text: String,
    durationLabel: String?,
): SessionChatToolDetailTarget {
    val presentation = ToolResultInspector.thought(text, durationLabel)
    return SessionChatToolDetailTarget(
        title = presentation?.title ?: UiText.resource(R.string.tool_title_thought),
        body = text,
        presentation = presentation,
    )
}

private fun stepThoughtDuration(
    step: SessionChatStep,
    text: UiTextLookup,
): String? {
    val start = step.startedAtMs
    val end = step.endedAtMs
    if (start == null || end == null || end < start) return null
    return SessionChatTimelineBlocks.thoughtDurationLabel(end - start, text)
}

/** A child session card's title is its agent name, which is server content. */
internal val SessionChatTimelineBlock.ToolCard.childSessionTitle: String
    get() = (title as? UiText.Verbatim)?.value.orEmpty()

/**
 * The detail a step's tap shows (a thought, or tool output, failure or answer
 * text), or null when the tap navigates instead (a child session, Changes) or
 * there is nothing to show. The activity sheet shows it in place (#779).
 */
internal fun sessionChatStepDetail(
    step: SessionChatStep,
    supportsSessionMessageDiff: Boolean,
    toolDetails: SessionChatToolDetailResolver,
    text: UiTextLookup,
): SessionChatToolDetailTarget? {
    if (!stepOpensDetail(step, supportsSessionMessageDiff)) return null
    val card = step.card
    val thoughtText = step.thoughtText
    return when {
        card != null -> toolDetails.detail(card)
        thoughtText != null -> thoughtDetailTarget(thoughtText, stepThoughtDuration(step, text))
        else -> null
    }
}

/**
 * Whether [sessionChatStepDetail] has a detail to show, checked without building it: a step's
 * card opens one only when its tool part is still there when the detail is built.
 */
internal fun stepOpensDetail(
    step: SessionChatStep,
    supportsSessionMessageDiff: Boolean,
): Boolean {
    val card = step.card
    return when {
        card != null ->
            card.childSessionId == null &&
                !(card.opensChangesReview && supportsSessionMessageDiff) &&
                SessionChatToolDetails.opensDetail(card)
        else -> step.thoughtText != null
    }
}

/**
 * Activity card timeline (#779): maps a card onto [OpenCodeActivityCard].
 * Agent rows (running children live, every child settled) open their child
 * session through [stepAction]; the footer band, and the settled line, open
 * the activity sheet ([onOpen]).
 */
@Composable
private fun ActivityCardBlock(
    block: SessionChatTimelineBlock.ActivityCard,
    children: Map<String, SessionChatChildActivity>,
    footer: SessionChatActivityFooter?,
    onOpen: () -> Unit,
    stepAction: (SessionChatStep) -> (() -> Unit)?,
) {
    val actions = block.steps.filter { it.kind == SessionChatStepKind.ChildSession }.associate { it.id to stepAction(it) }
    if (block.isLive) {
        val live = remember(block.steps, children) { SessionChatActivityCard.live(block, children) }
        OpenCodeActivityCard(
            state = OpenCodeActivityCardState.Live(elapsedStartMs = live.startedAtMs),
            summary = live.summary.resolve(),
            agents =
                live.agents.map {
                    OpenCodeActivityAgentRow(
                        id = it.id,
                        agentName = it.agentName,
                        action = it.action.resolve(),
                        startedAtMs = it.startedAtMs,
                    )
                },
            // The Screen Model's footer hold decides what the band shows; the raw value is a fallback.
            current =
                when (footer) {
                    is SessionChatActivityFooter.Tool ->
                        OpenCodeActivityCurrentRow(
                            icon = footer.family.toActivityIcon(),
                            title = footer.title.resolve(),
                            extraRunning = footer.extraRunning,
                            startedAtMs = footer.startedAtMs,
                            running = footer.running,
                            stepId = footer.stepId,
                        )
                    is SessionChatActivityFooter.Idle -> null
                    null ->
                        live.current?.let {
                            OpenCodeActivityCurrentRow(
                                icon = it.family.toActivityIcon(),
                                title = it.title.resolve(),
                                extraRunning = it.extraRunning,
                                startedAtMs = it.startedAtMs,
                                stepId = it.stepId,
                            )
                        }
                },
            idleText =
                when (footer) {
                    is SessionChatActivityFooter.Idle -> footer.text.resolve()
                    is SessionChatActivityFooter.Tool -> null
                    null -> live.idleText?.resolve()
                },
            onAgentTap = { id -> actions[id]?.invoke() },
            onOpen = onOpen,
        )
    } else {
        val settled = remember(block.steps) { SessionChatActivityCard.settled(block) }
        OpenCodeActivityCard(
            state =
                OpenCodeActivityCardState.Settled(
                    worstStatus =
                        if (settled.worstStatus == SessionChatStepStatus.Failed) {
                            OpenCodeActivityStatus.Failed
                        } else {
                            OpenCodeActivityStatus.Completed
                        },
                    stepCount = settled.stepCount,
                ),
            summary = settled.namesText.resolve(),
            agents =
                settled.agents.map {
                    OpenCodeActivityAgentRow(id = it.id, agentName = it.agentName, action = it.action.resolve(), startedAtMs = null)
                },
            current = null,
            idleText = null,
            onAgentTap = { id -> actions[id]?.invoke() },
            onOpen = onOpen,
        )
    }
}

/**
 * Minimal (#1403): the run's line opens the same activity sheet; a running child session's line
 * opens that session, or the sheet until its session is known.
 */
@Composable
private fun MinimalLineBlock(
    block: SessionChatTimelineBlock.ActivityCard,
    children: Map<String, SessionChatChildActivity>,
    footer: SessionChatActivityFooter?,
    onOpen: () -> Unit,
    stepAction: (SessionChatStep) -> (() -> Unit)?,
) {
    val line = remember(block, children, footer) { SessionChatMinimalLine.of(block, children, footer) }
    OpenCodeActivityLineStack {
        // One composable for both states, so the line stays put when the run settles.
        line.run?.let { run -> OpenCodeActivityLine(text = run.text.resolve(), state = run.state, onTap = onOpen) }
        line.children.forEach { child ->
            key(child.id) {
                val openChild = block.steps.firstOrNull { it.id == child.id }?.let(stepAction)
                OpenCodeActivityLine(
                    text = child.text.resolve(),
                    state = OpenCodeActivityLineState.Running(child.startedAtMs),
                    destination =
                        if (openChild == null) {
                            OpenCodeActivityLineDestination.Activity
                        } else {
                            OpenCodeActivityLineDestination.ChildSession
                        },
                    onTap = openChild ?: onOpen,
                )
            }
        }
    }
}

/**
 * The live activity sheet (#779) for the card the screen model presents. Its
 * content is resolved from the current timeline every frame, so it grows in
 * place while open and closes once the card is gone. A step with a detail
 * shows it in the same sheet, with a back arrow to the list; a step that
 * navigates (child session, Changes) closes the sheet first, then opens what
 * the standard timeline opens.
 */
@Composable
private fun ActivityCardSheet(props: SessionChatTimelineViewProps) {
    val blockId = props.presentedActivityCard
    val resolved =
        remember(props.messages, blockId, props.activityCardChildren) {
            blockId?.let { SessionChatActivityCard.sheet(props.messages, it, props.activityCardChildren) }
        }
    // The exit motion keeps showing the last content instead of an empty `Used 0` sheet.
    val lastContent = remember { mutableStateOf<SessionChatActivitySheetContent?>(null) }
    if (resolved != null) lastContent.value = resolved
    val visible = resolved != null
    val content = resolved ?: lastContent.value
    val toolDetails = LocalSessionChatToolDetailResolver.current
    val text = rememberUiTextLookup()
    val taps =
        content?.let {
            ToolTapTargets(
                messageId = it.messageId,
                supportsSessionMessageDiff = props.supportsSessionMessageDiff,
                onChildSessionTap = props.onChildSessionTap,
                onChangesReviewTap = props.onChangesReviewTap,
                onToolDetailTap = props.onToolDetailTap,
                toolDetails = toolDetails,
                text = text,
            )
        }
    val stepsById = content?.let { sheet -> (sheet.steps + sheet.agents.map { it.step }).associateBy { it.id } }.orEmpty()

    fun opensDetail(step: SessionChatStep): Boolean =
        step.kind != SessionChatStepKind.ChildSession && stepOpensDetail(step, props.supportsSessionMessageDiff)

    fun tap(id: String) {
        val step = stepsById[id] ?: return
        if (opensDetail(step)) {
            props.onOpenActivityCardStep(id)
            return
        }
        val action = taps?.stepAction(step) ?: return
        props.onDismissActivityCard()
        action()
    }
    // Resolved live too: a running tool's output grows while its detail shows.
    val detailStepId = props.activityCardDetailStepId
    val detailStep = detailStepId?.let(stepsById::get)?.takeIf(::opensDetail)
    // Built from the tool part only for the open step, again when the timeline changes.
    val detailTarget =
        remember(detailStep, props.messages, toolDetails, text) {
            detailStep?.let { sessionChatStepDetail(it, props.supportsSessionMessageDiff, toolDetails, text) }
        }
    val detail = detailTarget?.let { target -> detailStepId?.let { OpenCodeActivitySheetDetail(stepId = it, title = target.title.resolve()) } }
    OpenCodeActivitySheet(
        visible = visible,
        live = content?.isLive == true,
        stepCount = content?.stepCount ?: 0,
        startedAtMs = content?.startedAtMs,
        agents =
            content?.agents.orEmpty().map { agent ->
                OpenCodeActivitySheetAgent(
                    id = agent.step.id,
                    agentName = agent.agentName,
                    description = agent.description,
                    caption = agent.caption?.resolve(),
                    status = agent.step.toActivityStatus(),
                    startedAtMs = agent.step.startedAtMs,
                    recent =
                        agent.recent.map { sub ->
                            OpenCodeActivitySheetSubStep(id = sub.id, title = sub.title.resolve(), status = sub.toActivityStatus())
                        },
                    tappable = taps?.stepAction(agent.step) != null,
                )
            },
        steps =
            content?.steps.orEmpty().map { step ->
                OpenCodeActivitySheetStep(
                    id = step.id,
                    icon = step.family.toActivityIcon(),
                    title = step.title.resolve(),
                    detail = SessionChatActivityCard.sheetDetail(step)?.resolve(),
                    status = step.toActivityStatus(),
                    additions = step.additions,
                    deletions = step.deletions,
                    startedAtMs = step.startedAtMs,
                    tappable = taps?.stepAction(step) != null,
                )
            },
        onAgentTap = ::tap,
        onStepTap = ::tap,
        onDismissRequest = props.onDismissActivityCard,
        detail = detail,
        onDetailBack = props.onCloseActivityCardStep,
        detailContent = { detailTarget?.let { SessionChatToolDetailBody(it) } },
    )
}

private fun SessionChatStepFamily?.toActivityIcon(): OpenCodeActivityIcon =
    when (this) {
        SessionChatStepFamily.Read -> OpenCodeActivityIcon.Read
        SessionChatStepFamily.Search -> OpenCodeActivityIcon.Search
        SessionChatStepFamily.Fetch -> OpenCodeActivityIcon.Fetch
        SessionChatStepFamily.Edit -> OpenCodeActivityIcon.Edit
        SessionChatStepFamily.Skill -> OpenCodeActivityIcon.Skill
        SessionChatStepFamily.Thought -> OpenCodeActivityIcon.Thought
        SessionChatStepFamily.Agent -> OpenCodeActivityIcon.Agent
        SessionChatStepFamily.Command, null -> OpenCodeActivityIcon.Command
    }

private fun SessionChatStep.toActivityStatus(): OpenCodeActivityStatus =
    when (status) {
        SessionChatStepStatus.Pending -> OpenCodeActivityStatus.Pending
        SessionChatStepStatus.Running -> OpenCodeActivityStatus.Running
        SessionChatStepStatus.Completed -> OpenCodeActivityStatus.Completed
        SessionChatStepStatus.Failed -> if (isInterrupted) OpenCodeActivityStatus.Interrupted else OpenCodeActivityStatus.Failed
    }

/** A v2 timeline notice row; tapping a row with a value expands it in place. */
@Composable
private fun TimelineNoticeBlock(block: SessionChatTimelineBlock.Notice) {
    val line = SessionChatNoticeCopy.line(block.notice, LocalNoticeModelNames.current)
    var expanded by rememberSaveable(block.blockID) { mutableStateOf(false) }
    OpenCodeTimelineNotice(
        label = line.label.resolve(),
        value = line.value?.resolve(),
        variant = if (line.isMove) OpenCodeTimelineNoticeVariant.Move else OpenCodeTimelineNoticeVariant.Change,
        state = if (expanded) OpenCodeTimelineNoticeState.Expanded else OpenCodeTimelineNoticeState.Collapsed,
        onToggle = { expanded = !expanded },
    )
}

@Composable
private fun FailureLineBlock(
    block: SessionChatTimelineBlock.FailureLine,
    onToolDetailTap: (SessionChatToolDetailTarget) -> Unit,
) {
    val target =
        sessionFailureDetailTarget(
            text = block.text,
            providerBody = block.providerBody,
            action = block.action,
            actionLabel = block.actionLabel,
        )
    SessionFailureCaption(
        text = block.text.resolve(),
        isNeutral = block.isNeutral || block.blockID != LocalEndingFailureBlockId.current,
        onOpen = target?.let { detail -> { onToolDetailTap(detail) } },
        retryAtEpochMs = block.retryAtEpochMs.takeIf { block.blockID == LocalRetryCountdownBlockId.current },
        repeatLabel = block.repeat?.let { sessionFailureRepeatLabel(it) },
    )
}

/** "5 times · 15:30 – 15:40"; the count alone when the times are missing or within one minute. */
@Composable
private fun sessionFailureRepeatLabel(repeat: SessionChatFailureRepeat): String {
    val count = pluralStringResource(R.plurals.timeline_failure_repeat_count, repeat.count, repeat.count)
    val first = rememberOpenCodeMessageTime(repeat.firstAtEpochMs)?.time
    val last = rememberOpenCodeMessageTime(repeat.lastAtEpochMs)?.time
    if (first == null || last == null || first == last) return count
    return stringResource(R.string.timeline_failure_repeat_span, count, first, last)
}

@Composable
private fun AssistantMessageBubble(
    text: String,
    renderedMarkdown: MarkdownDocument?,
    isStreaming: Boolean = false,
    onTextTap: ((OpenCodeMessageTapTarget) -> Unit)? = null,
    modifier: Modifier = Modifier,
    presentation: OpenCodeAssistantMessagePresentation = OpenCodeAssistantMessagePresentation.Bubble,
) {
    val shouldDeferMarkdown =
        SessionChatMarkdownPaint.shouldDefer(
            textLength = text.length,
            hasMarkdown = renderedMarkdown != null,
        )
    // If markdown is already prepared when the bubble first appears (hold-ready
    // open / reconfigure with doc), paint immediately. Defer only when a doc
    // arrives later on an already-visible plain bubble.
    var paintMarkdown by remember {
        mutableStateOf(renderedMarkdown != null)
    }
    LaunchedEffect(renderedMarkdown == null, shouldDeferMarkdown) {
        when {
            renderedMarkdown == null -> paintMarkdown = false
            !shouldDeferMarkdown -> paintMarkdown = true
            // Late ≥3k doc: keep current paintMarkdown (false until delay).
        }
    }
    LaunchedEffect(renderedMarkdown, text.length, paintMarkdown) {
        if (renderedMarkdown == null || paintMarkdown) {
            return@LaunchedEffect
        }
        if (!shouldDeferMarkdown) {
            paintMarkdown = true
            return@LaunchedEffect
        }
        yield()
        delay(SessionChatMarkdownPaint.DEFER_MILLISECONDS)
        paintMarkdown = true
    }

    OpenCodeAssistantMessage(
        text = text,
        renderedMarkdown = renderedMarkdown.takeIf { paintMarkdown },
        isStreaming = isStreaming,
        modifier = modifier,
        presentation = presentation,
        onTextTap = onTextTap,
        links =
            sessionChatLinkCards(
                document = renderedMarkdown.takeIf { paintMarkdown },
                enabled = SessionChatDisplayPreferences.linkCards,
                isStreaming = isStreaming,
            ),
    )
}

/**
 * Session Chat–only large-markdown paint deferral for **late** doc arrival
 * (enrich while a plain bubble is already visible). Initial appear with a
 * prepared document paints immediately — including hold-ready opens.
 */
internal object SessionChatMarkdownPaint {
    const val DEFERRED_CHARACTER_THRESHOLD = 3_000
    const val DEFER_MILLISECONDS = 32L

    fun shouldDefer(
        textLength: Int,
        hasMarkdown: Boolean,
    ): Boolean = hasMarkdown && textLength >= DEFERRED_CHARACTER_THRESHOLD
}

private fun ToolStatus.toToolCallCardStatus(interrupted: Boolean = false): OpenCodeToolCallCardStatus =
    when {
        this == ToolStatus.Error && interrupted -> OpenCodeToolCallCardStatus.Interrupted
        else -> toToolCallCardStatusBase()
    }

private fun ToolStatus.toToolCallCardStatusBase(): OpenCodeToolCallCardStatus =
    when (this) {
        ToolStatus.Pending -> OpenCodeToolCallCardStatus.Pending
        ToolStatus.Running -> OpenCodeToolCallCardStatus.Running
        ToolStatus.Completed -> OpenCodeToolCallCardStatus.Completed
        ToolStatus.Error -> OpenCodeToolCallCardStatus.Error
    }

private const val SESSION_CHAT_BOTTOM_ANCHOR_KEY = "session-chat-timeline-bottom"

/** Animation label for tooling; not shown to users. */
private const val PILL_RESERVE_ANIMATION_LABEL = "sessionChatPillReserve"

@Composable
private fun FallbackMessageBubble(
    roleLabel: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(R.string.timeline_fallback_message, roleLabel, text.ifBlank { "…" }),
        modifier =
            modifier
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    OpenCodeMediumShape,
                ).padding(horizontal = 12.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The latest non-null [value], so an exiting animation keeps drawing what it showed. */
@Composable
private fun <T : Any> rememberLastNonNull(
    value: T?,
    initial: T,
): T {
    val held = remember { LastValue(initial) }
    if (value != null) held.value = value
    return held.value
}

private class LastValue<T>(
    var value: T,
)

/**
 * Syncing label the bottom-right Syncing pill shows, lagging [label] by
 * [SessionChatSyncingPillTiming.SHOW_DELAY_MS] and held for
 * [SessionChatSyncingPillTiming.MINIMUM_VISIBLE_MS] once shown.
 */
@Composable
private fun rememberDisplayedSyncingLabel(label: String?): String? {
    var displayed by remember { mutableStateOf<String?>(null) }
    var shownAtMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(label) {
        if (label != null) {
            if (displayed == null) {
                delay(SessionChatSyncingPillTiming.SHOW_DELAY_MS)
                shownAtMs = SystemClock.uptimeMillis()
            }
            displayed = label
        } else if (displayed != null) {
            val shownForMs = SystemClock.uptimeMillis() - shownAtMs
            delay((SessionChatSyncingPillTiming.MINIMUM_VISIBLE_MS - shownForMs).coerceAtLeast(0L))
            displayed = null
        }
    }
    return displayed
}
