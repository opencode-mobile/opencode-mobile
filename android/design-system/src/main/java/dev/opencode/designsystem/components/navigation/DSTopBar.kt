package dev.opencode.designsystem.components.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.BarLabels
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.LocalDSOnBar
import dev.opencode.designsystem.components.actions.iconButtonFill
import dev.opencode.designsystem.components.actions.isBare
import dev.opencode.designsystem.components.data.DSBadgePlace
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.feedback.StatusDot
import dev.opencode.designsystem.components.feedback.ink
import dev.opencode.designsystem.components.feedback.line
import dev.opencode.designsystem.components.layout.LocalDSBarGround
import dev.opencode.designsystem.components.layout.LocalDSBesideSide
import dev.opencode.designsystem.components.layout.LocalDSEdgeShift
import dev.opencode.designsystem.components.layout.LocalDSWashed
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.ground
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSTopBarLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSTopBarSize { regular, large }

enum class DSTopBarLeading { none, back, close, menu }

/** Whether the bar has its `rule`: as the style says, always, or never and with no room for it. */
enum class DSTopBarDivider { style, shown, hidden }

/**
 * The bar at the top of a screen. Pass [scrolled] while the content below is off its top: the rule shows and a large
 * title folds into the row, unless the page would fit without it and come back to its top. There it shows only if enough of it fits between the sides; a screen reader has it either way.
 * The fill reaches under the status bar. The `menu` button is not drawn beside a scaffold's `side`, which has it, nor the `back`
 * button in the second pane of a `DSSplitPane` while the first is beside it.
 *
 * A [leadingLook] that the style defines draws the button of [leading] as the [leadingEmphasis] and that look say, as the look of a [DSBarAction]
 * does. [leadingContent] replaces that button. Always pass a [leadingLabel] with that button: it is what a screen
 * reader says for it; it can be an Avatar or a compact Button. [leadingBadge] is a `DSBadge` on the corner of that button. [actions] are icon buttons and Buttons with a label. When they
 * do not fit on one line, Buttons with a glyph drop their label, and then the last go on a line of their own. [actionsContent] replaces [actions], for something other than icon buttons. Without a [title] the
 * bar holds only its buttons; give the page a heading of its own. [status] is the state of what the page is about: its dot
 * stands before the title, which takes its colour and, in the row, a second line before it is cut short. [search] is a
 * `DSSearchField` that fills the row in place of the title, the subtitle and the [status], at either [size]. [below] is one part under
 * them, such as Chips, which stays while the page scrolls. Put a row that scrolls sideways in a `DSEdgeToEdge` of the kind `scroll`, as on
 * a page, so that it runs to both edges.
 *
 * [titleAction] makes the title a button with a mark after it. With [titleOpen], true or false, a screen reader hears whether what it opens
 * is open, and the mark turns while it is; leave it out for a title that leads to a page. [subtitleLeading] and [subtitleTrailing] stand before and after the
 * subtitle, in the middle of its line; what is between the words and the last one, such as a dot, is part of that slot. Without a
 * subtitle the first is not drawn. [divider] is for a page that knows better than the scroll position. [accessibilityLabel] is heard in the
 * place of the title, the subtitle and both slots.
 *
 * [titleContent] stands in the place of the title and all that goes with it, at the regular size and without a [search]. It gets the height
 * it asks for, and the row grows with it. What a tap does, how it looks pressed and what a screen reader says are its own.
 *
 * [titleModifier] goes on the block of the title and the subtitle.
 * The bar keeps clear of [windowInsets]; an app that does that for the whole screen passes none.
 */
@Composable
fun DSTopBar(
    title: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    status: DSStatusLabelTone? = null,
    size: DSTopBarSize = DSTopBarSize.regular,
    leading: DSTopBarLeading = DSTopBarLeading.none,
    onLeading: () -> Unit = {},
    leadingLabel: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    actions: List<DSBarItem> = emptyList(),
    actionsContent: (@Composable () -> Unit)? = null,
    scrolled: Boolean = false,
    search: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    leadingBadge: (@Composable () -> Unit)? = null,
    leadingBadgePlace: DSBadgePlace = DSBadgePlace.top,
    leadingEmphasis: DSIconButtonEmphasis? = null,
    leadingLook: DSIconButtonLook? = null,
    look: DSTopBarLook? = null,
    titleAction: (() -> Unit)? = null,
    titleOpen: Boolean? = null,
    titleContent: (@Composable () -> Unit)? = null,
    subtitleLeading: (@Composable RowScope.() -> Unit)? = null,
    subtitleTrailing: (@Composable RowScope.() -> Unit)? = null,
    divider: DSTopBarDivider = DSTopBarDivider.style,
    accessibilityLabel: String? = null,
    titleModifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top),
    /** Whether a screen reader hears the title as a heading. */
    titleIsHeading: Boolean = true,
) {
    val style = DSTheme.component("topBar", look)
    val shift = LocalDSEdgeShift.current
    val edge = (style.sizeBetween("padX") ?: DSTheme.space.screen) + shift
    val padY = style.sizeBetween("padY") ?: DSTheme.space.xs
    val slots = TitleSlots(titleAction, subtitleLeading, subtitleTrailing, accessibilityLabel, titleIsHeading, titleOpen)
    val ownTitle = titleContent.takeIf { search == null && size == DSTopBarSize.regular }
    val centered = style.option("titleAlign") == "center"
    val rule = if (divider == DSTopBarDivider.hidden) DSTheme.stroke.none else style.stroke("rule")
    val large = size == DSTopBarSize.large && title != null && search == null
    val colors = DSTheme.colors
    val background =
        when {
            // The wash of the scaffold around shows through until the page scrolls.
            LocalDSWashed.current && !scrolled -> Color.Transparent
            search != null && style.option("searchFill") == "raised" -> colors.ground(colors.surfaceRaised)
            style.option("fill") == "surface" -> colors.ground(colors.surface)
            style.option("fill") == "transparent" -> Color.Transparent
            else -> colors.bg
        }
    val barGround = LocalDSBarGround.current
    SideEffect { barGround?.isSurface = style.option("fill") == "surface" }
    val glyphSize = LocalDSBarGlyph.current
    val buttons = style.barButtonLook().let { if (glyphSize == null) it else it.copy(glyphSize = glyphSize) }
    val subtitleType = style.text("subtitleText")
    val subtitleColor = style.color("subtitleColor")
    val textGap = style.space("textGap")
    val labels = remember { BarLabels() }
    val rulesAbove = style.flag("ruleAbove")
    val isShown = divider == DSTopBarDivider.shown
    val ruled = scrolled || isShown || style.flag("ruleAlways")
    val ruleColor by animateColorAsState(
        style.color("ruleColor").let { if (ruled) it else it.copy(alpha = 0f) },
        DSTheme.motion.quickSpec(),
        label = "rule",
    )
    val page = LocalDSBarPage.current
    val titleRoom = remember { LargeTitleRoom() }
    val folded = titleRoom.folds(scrolled, page)
    val unfolded = large && !folded
    // A large title stands in for the one in the row until the content scrolls.
    val rowTitle by animateFloatAsState(if (unfolded) 0f else 1f, DSTheme.motion.quickSpec(), label = "title")
    val glyph =
        when (leading) {
            DSTopBarLeading.none -> null
            DSTopBarLeading.back -> style.backGlyph().takeUnless { LocalDSPaneBeside.current }
            DSTopBarLeading.close -> DSGlyph.close
            DSTopBarLeading.menu -> DSGlyph.menu.takeUnless { LocalDSBesideSide.current }
        }
    val header = LocalDSHeaderButton.current
    val button =
        glyph?.let {
            DSBarAction(
                glyph = it,
                label = leadingLabel.orEmpty(),
                emphasis = leadingEmphasis,
                look = leadingLook,
                anchor =
                    header ?: { inside ->
                        inside()
                    },
                badgeContent = leadingBadge,
                badgePlace = leadingBadgePlace,
                onClick = onLeading,
            )
        }
    val isBare = button != null && buttons.isBare(button)
    // A title may stand closer to a glyph without a circle, since the button has room around it. A Search Field may not.
    val closeGlyph = leadingContent == null && isBare && search == null
    val hasTitle = search == null && (ownTitle != null || title != null || subtitle != null || subtitleTrailing != null)
    val hasLeading = leadingContent != null || button != null
    val fromLeading = style.sizeBetween("leading")
    val titleGap =
        when {
            fromLeading != null -> DSTheme.space.sm
            closeGlyph -> DSTheme.space.xs + if (hasTitle) style.moreLeadingGap() else 0.dp
            else -> DSTheme.space.sm + if (hasTitle) style.moreLeadingGap() else 0.dp
        }
    val inset = style.sizeBetween("titleInset")?.plus(shift)
    // The rest of the way to the title is its own, so that it is what gives way in a narrow bar.
    val titleStart =
        when {
            !hasTitle -> 0.dp
            hasLeading -> fromLeading?.minus(DSTheme.space.sm) ?: 0.dp
            else -> inset?.minus(edge) ?: 0.dp
        }.coerceAtLeast(0.dp)
    val shownRule = style.color("ruleColor")

    DSContainer(
        DSFill(background, colors.text),
        dsShape(DSTheme.shape.none),
        modifier.fillMaxWidth().then(
            if (isShown) Modifier.ruleBelow(rule, shownRule) else Modifier.edgeRule(rule, top = false) { ruleColor },
        ),
    ) {
        CompositionLocalProvider(LocalDSOnBar provides true) {
            Column(
                Modifier
                    .windowInsetsPadding(windowInsets)
                    .then(if (rulesAbove) Modifier.edgeRule(rule, top = true) { ruleColor }.padding(top = rule) else Modifier)
                    .padding(
                        top = padY + style.space("topGap"),
                        bottom = if (below == null) padY else style.space("belowFoot"),
                    ).padding(bottom = rule),
            ) {
                val cuts = style.option("overflow") == "cut"
                TopBarRow(
                    centered = centered,
                    pageEdge = edge,
                    minHeight = style.leastRow(bare = title == null && ownTitle == null),
                    cuts = cuts,
                    fixed = style.option("rowHeight") == "fixed" && ownTitle == null,
                    labels = labels,
                    // A large title has a place of its own below the row.
                    titleRoom =
                        when {
                            search != null ->

                                fun MeasureScope.(): Int = SEARCHABLE.roundToPx()
                            title == null || ownTitle != null || large || cuts -> null
                            else -> readableTitle(title, style.text("titleText"), status != null)
                        },
                    titleFills = search != null,
                    gap = if (closeGlyph) DSTheme.space.xs else DSTheme.space.sm,
                    leading = {
                        when {
                            leadingContent != null ->
                                Box(
                                    Modifier.padding(start = edge, end = titleGap),
                                ) {
                                    BesideCircles(buttons, labels) {
                                        CompositionLocalProvider(LocalDSLeadingLook provides buttons, content = leadingContent)
                                    }
                                }
                            button != null ->
                                Box(
                                    Modifier.padding(
                                        start = barHang(buttons, button, edge, header != null),
                                        end = titleGap,
                                    ),
                                ) {
                                    BarActionButton(button, buttons)
                                }
                            else -> Box(Modifier.padding(start = edge))
                        }
                    },
                    title = {
                        if (search != null) {
                            search()
                            return@TopBarRow
                        }
                        if (ownTitle != null) {
                            Box(Modifier.padding(start = titleStart)) { ownTitle() }
                            return@TopBarRow
                        }
                        val type = style.text("titleText")
                        val readable = if (large && status == null) Modifier.onlyWhenReadable(title, type) else Modifier
                        val hidden = if (unfolded || header != null) Modifier.clearAndSetSemantics {} else Modifier
                        TitlePlace(titleStart, titleModifier) {
                            BarTitle(
                                title = title,
                                subtitle = subtitle,
                                // The large title has them while it shows.
                                slots = if (unfolded) TitleSlots.none else slots,
                                status = status,
                                type = type,
                                centered = centered,
                                // One nobody sees must not make the row taller.
                                maxLines = if (status == null || unfolded) 1 else 2,
                                subtitleType = subtitleType,
                                subtitleAbove = style.option("subtitlePlace") == "above",
                                subtitleLines = 1,
                                subtitleColor = subtitleColor,
                                textGap = textGap,
                                modifier =
                                    Modifier
                                        .then(if (large) Modifier.graphicsLayer { alpha = rowTitle.coerceIn(0f, 1f) } else Modifier)
                                        .then(readable)
                                        .then(hidden),
                            )
                        }
                    },
                    actions = {
                        if (actionsContent != null) {
                            Box(Modifier.padding(start = DSTheme.space.sm, end = edge)) { actionsContent() }
                        } else if (actions.isEmpty()) {
                            Box(Modifier.padding(end = edge))
                        } else {
                            val end = barHang(buttons, actions.last(), edge, header != null)
                            BesideCircles(
                                buttons,
                                labels,
                            ) { BarActions(actions, buttons, Modifier.padding(start = DSTheme.space.sm, end = end)) }
                        }
                    },
                )
                if (large) {
                    val motion = DSTheme.motion
                    AnimatedVisibility(
                        visible = !folded,
                        modifier = Modifier.onSizeChanged { titleRoom.height = it.height },
                        enter = expandVertically(motion.standardSpec()) + fadeIn(motion.standardSpec()),
                        exit = shrinkVertically(motion.standardSpec()) + fadeOut(motion.standardSpec()),
                    ) {
                        BarTitle(
                            title = title,
                            subtitle = subtitle,
                            slots = slots,
                            status = status,
                            type = style.text("largeTitleText"),
                            centered = centered,
                            maxLines = Int.MAX_VALUE,
                            subtitleType = subtitleType,
                            subtitleLines = Int.MAX_VALUE,
                            subtitleColor = subtitleColor,
                            textGap = textGap,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = inset ?: edge, end = edge)
                                    .padding(top = DSTheme.space.xs, bottom = DSTheme.space.md),
                        )
                    }
                }
                below?.let {
                    val margin = DSTheme.component("screenScaffold").space("padX") + shift
                    Box(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = DSTheme.space.sm)) { it() }
                }
            }
        }
    }
}

/** The scroll of the page under a Top Bar, where its scaffold scrolls it. */
internal val LocalDSBarPage = staticCompositionLocalOf<ScrollState?> { null }

/**
 * What a large title takes from the page. It gives that back when it folds. A page that is only a little too long would fit then, go
 * back to its start and unfold the title again, and nobody would come to its end: there the title stays.
 */
private class LargeTitleRoom {
    var height by mutableIntStateOf(0)
    private var was = false

    @Composable
    fun folds(
        scrolled: Boolean,
        page: ScrollState?,
    ): Boolean {
        val least = with(LocalDensity.current) { DSTheme.space.sm.roundToPx() }
        val staysScrolled by remember(page, least) { derivedStateOf { page == null || page.maxValue - height > least } }
        val folds = scrolled && (was || staysScrolled)
        SideEffect { was = folds }
        return folds
    }
}

internal fun DSComponentStyle.backGlyph(): DSGlyph = if (option("backGlyph") == "chevron") DSGlyph.chevronLeft else DSGlyph.arrowLeft

/** What the style adds to the room between what leads and the title, which is `sm`. */
@Composable
internal fun DSComponentStyle.moreLeadingGap(): Dp =
    option("leadingGap").takeIf { it != "auto" }?.let { DSTheme.space[it] }?.minus(DSTheme.space.sm) ?: 0.dp

/** Whether [action] shows only its glyph, with nothing around it. */
@Composable
private fun BarButtonLook.isBare(action: DSBarAction): Boolean =
    if (own && !action.hasOwnLook()) {
        val emphasis = action.ownEmphasis
        DSTheme.component("iconButton").iconButtonFill(emphasis).onBar(emphasis).isBare
    } else {
        (!circled || action.hasOwnLook()) &&
            (action.emphasis == DSIconButtonEmphasis.tertiary || action.emphasis == DSIconButtonEmphasis.danger)
    }

/** The outer padding that lines what an [item] shows, its glyph or the edge of its shape, up with the page [edge]. */
@Composable
internal fun buttonHang(
    look: BarButtonLook,
    item: DSBarItem,
    edge: Dp,
): Dp {
    if (item !is DSBarAction || !look.isBare(item)) return edge
    val aroundGlyph = (look.side - look.glyphSize) / 2
    return (edge - aroundGlyph).coerceAtLeast(0.dp)
}

/** [buttonHang], or in a Media Header the [edge] for all: there every button is as wide as its circle on the picture, so that no glyph moves. */
@Composable
internal fun barHang(
    look: BarButtonLook,
    item: DSBarItem,
    edge: Dp,
    inHeader: Boolean,
): Dp = if (inHeader) edge else buttonHang(look, item, edge)

/**
 * Keeps the place of a [title] but draws it only when enough of it fits. Unlike a transparent one, a title that is not drawn
 * is still read out.
 */
@Composable
private fun Modifier.onlyWhenReadable(
    title: String,
    type: DSTypeRole,
): Modifier {
    val widthOf = widths(type)
    val words = type.cased(title)
    var readable by remember { mutableStateOf(true) }
    return layout { measurable, constraints ->
        readable =
            readableWidth(words) { widthOf(it) } <= constraints.maxWidth
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }.drawWithContent { if (readable) drawContent() }
}

/** Measures one line of [type] while laying out. */
@Composable
internal fun widths(type: DSTypeRole): MeasureScope.(String) -> Int {
    val measurer = rememberTextMeasurer()
    return { words ->
        measurer.measure(words, type.text, softWrap = false, maxLines = 1, density = this, layoutDirection = layoutDirection).size.width
    }
}

/** The width a [title] in the row needs before any Button beside it keeps its label, with the dot of a [status]. */
@Composable
private fun readableTitle(
    title: String,
    type: DSTypeRole,
    status: Boolean,
): MeasureScope.() -> Int {
    val widthOf = widths(type)
    val words = type.cased(title)
    val dotted = status && DSTheme.component("statusLabel").option("marker") != "none"
    val dot = if (dotted) DSTheme.space.sm * 2 else 0.dp
    return { readableWidth(words) { widthOf(it) } + dot.roundToPx() }
}

/** The least width a [title] can be read at: all of it, or its first [READABLE] characters and the ellipsis when that is less. */
internal fun readableWidth(
    title: String,
    widthOf: (String) -> Int,
): Int {
    val whole = widthOf(title)
    if (title.codePointCount(0, title.length) <= READABLE) return whole
    return minOf(whole, widthOf(title.take(title.offsetByCodePoints(0, READABLE)) + "…"))
}

/**
 * Whether the actions go on a line below: buttons that take [line] do not fit in [width] by themselves, or with [title] pixels
 * for a title while one of them [hasLabel].
 */
internal fun actionsWrap(
    line: Int,
    title: Int,
    width: Int,
    hasLabel: Boolean,
): Boolean = line > width || hasLabel && line + title > width

private const val READABLE = 12

/** The pixels by which buttons can turn out wider than they said. Without them a label would stay and its button wrap. */
private const val ROUNDING = 3

/** The width a Search Field in the row needs before any Button beside it keeps its label. */
private val SEARCHABLE = 160.dp

@Composable
private fun BarTitle(
    title: String?,
    subtitle: String?,
    slots: TitleSlots,
    status: DSStatusLabelTone?,
    type: DSTypeRole,
    centered: Boolean,
    maxLines: Int,
    subtitleType: DSTypeRole,
    subtitleLines: Int,
    subtitleColor: Color,
    textGap: Dp,
    modifier: Modifier = Modifier,
    subtitleAbove: Boolean = false,
) {
    val align = if (centered) TextAlign.Center else TextAlign.Start
    // The title is read first wherever the subtitle stands.
    val second =
        if (subtitleAbove) Modifier.semantics { traversalIndex = 1f } else Modifier
    val under: @Composable () -> Unit = {
        SubtitleLine(subtitle, slots, second) { words ->
            subtitle?.let {
                DSLabel(it, subtitleType, words, subtitleColor, maxLines = subtitleLines, align = align, direction = cutDirection())
            }
        }
    }
    val group = if (subtitleAbove) modifier.semantics { isTraversalGroup = true } else modifier
    Column(slots.heard(group), Arrangement.spacedBy(textGap), if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        if (subtitleAbove) under()
        title?.let { TitleTarget(slots) { TitleWords(it, status, type, maxLines, align, slots.isHeading) } }
        if (!subtitleAbove) under()
    }
}

/** The words of the title, with the dot of a [status] before them. */
@Composable
private fun TitleWords(
    title: String,
    status: DSStatusLabelTone?,
    type: DSTypeRole,
    maxLines: Int,
    align: TextAlign,
    isHeading: Boolean,
) {
    val heading = if (isHeading) Modifier.semantics { heading() } else Modifier
    if (status == null) {
        DSLabel(title, type, heading, maxLines = maxLines, align = align, direction = cutDirection())
        return
    }
    val ink = status.ink()
    Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
        if (DSTheme.component("statusLabel").option("marker") != "none") {
            // In the middle of the first line.
            Box(Modifier.height(type.lineHeight()), contentAlignment = Alignment.Center) { StatusDot(status, status.line()) }
        }
        DSLabel(title, type, heading, color = ink, maxLines = maxLines, align = align)
    }
}

/**
 * Sides at their natural width and the title between them: at the start, or in the middle of the bar where it fits. When the
 * sides leave less than [titleRoom], or are too wide by themselves, [labels] give way first, and then the actions get a line
 * below as long as one still has its label. With [cuts] none of that happens and the title gives way. [gap] is the room each side keeps
 * towards the title, which counts once without one. With [titleFills] the title takes all the room there is.
 */
@Composable
internal fun TopBarRow(
    centered: Boolean,
    pageEdge: Dp,
    minHeight: Dp,
    cuts: Boolean,
    fixed: Boolean,
    labels: BarLabels,
    titleRoom: (MeasureScope.() -> Int)?,
    titleFills: Boolean,
    gap: Dp,
    leading: @Composable () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    if (cuts) {
        CutRow(centered, minHeight, fixed, titleFills, gap, leading, title, actions)
        return
    }
    val lineGap = DSTheme.space.xs
    // Its labels go by the width it gets, so there is no telling before.
    Layout(
        listOf(leading, title, actions),
        Modifier.saysItsWidth(DSTheme.size.touch * 3),
    ) { (leadingPart, titlePart, actionsPart), constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val slack = gap.roundToPx()
        val needed = if (labels.isEmpty) null else titleRoom?.invoke(this)
        if (constraints.hasBoundedWidth && !labels.isEmpty) {
            val line = listOf(leadingPart, actionsPart).sumOf { it.first().maxIntrinsicWidth(Constraints.Infinity) } + ROUNDING
            // Beside a title both sides keep their room towards it.
            labels.fit(if (needed == null) line - slack else line + needed, constraints.maxWidth)
        }
        val start = leadingPart.first().measure(loose)
        val end = actionsPart.first().measure(loose)
        val wraps =
            constraints.hasBoundedWidth &&
                actionsWrap(start.width + end.width - slack, needed?.plus(slack) ?: 0, constraints.maxWidth, labels.anyLeft)
        val sides = if (wraps) start.width + pageEdge.roundToPx() else start.width + end.width
        val room = if (constraints.hasBoundedWidth) (constraints.maxWidth - sides).coerceAtLeast(0) else Constraints.Infinity
        val middle =
            titlePart.first().measure(
                Constraints(
                    minWidth =
                        if (titleFills &&
                            constraints.hasBoundedWidth
                        ) {
                            room
                        } else {
                            0
                        },
                    maxWidth = room,
                ),
            )
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else sides + middle.width
        val tallest = maxOf(minHeight.roundToPx(), start.height, middle.height, if (wraps) 0 else end.height)
        val height = if (fixed) minHeight.roundToPx() else tallest
        layout(width, if (wraps) height + lineGap.roundToPx() + end.height else height) {
            start.placeRelative(0, (height - start.height) / 2)
            end.placeRelative(width - end.width, if (wraps) height + lineGap.roundToPx() else (height - end.height) / 2)
            val last = (width - (if (wraps) 0 else end.width) - middle.width).coerceAtLeast(start.width)
            val x = if (centered) ((width - middle.width) / 2).coerceIn(start.width, last) else start.width
            middle.placeRelative(x, (height - middle.height) / 2)
        }
    }
}

/** The least height of the bar's row, which can be less in a [bare] bar: one without a title. */
@Composable
internal fun DSComponentStyle.leastRow(bare: Boolean): Dp =
    (if (bare) sizeBetween("leastBare") else null) ?: sizeBetween("least") ?: DSTheme.size.controlLg
