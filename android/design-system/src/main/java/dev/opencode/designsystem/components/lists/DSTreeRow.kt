package dev.opencode.designsystem.components.lists

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.claimFocus
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.losesItsInk
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.selectedOnGlass
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import java.util.Locale

enum class DSTreeRowKind { branch, leaf }

/**
 * One row of a [DSTreeRow] tree. With [items], even an empty list, it is a branch that opens and closes, and [open] says how it
 * starts; without them it is a leaf and a tap on it is the caller's. A [tone] draws the [glyph] solid where it can be.
 *
 * [id] is unique among the rows of the same branch. [trailing] only shows something, such as a Badge.
 */
class DSTreeRowItem(
    val title: String,
    val glyph: DSGlyph? = null,
    val tone: DSIconTone? = null,
    val items: List<DSTreeRowItem>? = null,
    val open: Boolean = false,
    val selected: Boolean = false,
    val id: String = title,
    val trailing: (@Composable () -> Unit)? = null,
)

/**
 * A tree of [items] whose branches open to show the rows under them. [onTap] hears of a leaf only.
 *
 * On a keyboard the tree is one stop: the arrows move in it, open and close a branch, and typing goes to a title. [placeLabel] says
 * for a screen reader where a row is, from its level and its place among the rows beside it, such as "Level 2, 1 of 4".
 */
@Composable
fun DSTreeRow(
    items: List<DSTreeRowItem>,
    accessibilityLabel: String,
    onTap: (DSTreeRowItem) -> Unit,
    modifier: Modifier = Modifier,
    placeLabel: (level: Int, place: Int, of: Int) -> String = { _, _, _ -> "" },
) {
    val changed = rememberSaveable { mutableStateOf(emptyMap<String, Boolean>()) }
    val current = rememberSaveable(stateSaver = autoSaver()) { mutableStateOf("") }
    val state = remember(changed, current) { TreeState(changed, current) }
    val shown = state.shown(items)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    if (shown.none { it.path == state.current }) {
        state.current =
            (shown.firstOrNull { it.item.selected } ?: shown.firstOrNull())?.path.orEmpty()
    }
    Column(
        modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = accessibilityLabel
                collectionInfo = CollectionInfo(rowCount = shown.size, columnCount = 1)
            }.onPreviewKeyEvent { event ->
                val to = state.onKey(event, state.shown(items), rtl) ?: return@onPreviewKeyEvent false
                state.go(to.path)
                true
            },
    ) { Branch(items, "", 0, state, onTap, placeLabel) }
}

/** One row by itself, for a tree that the caller lays out: [depth] levels in, and as a branch either open or not. */
@Composable
fun DSTreeRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: DSTreeRowKind = DSTreeRowKind.leaf,
    glyph: DSGlyph? = null,
    tone: DSIconTone? = null,
    depth: Int = 0,
    expanded: Boolean = false,
    selected: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) = TreeRow(
    item = DSTreeRowItem(title, glyph, tone, selected = selected, trailing = trailing),
    open = expanded.takeIf { kind == DSTreeRowKind.branch },
    depth = depth,
    onClick = onClick,
    modifier = modifier,
)

/** A row of the tree as it stands now, with the path of ids that leads to it. */
internal class TreePlace(
    val path: String,
    val item: DSTreeRowItem,
)

@Stable
internal class TreeState(
    /** The branches a person opened or closed, by path. The others are as the caller said. */
    changed: MutableState<Map<String, Boolean>> = mutableStateOf(emptyMap()),
    current: MutableState<String> = mutableStateOf(""),
) {
    private var changed by changed
    private val requesters = mutableMapOf<String, FocusRequester>()

    /** The one row that the Tab key reaches. */
    var current by current
    var focused = false
    private var typed = ""
    private var typedAt = 0L

    fun isOpen(
        path: String,
        item: DSTreeRowItem,
    ): Boolean = item.items != null && (changed[path] ?: item.open)

    fun set(
        path: String,
        open: Boolean,
    ) {
        changed = changed + (path to open)
        // What had the focus is gone with the branch.
        if (!open && current.startsWith("$path$STEP")) {
            if (focused) {
                go(path)
            } else {
                current = path
            }
        }
    }

    fun requester(path: String): FocusRequester = requesters.getOrPut(path) { FocusRequester() }

    fun go(path: String) {
        current = path
        if (requesters[path] == null) return
        claimFocus()
        requester(path).requestFocus()
    }

    /** The rows that can be seen, from the top. */
    fun shown(
        items: List<DSTreeRowItem>,
        under: String = "",
    ): List<TreePlace> =
        items.flatMap { item ->
            val path = under + STEP + item.id
            val more = if (isOpen(path, item)) shown(item.items.orEmpty(), path) else emptyList()
            listOf(TreePlace(path, item)) + more
        }

    /** The row to go to for a key, the current one when it did something else, and null when the key is not for the tree. */
    fun onKey(
        event: KeyEvent,
        list: List<TreePlace>,
        rtl: Boolean,
    ): TreePlace? {
        val at = list.indexOfFirst { it.path == current }
        if (event.type != KeyEventType.KeyDown || at < 0 || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return null
        return when (event.key) {
            Key.DirectionDown -> list.getOrNull(at + 1) ?: list[at]
            Key.DirectionUp -> list.getOrNull(at - 1) ?: list[at]
            Key.MoveHome -> list.first()
            Key.MoveEnd -> list.last()
            if (rtl) Key.DirectionLeft else Key.DirectionRight -> inward(list, at)
            if (rtl) Key.DirectionRight else Key.DirectionLeft -> outward(list, at)
            else -> {
                val letter = event.utf16CodePoint
                if (letter <= ' '.code) null else type(String(Character.toChars(letter)), list, at, event.nativeKeyEvent.eventTime)
            }
        }
    }

    fun inward(
        list: List<TreePlace>,
        at: Int,
    ): TreePlace {
        val place = list[at]
        if (place.item.items.isNullOrEmpty()) return place
        if (isOpen(place.path, place.item)) return list[at + 1]
        set(place.path, true)
        return place
    }

    fun outward(
        list: List<TreePlace>,
        at: Int,
    ): TreePlace {
        val place = list[at]
        if (isOpen(place.path, place.item)) {
            set(place.path, false)
            return place
        }
        return list.firstOrNull { it.path == place.path.substringBeforeLast(STEP) } ?: place
    }

    /** The next row whose title starts with what was typed within the last moments. */
    fun type(
        letters: String,
        list: List<TreePlace>,
        at: Int,
        now: Long,
    ): TreePlace {
        typed = if (now - typedAt < TYPING) typed + letters.lowercase(Locale.ROOT) else letters.lowercase(Locale.ROOT)
        typedAt = now
        val from = if (typed.length > 1) at else at + 1
        return (list.drop(from) + list).firstOrNull {
            it.item.title
                .lowercase(Locale.ROOT)
                .startsWith(typed)
        } ?: list[at]
    }

    companion object {
        const val STEP = '\u001F'
        private const val TYPING = 700L
    }
}

@Composable
private fun Branch(
    items: List<DSTreeRowItem>,
    under: String,
    depth: Int,
    state: TreeState,
    onTap: (DSTreeRowItem) -> Unit,
    placeLabel: (Int, Int, Int) -> String,
) {
    val motion = DSTheme.motion
    items.forEachIndexed { index, item ->
        key(item.id) {
            val path = under + TreeState.STEP + item.id
            val open = state.isOpen(path, item)
            val place = placeLabel(depth + 1, index + 1, items.size)
            TreeRow(
                item = item,
                open = open.takeIf { item.items != null },
                depth = depth,
                onClick = { if (item.items == null) onTap(item) else state.set(path, !open) },
                modifier =
                    Modifier
                        .focusProperties { canFocus = state.current == path }
                        .focusRequester(state.requester(path))
                        .onFocusChanged {
                            if (it.isFocused) state.current = path
                            if (state.current == path) state.focused = it.isFocused
                        }.semantics {
                            collectionItemInfo = CollectionItemInfo(index, 1, 0, 1)
                            if (place.isNotEmpty()) stateDescription = place
                        },
            )
            item.items?.let { inside ->
                val reach = DSTheme.space.sm
                AnimatedVisibility(
                    visible = open,
                    // As wide as a row's shape, which reaches past the row, since what is under a branch is cut off while it moves.
                    modifier = Modifier.outset(reach, reach),
                    enter = expandVertically(motion.standardSpec(), Alignment.Top),
                    exit = shrinkVertically(motion.standardSpec(), Alignment.Top),
                ) {
                    Column(Modifier.guide(depth, reach).padding(horizontal = reach)) {
                        Branch(inside, path, depth + 1, state, onTap, placeLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun TreeRow(
    item: DSTreeRowItem,
    open: Boolean?,
    depth: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = DSTheme.component("treeRow")
    val tonal = item.selected && style.option("selected") == "tonal"
    val fill = treeRowFill(item.selected, tonal)
    val washed = fill.material == DSFillMaterial.wash
    val muted = if (tonal) fill.content else DSTheme.colors.textMuted
    val indicator = style.option("indicator")
    val gap = style.space("gap")
    val reach = DSTheme.space.sm
    val step = style.step(gap)
    val chevron = @Composable {
        val turned by animateFloatAsState(if (open == true) QUARTER else 0f, DSTheme.motion.standardSpec(), label = "chevron")
        val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
        DSGlyphMark(DSGlyph.chevronRight, DSTheme.size.iconSm, Modifier.rotate(turned * way), muted)
    }
    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = style.shape("radius"),
        modifier =
            Modifier
                .outset(reach, reach)
                .semantics {
                    if (item.selected) selected = true
                    if (open == false) {
                        expand {
                            onClick()
                            true
                        }
                    } else if (open == true) {
                        collapse {
                            onClick()
                            true
                        }
                    }
                }.then(modifier),
        joined = true,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = maxOf(style.size("minHeight"), DSTheme.size.touch))
                .padding(reach)
                .indented(step * depth),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (indicator == "start") {
                Box(Modifier.padding(end = DSTheme.space.xs).width(DSTheme.size.iconSm)) { if (open != null) chevron() }
            }
            item.glyph?.let {
                val color = if (tonal) fill.content else item.tone.color(muted)
                DSGlyphMark(it, DSTheme.size.iconMd, color = color, solid = item.tone != null || washed)
                Spacer(Modifier.width(gap))
            }
            val color = if (item.selected && !tonal) DSTheme.colors.accentText else fill.content
            DSLabel(item.title, style.text("text"), Modifier.weight(1f), color)
            item.trailing?.let {
                Spacer(Modifier.width(gap))
                CompositionLocalProvider(LocalDSContentColor provides muted, content = it)
            }
            if (indicator == "end" && open != null) {
                Spacer(Modifier.width(gap))
                chevron()
            }
        }
    }
}

@Composable
private fun DSIconTone?.color(muted: Color): Color =
    when (this) {
        null, DSIconTone.muted -> muted
        DSIconTone.default -> LocalDSContentColor.current
        DSIconTone.inverse -> DSTheme.colors.textInverse
        else -> DSTheme.colors.tone(DSTone.of(name)).ink
    }

/** How far each level moves in. */
@Composable
private fun DSComponentStyle.step(gap: Dp): Dp = if (option("indent") == "glyph") DSTheme.size.iconMd + gap else DSTheme.space.lg

/** Moves the content in, but never by more than a part of the row, so that a deep one keeps room for its title. */
private fun Modifier.indented(by: Dp): Modifier =
    layout { measurable, constraints ->
        val pad = minOf(by.roundToPx(), (constraints.maxWidth * DEEPEST).toInt())
        val inside = measurable.measure(constraints.offset(horizontal = -pad))
        layout(inside.width + pad, constraints.constrainHeight(inside.height)) { inside.placeRelative(pad, 0) }
    }

/** The line beside what is under a branch [depth] levels in, from the middle of its first mark. */
@Composable
private fun Modifier.guide(
    depth: Int,
    reach: Dp,
): Modifier {
    val style = DSTheme.component("treeRow")
    if (style.option("guide") != "line") return this
    val mark = if (style.option("indicator") == "start") DSTheme.size.iconSm else DSTheme.size.iconMd
    val step = style.step(style.space("gap"))
    val color = DSTheme.colors.borderStrong
    val width = DSTheme.stroke.hairline
    return drawWithContent {
        drawContent()
        val pad = minOf((step * depth).toPx(), (size.width - 2 * reach.toPx()) * DEEPEST)
        val at = reach.toPx() + pad + mark.toPx() / 2
        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - at else at
        drawRect(color, Offset(left, 0f), Size(width.toPx(), size.height))
    }
}

private const val DEEPEST = 0.4f
private const val QUARTER = 90f

/** What a row is filled with. On glass a selected one that only changes its ink gets a wash. */
@Composable
internal fun treeRowFill(
    selected: Boolean,
    tonal: Boolean,
): DSFill =
    when {
        tonal -> dsFill("soft")
        selected && losesItsInk() -> selectedOnGlass()
        else -> dsFill("ghost")
    }
