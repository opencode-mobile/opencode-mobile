package dev.opencode.designsystem.components.data

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.animationsAreOff
import dev.opencode.designsystem.components.layout.LocalDSCovered
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.leastForAnything
import dev.opencode.designsystem.draw.missing
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.draw.settle
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSMotion
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.launch

enum class DSChatThreadStart { bottom, top }

/** One thing in a [DSChatThread]. Its [key] is its own in the thread and stays the same when others are added. */
sealed interface DSChatThreadItem {
    val key: String

    /**
     * A `DSChatMessage`, drawn by [message] with the group it is told. The thread groups messages of the same [kind] and [sender]
     * with no more than five minutes between them, when they have a time: [at], in milliseconds. A [group] given here stands.
     * [announcement] is what a screen reader says when the message has come; give it once the message is whole.
     */
    class Message(
        override val key: String,
        val kind: DSChatMessageKind,
        val sender: String? = null,
        val at: Long? = null,
        val group: DSChatMessageGroup? = null,
        val announcement: String? = null,
        val message: @Composable (DSChatMessageGroup) -> Unit,
    ) : DSChatThreadItem

    /** The line before the messages of a day, in words such as "Today". */
    class Date(
        override val key: String,
        val date: String,
    ) : DSChatThreadItem

    /** Anything else, over the full width. */
    class Content(
        override val key: String,
        val content: @Composable () -> Unit,
    ) : DSChatThreadItem
}

/**
 * Which of these a thread keeps its place by, when [visible] are the keys of the rows that show. It is not a date: that stays at the top
 * of its day when earlier messages of the day come in under it.
 */
internal fun List<DSChatThreadItem>.heldRow(visible: List<Any>): Int? {
    val rows = withIndex().filter { it.value !is DSChatThreadItem.Date }.associate { it.value.key as Any to it.index }
    return visible.firstNotNullOfOrNull { rows[it] }
}

/** The button that asks for earlier messages. */
class DSChatThreadEarlier(
    val label: String,
    val onClick: () -> Unit,
)

/**
 * The messages of a conversation, the oldest first, with the days between them.
 *
 * With [start] `bottom` it is a page of its own and takes all the height it is given: it opens at its end and stays there while new words
 * come, unless the person has scrolled up. A round button called [newLabel] then leads back to what is new; [newBelow] says so
 * where only the words of the last message have changed. With `top` it is as tall as its messages, and the page round it scrolls.
 *
 * [opensAt] is the key of the item to open at in place of the end, such as the first that nobody has read yet.
 *
 * [earlier] asks for the messages before these, and gives way to a spinner while [loadingEarlier]. A screen reader hears a list called
 * [accessibilityLabel]. The field to write in is not a part of it.
 */
@Composable
fun DSChatThread(
    items: List<DSChatThreadItem>,
    newLabel: String,
    modifier: Modifier = Modifier,
    start: DSChatThreadStart = DSChatThreadStart.bottom,
    earlier: DSChatThreadEarlier? = null,
    loadingEarlier: Boolean = false,
    newBelow: Boolean = false,
    opensAt: String? = null,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("chatThread")
    val groups = remember(items) { chatGroups(items) }
    val gap = style.space("gap")
    val groupGap = style.space("groupGap")
    val hasHead = earlier != null || loadingEarlier
    val label = accessibilityLabel?.let { Modifier.semantics { contentDescription = it } } ?: Modifier
    val item: @Composable (Int) -> Unit = { index ->
        val above =
            when {
                index == 0 -> if (hasHead) gap else 0.dp
                joins(groups, index) -> groupGap
                else -> gap
            }
        Box(Modifier.fillMaxWidth().padding(top = above)) { ThreadItem(items[index], groups[index]) }
    }
    val head: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (loadingEarlier) {
                DSSpinner()
            } else if (earlier != null) {
                DSButton(earlier.label, earlier.onClick, emphasis = DSButtonEmphasis.tertiary, size = DSButtonSize.compact)
            }
        }
    }
    if (start == DSChatThreadStart.top) {
        Column(modifier.fillMaxWidth().then(label).semantics { collectionInfo = CollectionInfo(items.size, 1) }) {
            if (hasHead) head()
            items.indices.forEach { item(it) }
            Announcer(items)
        }
        return
    }
    val opening = items.indexOfFirst { it.key == opensAt }
    val first = if (opening >= 0) opening else (items.size - 1).coerceAtLeast(0)
    val list = rememberLazyListState(first + if (hasHead) 1 else 0, if (opening >= 0) 0 else PAST_THE_END)
    val place = remember(list) { ThreadPlace(list, startsAway = opening >= 0) }
    place.Follow(items, hasHead)
    val covered = LocalDSCovered.current
    val room = DSTheme.space
    // The list cuts what is past its ends, so it reaches further by a focus ring, which shows there only with a keyboard.
    val ring = DSTheme.state.focusOffset + DSTheme.state.focusWidth
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    Box(modifier.fillMaxSize().saysItsWidth(leastForAnything()).semantics { isTraversalGroup = true }) {
        LazyColumn(
            modifier =
                Modifier
                    // A real cut, so that what is past it takes no touch and is not there for a screen reader.
                    .graphicsLayer(clip = !keyboard, shape = OpenSides)
                    .outset(vertical = ring, top = ring)
                    .fillMaxSize()
                    .onPlaced { place.coordinates = it }
                    .then(label),
            state = list,
            contentPadding = PaddingValues(vertical = ring),
            // A few messages stand at the bottom.
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (hasHead) item(HEAD) { Box(ThreadInViewElement(place)) { head() } }
            items(items.size, key = { items[it].key }) { index -> Box(ThreadInViewElement(place)) { item(index) } }
            // Clear of what floats over a page that fills its scaffold.
            item(END) { Spacer(Modifier.layout { _, _ -> layout(0, covered()) {} }) }
        }
        Announcer(items)
        if (place.isAway && (newBelow || place.hasNew(items))) {
            val scope = rememberCoroutineScope()
            val motion = DSTheme.motion
            val still = animationsAreOff()
            DSFloatingActionButton(
                glyph = DSGlyph.arrowDown,
                labelContent = newLabel,
                onClick = { scope.launch { place.toEnd(motion, still) } },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .layout { measurable, constraints ->
                            val button = measurable.measure(constraints)
                            val below = covered() + room.sm.roundToPx()
                            layout(button.width, button.height + below) { button.place(0, 0) }
                        },
                size = DSFloatingActionButtonSize.small,
            )
        }
    }
}

@Composable
private fun ThreadItem(
    item: DSChatThreadItem,
    group: DSChatMessageGroup?,
) = when (item) {
    is DSChatThreadItem.Message -> item.message(group ?: DSChatMessageGroup.single)
    is DSChatThreadItem.Date -> DateLine(item.date)
    is DSChatThreadItem.Content -> item.content()
}

@Composable
private fun DateLine(date: String) {
    val style = DSTheme.component("chatThread")
    val space = DSTheme.space
    val words: @Composable (Modifier) -> Unit = {
        DSLabel(date, style.text("dateText"), it.semantics { heading() }, color = DSTheme.colors.textMuted, align = TextAlign.Center)
    }
    when (style.option("dateLine")) {
        "rule" ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(space.md), Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { DSDivider() }
                words(Modifier)
                Box(Modifier.weight(1f)) { DSDivider() }
            }
        "pill" ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DSContainer(dsFill("sunken"), dsShape(DSTheme.shape.full)) {
                    words(Modifier.padding(horizontal = space.md, vertical = space.xs))
                }
            }
        else -> words(Modifier.fillMaxWidth())
    }
}

/** Says a message that has come since the thread was opened, once it is whole. */
@Composable
private fun Announcer(items: List<DSChatThreadItem>) {
    val whole = items.filterIsInstance<DSChatThreadItem.Message>().lastOrNull { it.announcement != null }
    val first = remember { whole?.key }
    var said by remember { mutableStateOf("") }
    LaunchedEffect(whole?.key) { if (whole != null && whole.key != first) said = whole.announcement.orEmpty() }
    if (said.isEmpty()) return
    Spacer(
        Modifier.layout { _, _ -> layout(1, 1) {} }.clearAndSetSemantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = said
        },
    )
}

/**
 * Where each message stands among those of its sender: null for what is no message. A `reply` is always alone, and a [DSChatThreadItem.Message.group]
 * of the caller's own is right.
 */
internal fun chatGroups(items: List<DSChatThreadItem>): List<DSChatMessageGroup?> =
    items.mapIndexed { index, item ->
        if (item !is DSChatThreadItem.Message) return@mapIndexed null
        item.group ?: run {
            val follows = belongTogether(items.getOrNull(index - 1), item)
            val leads = belongTogether(item, items.getOrNull(index + 1))
            when {
                follows && leads -> DSChatMessageGroup.middle
                follows -> DSChatMessageGroup.last
                leads -> DSChatMessageGroup.first
                else -> DSChatMessageGroup.single
            }
        }
    }

private fun belongTogether(
    one: DSChatThreadItem?,
    next: DSChatThreadItem?,
): Boolean {
    if (one !is DSChatThreadItem.Message || next !is DSChatThreadItem.Message) return false
    if (one.kind == DSChatMessageKind.reply || one.kind != next.kind || one.sender != next.sender) return false
    return one.at == null || next.at == null || next.at - one.at <= GROUP_TIME
}

/** Whether the item at [index] goes on with the group of the one before it. */
internal fun joins(
    groups: List<DSChatMessageGroup?>,
    index: Int,
): Boolean =
    groups[index] in setOf(DSChatMessageGroup.middle, DSChatMessageGroup.last) &&
        groups.getOrNull(index - 1) in setOf(DSChatMessageGroup.first, DSChatMessageGroup.middle)

/** Keeps a thread at its end, or what is read in its place. */
@Stable
private class ThreadPlace(
    val list: LazyListState,
    startsAway: Boolean,
) {
    var coordinates: LayoutCoordinates? = null

    /** The person has scrolled up from the end, and nothing moves under them. */
    var isAway by mutableStateOf(startsAway)
        private set

    /** The last item when they did. */
    private var lastSeen by mutableStateOf<String?>(null)
    private var near = 0f

    fun hasNew(items: List<DSChatThreadItem>): Boolean = items.lastOrNull()?.key != lastSeen

    /** How many pixels there are below what shows. What is further than the last item is far. */
    private fun belowView(): Float {
        val info = list.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull() ?: return 0f
        if (last.index < info.totalItemsCount - 1) return Float.MAX_VALUE
        return (last.offset + last.size - (info.viewportEndOffset - info.afterContentPadding)).toFloat()
    }

    private fun note(last: String?) {
        val away = belowView() > near
        if (away && !isAway) lastSeen = last
        isAway = away
    }

    @Composable
    fun Follow(
        items: List<DSChatThreadItem>,
        hasHead: Boolean,
    ) {
        near = with(LocalDensity.current) { DSTheme.size.touch.toPx() }
        val keys = remember(items) { items.map { it.key } }
        val heads = if (hasHead) 1 else 0
        // Asked for before this is measured, so that no frame shows the thread elsewhere.
        val before = remember(this) { arrayOf<List<String>?>(null) }
        SideEffect {
            val was = before[0]
            before[0] = keys
            if (was == null || list.isScrollInProgress) return@SideEffect
            if (!isAway) {
                list.requestScrollToItem(keys.size + heads, PAST_THE_END)
            } else if (was != keys) {
                // The list holds on to its first row, which can be the button above the messages or the date of a day that has grown.
                val rows = list.layoutInfo.visibleItemsInfo
                val held = items.heldRow(rows.map { it.key }) ?: return@SideEffect
                list.requestScrollToItem(held + heads, -rows.first { it.key == keys[held] }.offset)
            }
        }
        LaunchedEffect(this, keys.lastOrNull()) {
            // Opened in the middle, it may still show its end.
            var moved = isAway
            snapshotFlow { Triple(list.isScrollInProgress, belowView(), list.layoutInfo.viewportSize) }.collect { (moves, below) ->
                if (list.layoutInfo.visibleItemsInfo.isEmpty()) return@collect
                if (moves || moved) {
                    note(keys.lastOrNull())
                } else if (!isAway && below > 0f) {
                    // Something in it has grown, or the room has shrunk, as by the keyboard.
                    list.scrollToItem(list.layoutInfo.totalItemsCount - 1, PAST_THE_END)
                }
                moved = moves
            }
        }
    }

    suspend fun toEnd(
        motion: DSMotion,
        still: Boolean,
    ) {
        val room = list.layoutInfo.viewportSize.height
        // From far away it starts a little before the end.
        if (still || belowView() > room) {
            list.scrollToItem(list.layoutInfo.totalItemsCount - 1, PAST_THE_END)
            if (!still) list.scrollBy(-room / 2f)
        }
        if (!still) list.animateScrollBy(belowView(), motion.standardSpec())
        isAway = false
    }

    /** What gets the focus is in view at once: "Keyboard focus" in the spec's README. */
    suspend fun show(
        bounds: Rect,
        covered: Int,
    ) {
        val room = coordinates?.size?.height ?: return
        val by = missing(bounds.top, bounds.bottom, 0f, (room - covered).toFloat())
        if (by == 0f) return
        list.scrollBy(by)
        settle()
    }
}

/** Scrolls the thread itself when something in the item asks to be in view, before the list would do it with an animation. */
private data class ThreadInViewElement(
    val place: ThreadPlace,
) : ModifierNodeElement<ThreadInViewNode>() {
    override fun create() = ThreadInViewNode(place)

    override fun update(node: ThreadInViewNode) {
        node.place = place
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "threadInView"
    }
}

private class ThreadInViewNode(
    var place: ThreadPlace,
) : Modifier.Node(),
    BringIntoViewModifierNode {
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) {
        val thread = place.coordinates
        val bounds = boundsProvider()
        if (thread != null && thread.isAttached && childCoordinates.isAttached && bounds != null) {
            place.show(bounds.translate(thread.localPositionOf(childCoordinates, Offset.Zero)), covered = 0)
        }
        // What is round the thread may have to scroll too.
        bringIntoView {
            if (isAttached && childCoordinates.isAttached) {
                boundsProvider()?.translate(requireLayoutCoordinates().localPositionOf(childCoordinates, Offset.Zero))
            } else {
                null
            }
        }
    }
}

private const val HEAD = "ds:earlier"
private const val END = "ds:end"

/** Longer than any message. The list stops at its end. */
private const val PAST_THE_END = 1_000_000

/** Five minutes, in milliseconds. */
private const val GROUP_TIME = 5 * 60_000L

/** Cuts at the top and at the bottom only. The sides stay open, for a shadow or a ring that reaches past them. */
private val OpenSides = GenericShape { size, _ -> addRect(Rect(-size.width, 0f, size.width * 2, size.height)) }
