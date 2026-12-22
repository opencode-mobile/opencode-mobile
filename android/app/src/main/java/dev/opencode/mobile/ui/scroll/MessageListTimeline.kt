package dev.opencode.mobile.ui.scroll

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ui.components.OpenCodeActionPill
import dev.opencode.mobile.ui.components.OpenCodeActionPillVariant

internal object MessageListTimelineDefaults {
    val bottomAnchorHeight: Dp = 1.dp
    val autoFollowTolerance: Dp = 32.dp
    val revealThresholdMin: Dp = 120.dp
    val revealHideSlack: Dp = 16.dp
    val messageSpacing: Dp = 8.dp
    val scrollToEndPillBottomPadding: Dp = 12.dp

    val contentPadding =
        PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 12.dp,
        )
}

@Stable
internal class MessageListTimelineHandle(
    val listState: LazyListState,
    val showScrollToEnd: Boolean,
    val isPinnedToEnd: Boolean,
    val scrollController: MessageListTimelineScrollController,
    val onLastMessageContentSizeSettled: () -> Unit,
    val autoFollowTolerancePx: Int,
    val bottomAnchorHeightPx: Int,
    val messageCount: Int,
    val userScrollConnection: NestedScrollConnection,
    /** The reader holds a place away from the end: not following it and not scrolling. */
    val isHoldingPlace: () -> Boolean = { false },
)

@Composable
internal fun rememberMessageListTimeline(
    messageCount: Int,
    layoutAffectingRevision: Long,
    autoFollowEnabled: Boolean,
    messageIdsChronological: List<String> = emptyList(),
    structureAffectingRevision: Long = layoutAffectingRevision,
    growBottomRevision: Long = 0L,
    // List keys of rows this device just sent; a new one scrolls to the end from anywhere.
    localSendIds: Set<String> = emptySet(),
    listState: LazyListState = rememberLazyListState(),
    userScroll: MessageListUserScroll? = null,
): MessageListTimelineHandle {
    val density = LocalDensity.current
    val revealThresholdMinPx =
        with(density) { MessageListTimelineDefaults.revealThresholdMin.roundToPx() }
    val hideSlackPx =
        with(density) { MessageListTimelineDefaults.revealHideSlack.roundToPx() }
    val autoFollowTolerancePx =
        with(density) { MessageListTimelineDefaults.autoFollowTolerance.roundToPx() }
    val bottomAnchorHeightPx =
        with(density) { MessageListTimelineDefaults.bottomAnchorHeight.roundToPx() }
    val ownedUserScroll = rememberMessageListUserScroll(listState)
    val resolvedUserScroll = userScroll ?: ownedUserScroll
    // Unarmed restore needs real chronological IDs; gallery / count-only callers skip.
    val resolvedMessageIds =
        messageIdsChronological.takeIf { it.size == messageCount }.orEmpty()

    val isPinnedToEnd by remember(
        listState,
        messageCount,
        autoFollowTolerancePx,
        bottomAnchorHeightPx,
    ) {
        derivedStateOf {
            listState.isPinnedToTimelineEnd(
                messageCount = messageCount,
                tolerancePx = autoFollowTolerancePx,
                bottomAnchorHeightPx = bottomAnchorHeightPx,
            )
        }
    }
    val autoFollowState =
        remember { MessageListAutoFollowState(initialMessageCount = messageCount) }
    val scrollController =
        rememberMessageListTimelineScrollController(
            listState = listState,
            autoFollowState = autoFollowState,
        )
    val isSettlingToEnd =
        scrollController.isProgrammaticScrolling ||
            (
                autoFollowState.shouldEnsureLayoutEnd(autoFollowEnabled = autoFollowEnabled) &&
                    !isPinnedToEnd
            )
    val showScrollToEnd =
        rememberMessageListScrollToEndVisibility(
            listState = listState,
            messageCount = messageCount,
            revealThresholdMinPx = revealThresholdMinPx,
            hideSlackPx = hideSlackPx,
            isProgrammaticScrolling = scrollController.isProgrammaticScrolling,
            isSettlingToEnd = isSettlingToEnd,
        )
    val onLastMessageContentSizeSettled =
        rememberMessageListLastMessageContentSizeSettled(
            autoFollowEnabled = autoFollowEnabled,
            messageCount = messageCount,
            autoFollowTolerancePx = autoFollowTolerancePx,
            bottomAnchorHeightPx = bottomAnchorHeightPx,
            autoFollowState = autoFollowState,
            scrollController = scrollController,
        )

    val currentMessageCount by rememberUpdatedState(messageCount)
    val currentAutoFollowEnabled by rememberUpdatedState(autoFollowEnabled)
    val isHoldingPlace =
        remember(listState, autoFollowState, scrollController, autoFollowTolerancePx, bottomAnchorHeightPx) {
            {
                val count = currentMessageCount
                count > 0 &&
                    !listState.isScrollInProgress &&
                    !scrollController.isProgrammaticScrolling &&
                    !autoFollowState.shouldEnsureLayoutEnd(autoFollowEnabled = currentAutoFollowEnabled) &&
                    !listState.isPinnedToTimelineEnd(
                        messageCount = count,
                        tolerancePx = autoFollowTolerancePx,
                        bottomAnchorHeightPx = bottomAnchorHeightPx,
                    )
            }
        }

    MessageListInitialEndSnapEffect(
        listState = listState,
        messageCount = messageCount,
        autoFollowEnabled = autoFollowEnabled,
        autoFollowTolerancePx = autoFollowTolerancePx,
        bottomAnchorHeightPx = bottomAnchorHeightPx,
        scrollController = scrollController,
    )

    MessageListAutoFollowArmingEffect(
        listState = listState,
        messageCount = messageCount,
        autoFollowEnabled = autoFollowEnabled,
        autoFollowTolerancePx = autoFollowTolerancePx,
        bottomAnchorHeightPx = bottomAnchorHeightPx,
        isPinnedToEnd = isPinnedToEnd,
        autoFollowState = autoFollowState,
        scrollController = scrollController,
    )

    MessageListViewportResizeFollowEffect(
        listState = listState,
        autoFollowEnabled = autoFollowEnabled,
        autoFollowState = autoFollowState,
        onFollowLayoutChange = {
            followMessageListLayoutChangeIfNeeded(
                listState = listState,
                messageCount = messageCount,
                autoFollowEnabled = autoFollowEnabled,
                autoFollowTolerancePx = autoFollowTolerancePx,
                bottomAnchorHeightPx = bottomAnchorHeightPx,
                autoFollowState = autoFollowState,
                scrollController = scrollController,
            )
        },
    )

    // Armed: declared-ID structure follow → await layout → exact end.
    // Decorate-only (code colors / slash collapse) uses layoutAffectingRevision for
    // unarmed restore only — not armed re-scroll.
    MessageListAutoFollowLayoutAffectingEffect(
        layoutAffectingRevision = structureAffectingRevision,
        messageCount = messageCount,
        autoFollowEnabled = autoFollowEnabled,
        listState = listState,
        autoFollowTolerancePx = autoFollowTolerancePx,
        bottomAnchorHeightPx = bottomAnchorHeightPx,
        autoFollowState = autoFollowState,
        scrollController = scrollController,
    )

    // Armed only: streaming bottom growth without layoutAffecting (no unarmed restore).
    MessageListAutoFollowGrowBottomEffect(
        growBottomRevision = growBottomRevision,
        messageCount = messageCount,
        autoFollowEnabled = autoFollowEnabled,
        listState = listState,
        autoFollowTolerancePx = autoFollowTolerancePx,
        bottomAnchorHeightPx = bottomAnchorHeightPx,
        autoFollowState = autoFollowState,
        scrollController = scrollController,
    )

    // Unarmed: capture visible anchor ID+offset → restore after layout settles.
    MessageListUnarmedVisibleAnchorEffect(
        layoutAffectingRevision = layoutAffectingRevision,
        messageIdsChronological = resolvedMessageIds,
        autoFollowEnabled = autoFollowEnabled,
        listState = listState,
        autoFollowTolerancePx = autoFollowTolerancePx,
        bottomAnchorHeightPx = bottomAnchorHeightPx,
        autoFollowState = autoFollowState,
    )

    MessageListAutoFollowAppendEffect(
        messageCount = messageCount,
        newestMessageId = resolvedMessageIds.lastOrNull(),
        localSendIds = localSendIds,
        autoFollowEnabled = autoFollowEnabled,
        autoFollowTolerancePx = autoFollowTolerancePx,
        bottomAnchorHeightPx = bottomAnchorHeightPx,
        autoFollowState = autoFollowState,
        scrollController = scrollController,
    )

    return MessageListTimelineHandle(
        listState = listState,
        showScrollToEnd = showScrollToEnd,
        isPinnedToEnd = isPinnedToEnd,
        scrollController = scrollController,
        onLastMessageContentSizeSettled = onLastMessageContentSizeSettled,
        autoFollowTolerancePx = autoFollowTolerancePx,
        bottomAnchorHeightPx = bottomAnchorHeightPx,
        messageCount = messageCount,
        userScrollConnection = resolvedUserScroll.connection,
        isHoldingPlace = isHoldingPlace,
    )
}

@Composable
internal fun <T> MessageListReversedTimelineColumn(
    timeline: MessageListTimelineHandle,
    items: List<T>,
    bottomAnchorKey: String,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = MessageListTimelineDefaults.contentPadding,
    key: (T) -> Any,
    workingIndicatorKey: String? = null,
    workingIndicatorContent: (@Composable () -> Unit)? = null,
    statusIndicatorKey: String? = null,
    statusIndicatorCollapsed: Boolean = false,
    statusIndicatorContent: (@Composable () -> Unit)? = null,
    itemContent:
        @Composable (
            item: T,
            isNewestMessage: Boolean,
            onContentSizeSettled: (() -> Unit)?,
        ) -> Unit,
) {
    val bottomAnchorHeight = MessageListTimelineDefaults.bottomAnchorHeight
    val indicatorKey =
        when {
            statusIndicatorKey != null && statusIndicatorContent != null -> statusIndicatorKey
            workingIndicatorKey != null && workingIndicatorContent != null -> workingIndicatorKey
            else -> null
        }
    // Oldest first, the turn indicator last: it sits below the newest message.
    val rowKeys = remember(items, indicatorKey) { items.map(key) + listOfNotNull(indicatorKey) }
    val arrivals = rememberMessageListArrivals(keys = rowKeys, following = timeline.isPinnedToEnd)
    val growthHoldScope = rememberCoroutineScope()
    val growthHold = remember(timeline.listState) { MessageListGrowthHoldTracker(growthHoldScope) }

    LazyColumn(
        state = timeline.listState,
        modifier =
            modifier
                .nestedScroll(timeline.userScrollConnection)
                .messageListGrowthHold(growthHold, timeline.listState, timeline.isHoldingPlace),
        reverseLayout = true,
        contentPadding = contentPadding,
    ) {
        item(key = bottomAnchorKey) {
            Spacer(modifier = Modifier.height(bottomAnchorHeight))
        }
        if (statusIndicatorKey != null && statusIndicatorContent != null) {
            item(key = statusIndicatorKey) {
                val arriving = rememberMessageListRowArriving(arrivals, statusIndicatorKey)
                Box(messageListRowMotion(arriving = arriving)) {
                    statusIndicatorContent()
                }
            }
        } else if (workingIndicatorKey != null && workingIndicatorContent != null) {
            item(key = workingIndicatorKey) {
                val arriving = rememberMessageListRowArriving(arrivals, workingIndicatorKey)
                Box(messageListRowMotion(arriving = arriving)) {
                    workingIndicatorContent()
                }
            }
        }
        itemsIndexed(
            items = items.asReversed(),
            key = { _, item -> key(item) },
        ) { reversedIndex, item ->
            val statusTakesSpace =
                statusIndicatorKey != null &&
                    statusIndicatorContent != null &&
                    !statusIndicatorCollapsed
            val isNewestMessage =
                reversedIndex == 0 &&
                    !statusTakesSpace &&
                    workingIndicatorContent == null
            val itemKey = key(item)
            val arriving = rememberMessageListRowArriving(arrivals, itemKey)
            Box(messageListRowMotion(arriving = arriving)) {
                itemContent(
                    item,
                    isNewestMessage,
                    if (isNewestMessage) timeline.onLastMessageContentSizeSettled else null,
                )
            }
        }
    }
}

internal fun Modifier.messageListTimelineItemSpacing(isNewestMessage: Boolean): Modifier =
    padding(bottom = if (isNewestMessage) 0.dp else MessageListTimelineDefaults.messageSpacing)

@Composable
internal fun MessageListScrollToEndOverlay(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    applyBottomPadding: Boolean = true,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier =
            modifier.padding(
                bottom =
                    if (applyBottomPadding) {
                        MessageListTimelineDefaults.scrollToEndPillBottomPadding
                    } else {
                        0.dp
                    },
            ),
    ) {
        OpenCodeActionPill(
            variant = OpenCodeActionPillVariant.ScrollToEnd,
            onClick = onClick,
        )
    }
}
