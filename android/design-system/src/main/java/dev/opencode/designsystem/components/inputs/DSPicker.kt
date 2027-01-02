package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.primitives.DividerLine
import dev.opencode.designsystem.components.primitives.separatorColor
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSScrollRoom
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

enum class DSPickerKind { list, wheel }

/** One choice of a [DSPicker]. [leading] only shows something, such as an Avatar, and is not read. A wheel draws just the [label]. */
@Immutable
class DSPickerOption(
    val label: String,
    val detail: String? = null,
    val enabled: Boolean = true,
    val leading: (@Composable () -> Unit)? = null,
)

/** [options] under a [title]. */
@Immutable
class DSPickerSection(
    val title: String?,
    val options: List<DSPickerOption>,
)

/** One of the [options], shown in place: see the other [DSPicker], which takes them in sections. */
@Composable
fun DSPicker(
    options: List<DSPickerOption>,
    value: Int?,
    onValueChange: (Int) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    kind: DSPickerKind = DSPickerKind.list,
    enabled: Boolean = true,
) = DSPicker(value, onValueChange, accessibilityLabel, modifier, listOf(DSPickerSection(null, options)), kind, enabled)

/**
 * One choice from the [sections], shown in place as rows or as a wheel. [value] is an index over the options of all of them, or
 * null before the first choice. A wheel has no section titles and is on its first option then.
 */
@Composable
fun DSPicker(
    value: Int?,
    onValueChange: (Int) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    sections: List<DSPickerSection>,
    kind: DSPickerKind = DSPickerKind.list,
    enabled: Boolean = true,
) {
    if (kind == DSPickerKind.wheel) {
        val options = sections.flatMap { it.options }
        if (options.isEmpty()) return
        val rows = wheelRowsHere()
        val focused = remember { mutableStateOf(false) }
        // The other form of it is another control, so the focus has to be handed over.
        val focus = remember { FocusRequester() }
        val had = remember(rows == null) { focused.value }
        LaunchedEffect(rows == null) { if (had) focus.requestFocus() }
        val noted = modifier.onFocusChanged { focused.value = it.hasFocus }
        if (rows == null) {
            StandingWheel(options, value ?: 0, onValueChange, accessibilityLabel, noted, enabled, focus)
        } else {
            Wheel(options, value ?: 0, onValueChange, accessibilityLabel, noted.focusRequester(focus), enabled, rows)
        }
    } else {
        PickerList(sections, value, onValueChange, accessibilityLabel, modifier, enabled)
    }
}

/** How many rows a wheel shows here: in the window, or in what it scrolls in when that is lower. */
@Composable
private fun wheelRowsHere(): Int? {
    val row = with(LocalDensity.current) { wheelRow().toPx() }
    val window = LocalWindowInfo.current
    val scrollsIn = LocalDSScrollRoom.current
    val rows by remember(row, window, scrollsIn) {
        derivedStateOf {
            val room = scrollsIn?.invoke()?.takeIf { it > 0 } ?: Int.MAX_VALUE
            wheelRows(minOf(room, window.containerSize.height) / row)
        }
    }
    return rows
}

/** How many rows a wheel shows where there is room for [room] of them, or null where it does not turn. */
internal fun wheelRows(room: Float): Int? =
    when {
        room >= ROWS -> ROWS
        room >= FEW_ROWS -> FEW_ROWS
        else -> null
    }

/** The height of one row of a wheel, which grows with the text. */
@Composable
private fun wheelRow(): Dp = maxOf(DSTheme.size.touch, DSTheme.component("picker").text("titleText").lineHeight() + DSTheme.space.sm)

/** The option [by] steps on from [from] that can be chosen, or [at] when there is none that way. */
internal fun List<DSPickerOption>.choosable(
    from: Int,
    by: Int,
    at: Int,
): Int {
    var index = from
    while (index in indices) {
        if (this[index].enabled) return index
        index += by
    }
    return at
}

/** The option a key goes to from [at], or null for any other key. */
private fun List<DSPickerOption>.keyTarget(
    key: Key,
    at: Int,
): Int? =
    when (key) {
        Key.DirectionDown -> choosable(at + 1, 1, at)
        Key.DirectionUp -> choosable(at - 1, -1, at)
        Key.PageDown -> choosable((at + PAGE).coerceAtMost(lastIndex), -1, at)
        Key.PageUp -> choosable((at - PAGE).coerceAtLeast(0), 1, at)
        Key.MoveHome -> choosable(0, 1, at)
        Key.MoveEnd -> choosable(lastIndex, -1, at)
        else -> null
    }

/**
 * Whether an arrow that chose nothing further goes on to the next control, for a remote or a keyboard that has only arrows. One that
 * is held down stops at the end.
 */
private fun KeyEvent.leavesAtEnd(): Boolean = (key == Key.DirectionDown || key == Key.DirectionUp) && nativeKeyEvent.repeatCount == 0

@Composable
private fun PickerList(
    sections: List<DSPickerSection>,
    value: Int?,
    onValueChange: (Int) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier,
    enabled: Boolean,
) {
    val all = sections.flatMap { it.options }
    val spots = remember(all.size) { all.map { FocusRequester() } }
    var focused by remember { mutableStateOf<Int?>(null) }
    val choose = ticking(value, onValueChange)
    // The one stop of the group: the row with the focus, else the choice, else the first.
    val stop = focused ?: value?.takeIf { all.getOrNull(it)?.enabled == true } ?: all.choosable(0, 1, 0)
    Column(
        modifier
            .fillMaxWidth()
            .inputLabel(accessibilityLabel)
            .selectableGroup()
            .onPreviewKeyEvent { event ->
                val at = focused
                val to = at?.let { all.keyTarget(event.key, it) } ?: return@onPreviewKeyEvent false
                if (to == at && event.leavesAtEnd()) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown && to != at) {
                    focused = to
                    spots[to].requestFocus()
                    choose(to)
                }
                true
            },
        Arrangement.spacedBy(DSTheme.space.lg),
    ) {
        var first = 0
        sections.forEach { section ->
            val start = first
            first += section.options.size
            Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
                section.title?.let { DSSectionHeader(it) }
                SectionRows(section.options.size) { index, shape ->
                    val at = start + index
                    ForcedStateFor(at == 0) {
                        PickerRow(
                            option = all[at],
                            chosen = at == value,
                            enabled = enabled,
                            shape = shape,
                            modifier =
                                Modifier
                                    .focusProperties { canFocus = at == (focused ?: stop) }
                                    .focusRequester(spots[at])
                                    .onFocusChanged {
                                        if (it.isFocused) {
                                            focused = at
                                        } else if (focused == at) {
                                            focused = null
                                        }
                                    },
                        ) { choose(at) }
                    }
                }
            }
        }
    }
}

/** Hands a choice on, with a tick when it is another than [now]. */
@Composable
private fun ticking(
    now: Int?,
    choose: (Int) -> Unit,
): (Int) -> Unit {
    val haptics = rememberDSHaptics("picker")
    return { to ->
        if (to != now) haptics.ticked()
        choose(to)
    }
}

/** The rows of one section, on the page or on a surface of their own. Each hears its number and the corners it has there. */
@Composable
private fun SectionRows(
    count: Int,
    row: @Composable (Int, Shape) -> Unit,
) {
    val style = DSTheme.component("picker")
    val radius = style.radius("radius")
    val card = style.option("container") == "card"
    val stroke = if (card) DSTheme.component("listGroup").stroke("stroke") else 0.dp
    val rows = @Composable {
        Column {
            repeat(count) { index ->
                if (index > 0 && style.option("separator") == "divider") DividerLine(color = style.separatorColor())
                row(index, if (card) cornersOf(index, count, (radius - stroke).coerceAtLeast(0.dp)) else dsShape(radius))
            }
        }
    }
    if (card) {
        DSContainer(
            dsFill(style.option("fill"), stroke = stroke).asGround(),
            dsShape(radius),
            Modifier.fillMaxWidth(),
        ) { Box(Modifier.padding(stroke)) { rows() } }
    } else {
        rows()
    }
}

/** Round only where the row meets the corners of its block. */
private fun cornersOf(
    index: Int,
    count: Int,
    radius: Dp,
): Shape {
    val top = if (index == 0) radius else 0.dp
    val bottom = if (index == count - 1) radius else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun PickerRow(
    option: DSPickerOption,
    chosen: Boolean,
    enabled: Boolean,
    shape: Shape,
    modifier: Modifier,
    onChoose: () -> Unit,
) {
    val style = DSTheme.component("picker")
    val space = DSTheme.space
    val mark = style.option("selection")
    val fill = if (chosen && mark == "fill") dsFill("tonal", DSTone.accent) else dsFill("ghost")
    val card = style.option("container") == "card"
    val outline = if (chosen && mark == "outline") Modifier.border(DSTheme.stroke.thick, DSTheme.colors.accentText, shape) else Modifier
    // The fill reaches past the text, which stays on the page's edge.
    val reach = if (card) 0.dp else space.sm
    DSPressable(
        onClick = onChoose,
        fill = fill,
        shape = shape,
        modifier = Modifier.outset(start = reach, end = reach).then(modifier).semantics { selected = chosen },
        press = rememberInputPress(enabled && option.enabled),
        role = Role.RadioButton,
        contentAlignment = Alignment.CenterStart,
        joined = true,
    ) {
        OptionParts(
            modifier =
                Modifier
                    .then(outline)
                    .fillMaxWidth()
                    .heightIn(min = maxOf(style.size("rowHeight"), DSTheme.size.touch))
                    .padding(horizontal = if (card) space.lg else space.sm, vertical = style.space("padY")),
            leading = option.leading,
            mark = {
                if (mark == "check") {
                    DSGlyphMark(DSGlyph.check, DSTheme.size.iconMd, Modifier.alpha(if (chosen) 1f else 0f), DSTheme.colors.accentText)
                }
            },
        ) {
            Column {
                DSLabel(option.label, style.text("titleText"))
                option.detail?.let {
                    DSLabel(it, DSTheme.type.caption, color = if (fill.background.alpha > 0f) fill.content else DSTheme.colors.textMuted)
                }
            }
        }
    }
}

/**
 * The [leading] content, the text and the [mark] on one line. When the longest word of the text does not fit there, the leading
 * content moves above the text, so a word breaks only when the row is too narrow for it alone.
 */
@Composable
private fun OptionParts(
    modifier: Modifier,
    leading: (@Composable () -> Unit)?,
    mark: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    val space = DSTheme.space
    val first = @Composable { if (leading != null) Box(Modifier.clearAndSetSemantics {}) { leading() } }
    DSAskedLayout(
        contents = listOf(first, text, mark),
        modifier = modifier,
        narrowest = { (leads, texts, marks) ->
            val end = marks.firstOrNull()?.let { it.maxIntrinsicWidth(Constraints.Infinity) + space.lg.roundToPx() } ?: 0
            maxOf(
                texts.first().minIntrinsicWidth(Constraints.Infinity),
                leads.firstOrNull()?.maxIntrinsicWidth(Constraints.Infinity) ?: 0,
            ) +
                end
        },
        widest = { parts ->
            val each = parts.mapNotNull { it.firstOrNull()?.maxIntrinsicWidth(Constraints.Infinity) }
            each.sum() + space.lg.roundToPx() * (each.size - 1)
        },
    ) { (leads, texts, marks), constraints, take ->
        val gap = space.lg.roundToPx()
        val word = texts.first().minIntrinsicWidth(Constraints.Infinity)
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val end = marks.firstOrNull()?.let { take(it, loose) }
        val start = leads.firstOrNull()?.let { take(it, loose) }
        val line = constraints.maxWidth - if (end == null) 0 else end.width + gap
        val beside = line - if (start == null) 0 else start.width + gap
        val above = start != null && word > beside
        val words = take(texts.first(), Constraints.fixedWidth((if (above) line else beside).coerceAtLeast(0)))
        val top = if (above) start.height + space.sm.roundToPx() else 0
        val row = maxOf(words.height, end?.height ?: 0, if (above) 0 else start?.height ?: 0)
        val height = constraints.constrainHeight(top + row)
        layout(constraints.maxWidth, height) {
            val from = (height - top - row) / 2
            start?.placeRelative(0, if (above) from else from + (row - start.height) / 2)
            words.placeRelative(if (above || start == null) 0 else start.width + gap, from + top + (row - words.height) / 2)
            end?.placeRelative(constraints.maxWidth - end.width, from + top + (row - end.height) / 2)
        }
    }
}

/** A wheel without the room to turn: its options under each other, the choice on the band's fill. The keys are those of the wheel. */
@Composable
private fun StandingWheel(
    options: List<DSPickerOption>,
    value: Int,
    onValueChange: (Int) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier,
    enabled: Boolean,
    focus: FocusRequester,
) {
    val style = DSTheme.component("picker")
    val row = wheelRow()
    val chosen = value.coerceIn(options.indices)
    val spots = remember(options.size) { options.map { FocusRequester() } }
    val typed = remember { TypedLetters() }
    var focused by remember { mutableStateOf<Int?>(null) }
    val choose = ticking(chosen, onValueChange)
    val stop = focused ?: chosen
    Column(
        modifier
            .fillMaxWidth()
            .inputLabel(accessibilityLabel)
            .selectableGroup()
            .onPreviewKeyEvent { event ->
                val at = focused ?: return@onPreviewKeyEvent false
                val to = options.keyTarget(event.key, at) ?: event.letter?.let { typed.find(it, event, options) }
                if (to == null || to == at && event.leavesAtEnd()) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown && to != at) {
                    focused = to
                    spots[to].requestFocus()
                    choose(to)
                }
                true
            },
    ) {
        options.forEachIndexed { index, option ->
            val on = index == chosen
            DSPressable(
                onClick = { choose(index) },
                fill = if (on) style.bandFill() else dsFill("ghost"),
                shape = style.shape("radius"),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusProperties { canFocus = index == (focused ?: stop) }
                        .then(if (on) Modifier.focusRequester(focus) else Modifier)
                        .focusRequester(spots[index])
                        .onFocusChanged {
                            if (it.isFocused) {
                                focused = index
                            } else if (focused == index) {
                                focused = null
                            }
                        }.semantics { selected = on },
                press = rememberInputPress(enabled && option.enabled),
                role = Role.RadioButton,
                joined = true,
            ) {
                Box(Modifier.heightIn(min = row).padding(horizontal = DSTheme.space.lg), Alignment.Center) {
                    DSLabel(option.label, style.text("titleText"), color = style.wheelInk(on), maxLines = 1, align = TextAlign.Center)
                }
            }
        }
    }
}

/** The colour of an option of a wheel, [on] the band or beside it. */
@Composable
private fun DSComponentStyle.wheelInk(on: Boolean): Color =
    when {
        !on -> DSTheme.colors.textMuted
        option("selection") == "fill" -> DSTheme.colors.onAccentSoft
        else -> DSTheme.colors.text
    }

/** Five [rows], or three with less room, that turn under a band. The one that rests in the middle is the choice. */
@Composable
private fun Wheel(
    options: List<DSPickerOption>,
    value: Int,
    onValueChange: (Int) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier,
    enabled: Boolean,
    rows: Int,
) {
    val style = DSTheme.component("picker")
    val type = style.text("titleText")
    val row = wheelRow()
    val chosen = value.coerceIn(options.indices)
    val press = rememberInputPress(enabled)
    val list = rememberLazyListState(chosen)
    val choose by rememberUpdatedState(onValueChange)
    val haptics = rememberDSHaptics("picker")
    val keyed = remember { mutableStateOf(false) }
    val middle = followWheel(list, options, chosen, row, keyed) { if (it != chosen) choose(it) }
    val typed = remember { TypedLetters() }

    // One tick for a choice that no finger turns the wheel to; followWheel gives those of one that does.
    fun go(to: Int): Boolean {
        if (to != chosen) {
            haptics.passed()
            choose(to)
        }
        return true
    }
    val turnTo by rememberUpdatedState(::go)
    Box(
        modifier
            .fillMaxWidth()
            .dsDisabled(!press.enabled)
            .onPreviewKeyEvent { event ->
                val to = options.keyTarget(event.key, chosen) ?: event.letter?.let { typed.find(it, event, options) }
                if (to == chosen && event.leavesAtEnd()) return@onPreviewKeyEvent false
                if (to != null && event.type == KeyEventType.KeyDown) {
                    keyed.value = to != chosen
                    go(to)
                } else {
                    to != null
                }
            }.focusShape(core = row)
            .focusable(press.takesInput, press.interactions)
            // After it, or the focus would be cleared too.
            .clearAndSetSemantics {
                contentDescription = accessibilityLabel
                stateDescription = options[chosen].label
                if (!press.takesInput) disabled()
                progressBarRangeInfo =
                    ProgressBarRangeInfo(chosen.toFloat(), 0f..options.lastIndex.toFloat(), (options.size - 2).coerceAtLeast(0))
                setProgress { asked ->
                    val to = asked.roundToInt().coerceIn(options.indices)
                    val by = if (to >= chosen) 1 else -1
                    val next = options.choosable(to, by, chosen)
                    next != chosen && press.takesInput && go(next)
                }
            },
        Alignment.Center,
    ) {
        val shape = style.shape("radius")
        Box(
            Modifier
                .fillMaxWidth()
                .height(row)
                .dsContainer(style.bandFill(), shape, press = press)
                .dsInsetFocusRing(press.focused, shape),
        )
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(row * rows)
                    .saysItsWidth(DSTheme.size.touch * 2)
                    .nestedScroll(KeepScroll)
                    .fadedEnds(),
            state = list,
            contentPadding = PaddingValues(vertical = row * (rows / 2)),
            flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Center),
            userScrollEnabled = press.takesInput,
        ) {
            items(options.size) { index ->
                val on = index == middle
                val color = style.wheelInk(on)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(row)
                        .dsDisabled(!options[index].enabled)
                        .pointerInput(index, press.takesInput) {
                            if (press.takesInput) detectTapGestures { if (options[index].enabled) turnTo(index) }
                        }.padding(horizontal = DSTheme.space.lg),
                    Alignment.Center,
                ) {
                    val words = @Composable { DSLabel(options[index].label, type, color = color, maxLines = 1, align = TextAlign.Center) }
                    if (on) OnFill(style.bandFill(), content = words) else words()
                }
            }
        }
    }
}

/**
 * Keeps the [list] and the choice together and returns the option in the middle. A new choice turns the wheel to it; one that
 * comes to rest under the band is [chosen][onRest], and the wheel goes on past an option that cannot be. A [keyed] choice is there
 * at once.
 */
@Composable
private fun followWheel(
    list: LazyListState,
    options: List<DSPickerOption>,
    chosen: Int,
    row: Dp,
    keyed: MutableState<Boolean>,
    onRest: (Int) -> Unit,
): Int {
    val half = with(LocalDensity.current) { row.toPx() / 2 }
    val middle by remember(list, options.size, half) {
        derivedStateOf {
            val past = if (list.firstVisibleItemScrollOffset > half) 1 else 0
            (list.firstVisibleItemIndex + past).coerceIn(0, options.lastIndex)
        }
    }
    val rest by rememberUpdatedState(onRest)
    val now by rememberUpdatedState(chosen)
    val choices by rememberUpdatedState(options)
    val haptics = rememberDSHaptics("picker")
    // The wheel also turns by itself, to a choice made elsewhere, and that is not felt.
    val turnsItself = remember { mutableStateOf(false) }

    suspend fun turnTo(option: Int) {
        turnsItself.value = true
        try {
            list.animateScrollToItem(option)
        } finally {
            turnsItself.value = false
        }
    }
    LaunchedEffect(list) {
        snapshotFlow { middle }.drop(1).collect { if (list.isScrollInProgress && !turnsItself.value) haptics.passed() }
    }
    LaunchedEffect(list, chosen) {
        // The movement is for a finger. What a key chose is in place at once.
        if (keyed.value) {
            keyed.value = false
            list.scrollToItem(chosen)
        } else if (middle != chosen || list.firstVisibleItemScrollOffset != 0) {
            turnTo(chosen)
        }
    }
    LaunchedEffect(list) {
        var moved = false
        snapshotFlow { list.isScrollInProgress }.collect { moves ->
            if (!moves && moved) {
                val to = choices.choosable(middle, if (middle >= now) 1 else -1, now)
                if (to != now) {
                    rest(to)
                } else if (to != middle) {
                    turnTo(to)
                }
            }
            moved = moves
        }
    }
    return middle
}

@Composable
private fun DSComponentStyle.bandFill(): DSFill =
    when (option("selection")) {
        "fill" -> dsFill("tonal", DSTone.accent)
        "outline" -> dsFill("ghost").copy(border = DSTheme.colors.accentText, borderWidth = DSTheme.stroke.thick)
        else -> dsFill("sunken")
    }

/** Fades the first and the last rows out, whatever is behind them. */
private fun Modifier.fadedEnds(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val fade =
            Brush.verticalGradient(
                0f to Color.Transparent,
                FADE to Color.Black,
                1 - FADE to Color.Black,
                1f to Color.Transparent,
            )
        drawRect(fade, blendMode = BlendMode.DstIn)
    }

/** At its ends the wheel stops, and does not hand the rest of the movement to the page. */
private object KeepScroll : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = available

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity = available
}

private val KeyEvent.letter: Char?
    get() = utf16CodePoint.toChar().takeIf { it.isLetterOrDigit() && !isCtrlPressed && !isMetaPressed }

/** Letters typed soon after each other look for one option. */
private class TypedLetters {
    private var letters = ""
    private var last = 0L

    fun find(
        letter: Char,
        event: KeyEvent,
        options: List<DSPickerOption>,
    ): Int? {
        val time = event.nativeKeyEvent.eventTime
        if (event.type == KeyEventType.KeyDown) {
            letters = (if (time - last > TYPING) "" else letters) + letter
            last = time
        }
        return options.startingWith(letters)
    }
}

/** The first option that can be chosen and starts with [letters]. */
internal fun List<DSPickerOption>.startingWith(letters: String): Int? =
    indexOfFirst { it.enabled && it.label.startsWith(letters, ignoreCase = true) }.takeIf { it >= 0 }

private const val ROWS = 5
private const val FEW_ROWS = 3
private const val PAGE = 3

/** Where a wheel has faded in, from either end. */
private const val FADE = 0.35f

/** Milliseconds between two letters of one word. */
private const val TYPING = 700L
