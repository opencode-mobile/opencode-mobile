package dev.opencode.designsystem.components.lists

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagSize
import dev.opencode.designsystem.components.feedback.DSSpinnerTone
import dev.opencode.designsystem.components.feedback.SizedSpinner
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.claimFocus
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.losesItsInk
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.selectedOnGlass
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.spec.DSCut
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape
import java.util.Locale

enum class DSTreeRowKind { branch, leaf }

/**
 * One row of a [DSTreeRow] tree. With [items], even an empty list, it is a branch that opens and closes, and [open] says how it
 * starts; without them it is a leaf and a tap on it is the caller's. A [tone] draws the [glyph] solid where it can be.
 *
 * [id] is unique among the rows of the same branch. [trailing] only shows something, such as a Badge.
 *
 * [leading] is a picture of the caller's in place of [glyph], and [subtitle] a second line. After [titleMaxLines] and [subtitleMaxLines]
 * the words are cut, and in one line where [titleCut] and [subtitleCut] say. [tag] is a small Tag after the words, and [tagContent] a slot
 * in its place. A [dimmed] row has a weaker picture and weaker words and can be tapped all the same: say in the tag why.
 *
 * [loading] shows a small spinner at the end while what is under a branch is on its way. A screen reader then hears [loadingLabel] in
 * place of expanded or collapsed. [accessibilityLabel] takes the place of title, subtitle and tag.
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
    val leading: (@Composable () -> Unit)? = null,
    val subtitle: String? = null,
    val titleMaxLines: Int = Int.MAX_VALUE,
    val titleCut: DSCut = DSCut.end,
    val subtitleMaxLines: Int = Int.MAX_VALUE,
    val subtitleCut: DSCut = DSCut.end,
    val tag: String? = null,
    val tagContent: (@Composable () -> Unit)? = null,
    val dimmed: Boolean = false,
    val loading: Boolean = false,
    val loadingLabel: String? = null,
    val accessibilityLabel: String? = null,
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

/**
 * One row by itself, for a tree that the caller lays out: [depth] levels in, and as a branch either open or not. The rest is as
 * [DSTreeRowItem] says. Without [onClick] it only shows something.
 */
@Composable
fun DSTreeRow(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    kind: DSTreeRowKind = DSTreeRowKind.leaf,
    glyph: DSGlyph? = null,
    tone: DSIconTone? = null,
    depth: Int = 0,
    expanded: Boolean = false,
    selected: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    titleMaxLines: Int = Int.MAX_VALUE,
    titleCut: DSCut = DSCut.end,
    subtitleMaxLines: Int = Int.MAX_VALUE,
    subtitleCut: DSCut = DSCut.end,
    tag: String? = null,
    tagContent: (@Composable () -> Unit)? = null,
    dimmed: Boolean = false,
    loading: Boolean = false,
    loadingLabel: String? = null,
    accessibilityLabel: String? = null,
    /** Whether a screen reader offers to expand and to collapse a branch, besides the tap that does it. */
    offersExpand: Boolean = true,
) = TreeRow(
    item =
        DSTreeRowItem(
            title = title,
            glyph = glyph,
            tone = tone,
            selected = selected,
            trailing = trailing,
            leading = leading,
            subtitle = subtitle,
            titleMaxLines = titleMaxLines,
            titleCut = titleCut,
            subtitleMaxLines = subtitleMaxLines,
            subtitleCut = subtitleCut,
            tag = tag,
            tagContent = tagContent,
            dimmed = dimmed,
            loading = loading,
            loadingLabel = loadingLabel,
            accessibilityLabel = accessibilityLabel,
        ),
    open = expanded.takeIf { kind == DSTreeRowKind.branch },
    depth = depth,
    onClick = onClick,
    modifier = modifier,
    offersExpand = offersExpand,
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
                        },
                place = place,
            )
            item.items?.let { inside ->
                val style = DSTheme.component("treeRow")
                val start = style.padStart()
                val end = style.padEnd()
                AnimatedVisibility(
                    visible = open,
                    // As wide as a row's shape, which reaches past the row, since what is under a branch is cut off while it moves.
                    modifier = Modifier.outset(start, end),
                    enter = expandVertically(motion.standardSpec(), Alignment.Top),
                    exit = shrinkVertically(motion.standardSpec(), Alignment.Top),
                ) {
                    Column(Modifier.guide(depth, start, end).padding(start = start, end = end)) {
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
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** Where the row is in its tree, for a screen reader. */
    place: String = "",
    offersExpand: Boolean = true,
) {
    val style = DSTheme.component("treeRow")
    val look = style.option("selected")
    val fill = treeRowFill(item.selected, tonal = item.selected && look == "tonal", surface = look == "surface")
    val shape = style.sizeBetween("radius")?.let(::dsShape) ?: style.shape("radius")
    val state = listOfNotNull(item.loadingLabel.takeIf { item.loading }, place).filter { it.isNotEmpty() }.joinToString(", ")
    val row =
        Modifier
            .outset(style.padStart(), style.padEnd())
            // First the caller's, so that a screen reader frames the row inside of an inset of its own.
            .then(modifier)
            .semantics(mergeDescendants = onClick == null) {
                if (item.selected) selected = true
                item.accessibilityLabel?.let { contentDescription = it }
                if (state.isNotEmpty()) stateDescription = state
                if (onClick != null && !item.loading && offersExpand) opensAndCloses(open, onClick)
            }
    if (onClick == null) {
        DSContainer(fill, shape, row) { TreeRowContent(style, item, open, depth, fill) }
    } else {
        DSPressable(onClick, fill, shape, row, joined = true) { TreeRowContent(style, item, open, depth, fill) }
    }
}

private fun SemanticsPropertyReceiver.opensAndCloses(
    open: Boolean?,
    onClick: () -> Unit,
) {
    val act = {
        onClick()
        true
    }
    if (open == false) {
        expand(action = act)
    } else if (open == true) {
        collapse(action = act)
    }
}

@Composable
private fun TreeRowContent(
    style: DSComponentStyle,
    item: DSTreeRowItem,
    open: Boolean?,
    depth: Int,
    fill: DSFill,
) {
    val tonal = item.selected && style.option("selected") == "tonal"
    val muted = if (tonal) fill.content else DSTheme.colors.textMuted
    val indicator = style.option("indicator")
    val gap = style.gap()
    val chevron = @Composable { Chevron(style, open == true, if (tonal) fill.content else style.color("chevronColor")) }
    val chevronGap = style.sizeBetween("chevronGap")
    // The chevron's own place, up to the gap that all parts have. Each part is then rounded to pixels as one length.
    val chevronPlace =
        chevronGap?.takeIf { indicator == "start" && it >= gap }?.let { ChevronPlace(style.padStart(), DSTheme.size.iconSm, it - gap) }
    val apart = @Composable { if (chevronPlace == null) Spacer(Modifier.width(gap)) }
    val ownPadY = style.sizeBetween("padY")
    val faded = if (item.dimmed) Modifier.alpha(style.sizeBetween("dimmed")?.value ?: DSTheme.state.disabledOpacity) else Modifier
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = style.leastHeight(item.subtitle != null))
            .indented(
                by = style.step(gap) * depth,
                limited = style.option("indentLimit") == "share",
                start = if (chevronPlace == null) style.padStart() else 0.dp,
                end = style.padEnd(),
                // A height of its own is that of the words: a tag beside them may take all of the row.
                vertical = if (ownPadY == null) DSTheme.space.sm else 0.dp,
            ),
        horizontalArrangement = if (chevronPlace == null) Arrangement.Start else Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chevronPlace != null) {
            chevronPlace.Draw { if (open != null) chevron() }
        } else if (indicator == "start") {
            Box(Modifier.padding(end = chevronGap ?: DSTheme.space.xs).width(DSTheme.size.iconSm)) { if (open != null) chevron() }
        }
        if (item.leading != null || item.glyph != null) {
            TreePicture(style, item, if (tonal) fill.content else null, fill, faded)
            apart()
        }
        TreeWords(style, item, fill, ownPadY, Modifier.weight(1f).then(faded))
        val tag: (@Composable () -> Unit)? = item.tagContent ?: item.tag?.let { { DSTag(it, size = DSTagSize.small) } }
        tag?.let {
            apart()
            it()
        }
        item.trailing?.let {
            apart()
            CompositionLocalProvider(LocalDSContentColor provides muted, content = it)
        }
        if (item.loading) {
            apart()
            val tone = if (tonal) DSSpinnerTone.default else DSSpinnerTone.muted
            SizedSpinner(style.sizeBetween("spinner") ?: DSTheme.size.iconSm, tone = tone)
        }
        if (indicator == "end" && open != null) {
            apart()
            chevron()
        }
    }
}

@Composable
private fun Chevron(
    style: DSComponentStyle,
    open: Boolean,
    color: Color,
) {
    val spec = style.move("chevron", DSTheme.motion.standardSpec<Float>())
    val turned by animateFloatAsState(if (open) QUARTER else 0f, spec, label = "chevron")
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    DSGlyphMark(DSGlyph.chevronRight, DSTheme.size.iconSm, Modifier.rotate(turned * way), color)
}

/**
 * Where a chevron stands before the row's content: [before] it the start of the row, and [after] it what its gap has more than the
 * gap between the other parts.
 */
internal class ChevronPlace(
    val before: Dp,
    val chevron: Dp,
    val after: Dp,
) {
    val width: Dp get() = before + chevron + after

    /** The chevron in its place, from -1 at the start to 1 at the end. In the middle it is exactly that, whatever a pixel is. */
    val bias: Float get() = (before + after).let { if (it.value == 0f) 0f else 2 * (before / it) - 1 }

    @Composable
    fun Draw(content: @Composable () -> Unit) =
        Box(Modifier.size(width, chevron + after * 2), contentAlignment = BiasAlignment(bias, 0f)) { content() }
}

/** The caller's picture, or the glyph: in its tone, or in [chosen] on a fill of its own. */
@Composable
private fun TreePicture(
    style: DSComponentStyle,
    item: DSTreeRowItem,
    chosen: Color?,
    fill: DSFill,
    faded: Modifier,
) {
    val rest = style.color("glyphColor")
    if (item.leading != null) {
        Box(faded) { CompositionLocalProvider(LocalDSContentColor provides (chosen ?: rest), content = item.leading) }
        return
    }
    val glyph = item.glyph ?: return
    val washed = fill.material == DSFillMaterial.wash && style.option("selected") != "surface"
    DSGlyphMark(
        glyph = glyph,
        size = style.icon(),
        modifier = faded,
        color = chosen ?: if (item.tone == null) rest else item.tone.color(DSTheme.colors.textMuted),
        solid = item.tone != null || washed,
    )
}

@Composable
private fun TreeWords(
    style: DSComponentStyle,
    item: DSTreeRowItem,
    fill: DSFill,
    padY: Dp?,
    modifier: Modifier,
) {
    val look = style.option("selected")
    val color = if (item.selected && look == "text") DSTheme.colors.accentText else fill.content
    val title = @Composable { room: Modifier ->
        DSLabel(item.title, style.text("text"), room, color, maxLines = item.titleMaxLines, cut = item.titleCut)
    }
    if (item.subtitle == null && padY == null) {
        title(modifier)
        return
    }
    val between = style.sizeBetween("wordsGap")
    Column(modifier.padding(vertical = padY ?: 0.dp), if (between == null) Arrangement.Top else Arrangement.spacedBy(between)) {
        title(Modifier)
        item.subtitle?.let {
            val quiet = if (item.selected && look == "tonal") fill.content else style.color("subtitleColor")
            DSLabel(it, style.text("subtitleText"), color = quiet, maxLines = item.subtitleMaxLines, cut = item.subtitleCut)
        }
    }
}

@Composable
private fun DSIconTone.color(muted: Color): Color =
    when (this) {
        DSIconTone.muted -> muted
        DSIconTone.default -> LocalDSContentColor.current
        DSIconTone.inverse -> DSTheme.colors.textInverse
        else -> DSTheme.colors.tone(DSTone.of(name)).ink
    }

/** How far each level moves in. */
@Composable
private fun DSComponentStyle.step(gap: Dp): Dp = if (option("indent") == "glyph") icon() + gap else DSTheme.space.lg

@Composable
private fun DSComponentStyle.gap(): Dp = sizeBetween("gap") ?: space("gap")

@Composable
private fun DSComponentStyle.icon(): Dp = sizeBetween("icon") ?: DSTheme.size.iconMd

/** The padding of a row, and how far its shape reaches past its content there. */
@Composable
private fun DSComponentStyle.padStart(): Dp = sizeBetween("padStart") ?: DSTheme.space.sm

@Composable
private fun DSComponentStyle.padEnd(): Dp = sizeBetween("padEnd") ?: DSTheme.space.sm

/** The least height of a row of [two] lines or of one. */
@Composable
internal fun DSComponentStyle.leastHeight(two: Boolean): Dp =
    (if (two) sizeBetween("heightTwo") else null) ?: sizeBetween("height") ?: maxOf(size("minHeight"), DSTheme.size.touch)

/** The padding of a row, with its level at the start. Not [limited], a deep level goes in as far as it asks. */
private fun Modifier.indented(
    by: Dp,
    limited: Boolean,
    start: Dp,
    end: Dp,
    vertical: Dp,
): Modifier =
    if (limited) {
        padding(start, vertical, end, vertical).indented(by)
    } else {
        padding(start + by, vertical, end, vertical)
    }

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
    start: Dp,
    end: Dp,
): Modifier {
    val style = DSTheme.component("treeRow")
    if (style.option("guide") != "line") return this
    val mark = if (style.option("indicator") == "start") DSTheme.size.iconSm else style.icon()
    val step = style.step(style.gap())
    val limited = style.option("indentLimit") == "share"
    val color = DSTheme.colors.borderStrong
    val width = DSTheme.stroke.hairline
    return drawWithContent {
        drawContent()
        val asked = (step * depth).toPx()
        val pad = if (limited) minOf(asked, (size.width - start.toPx() - end.toPx()) * DEEPEST) else asked
        val at = start.toPx() + pad + mark.toPx() / 2
        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - at else at
        drawRect(color, Offset(left, 0f), Size(width.toPx(), size.height))
    }
}

private const val DEEPEST = 0.4f
private const val QUARTER = 90f

/**
 * What a row is filled with. On a [surface] the words of a selected one keep their colours. On glass one that only changes its ink gets
 * a wash.
 */
@Composable
internal fun treeRowFill(
    selected: Boolean,
    tonal: Boolean,
    surface: Boolean = false,
): DSFill =
    when {
        tonal -> dsFill("soft")
        selected && surface -> dsFill("surface").asGround()
        selected && losesItsInk() -> selectedOnGlass()
        else -> dsFill("ghost")
    }
