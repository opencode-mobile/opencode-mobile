package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.actions.LocalSwipedRows
import dev.opencode.designsystem.components.actions.SwipedRows
import dev.opencode.designsystem.components.actions.closesSwipedRow
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

/** The background of the scaffold around, which a Bottom Fade fades to. Null outside a scaffold. */
internal val LocalDSScreenColor = staticCompositionLocalOf<Color?> { null }

/** The page margin around the scaffold's strip, which a Mini Player trades for its own `inset`. Null outside the strip. */
internal val LocalDSStripMargin = staticCompositionLocalOf<Dp?> { null }

/** How far from the screen's end edge a Tab Bar ends to leave room for the scaffold's `besideBar` button; 0 without one. */
internal val LocalDSBesideBar = staticCompositionLocalOf { 0.dp }

/** True under a scaffold with a `wash`, where a Top Bar has no fill while the page is at its top. */
internal val LocalDSWashed = staticCompositionLocalOf { false }

/** The layout id of a bottom bar that floats over the content instead of ending it. */
internal const val FLOATING_BAR = "floating bar"

enum class DSScreenScaffoldPlacement { top, center, spread }

/**
 * A screen's frame. The bars run edge to edge and keep clear of the system bars themselves, as `DSTopBar`, `DSTabBar`
 * and `DSToolbar` do; the content gets the page margin. The keyboard and cutouts are kept clear, which needs an
 * edge-to-edge window. The [floating] slot lies over the lower end corner of the content, or as wide as its content asks.
 * [besideBar] takes one round button, a regular Floating Action Button with only its icon, beside the Tab Bar in
 * [bottomBar]. [message] is the place for a `DSSnackbarHost`: above the bars and the buttons, taking no room from the page.
 * [strip] is a bar just above the bottom bar, as wide as the content or as a `DSMiniPlayer` says; the page can scroll clear of it.
 * [wash] is a colour that fades out from the top edge of the screen, behind the Top Bar and the content, and scrolls with it.
 * Where it is behind the status bar, it decides whether the icons there are black or white.
 *
 * [placement] says where content stands that is shorter than the page. [foot] is the last part of the content: `spread` puts it
 * against the bottom edge. Both are for content that scrolls.
 *
 * The content scrolls. Set [scrolls] to false for content that scrolls by itself, such as a lazy list; it then gets the
 * space between the bars, with side margins only. Pass a [scroll] state to tell the Top Bar when the page has scrolled.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DSScreenScaffold(
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    besideBar: (@Composable () -> Unit)? = null,
    floating: (@Composable () -> Unit)? = null,
    strip: (@Composable () -> Unit)? = null,
    message: (@Composable () -> Unit)? = null,
    wash: Color? = null,
    placement: DSScreenScaffoldPlacement = DSScreenScaffoldPlacement.top,
    foot: (@Composable () -> Unit)? = null,
    scrolls: Boolean = true,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = DSTheme.component("screenScaffold")
    val color = style.color("fill")
    val padX = style.space("padX")
    val space = DSTheme.space
    val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    // What a floating bar and a strip cover. Written while measuring them, before the content that reads it is measured.
    val covered = remember { mutableIntStateOf(0) }
    val clear =
        Modifier
            .then(if (topBar == null) Modifier.windowInsetsPadding(top) else Modifier.consumeWindowInsets(top))
            .then(if (bottomBar == null) Modifier.windowInsetsPadding(bottom) else Modifier.consumeWindowInsets(bottom))

    val page: @Composable () -> Unit = {
        val inside = clear.bottomRoom { covered.intValue }
        val margins =
            if (scrolls) {
                Modifier.verticalScroll(scroll).then(inside).padding(
                    start = padX,
                    end = padX,
                    top = if (topBar == null) space.xl else space.md,
                    // The last item can scroll clear of a floating control.
                    bottom =
                        when {
                            floating != null -> DSTheme.size.controlLg + space.xxl
                            strip != null -> space.lg
                            else -> space.xl
                        },
                )
            } else {
                inside.padding(horizontal = padX)
            }
        // Only for the page's own scrolling. A row inside that scrolls sideways has nothing lying over it.
        val own = LocalBringIntoViewSpec.current
        val focusRoom = with(LocalDensity.current) { (space.sm).roundToPx() }
        val aboveBars = remember(own, focusRoom) { AboveBars(own) { covered.intValue.let { if (it == 0) 0 else it + focusRoom } } }
        CompositionLocalProvider(LocalBringIntoViewSpec provides aboveBars) {
            val inner: @Composable ColumnScope.() -> Unit = {
                CompositionLocalProvider(LocalBringIntoViewSpec provides own) { content() }
            }
            val room = Modifier.fillMaxSize().then(margins)
            if (!scrolls || (placement == DSScreenScaffoldPlacement.top && foot == null)) {
                Column(room, content = inner)
            } else {
                val last = @Composable { CompositionLocalProvider(LocalBringIntoViewSpec provides own) { foot?.invoke() } }
                PlacedContent(placement, last, room, inner)
            }
        }
    }
    val control: @Composable () -> Unit = {
        floating?.let { Box(clear.padding(start = padX, end = padX, bottom = space.lg)) { it() } }
    }

    val player: @Composable () -> Unit = {
        strip?.let {
            CompositionLocalProvider(LocalDSStripMargin provides padX) { Box(clear, propagateMinConstraints = true) { it() } }
        }
    }

    val notice: @Composable () -> Unit = {
        // A floating control or a strip below already keeps clear of the system bar.
        val inset = if (floating == null && strip == null) clear else Modifier.consumeWindowInsets(bottom)
        message?.let { Box(inset.padding(start = padX, end = padX, bottom = space.md)) { it() } }
    }

    // Below it the same room as below the bar, so the middles of the two line up.
    val barFloats = DSTheme.component("tabBar").option("container") == "floating"
    val button: @Composable () -> Unit = {
        besideBar?.let {
            Box(
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = padX, bottom = if (barFloats) space.md else space.none),
            ) { it() }
        }
    }
    val bar: @Composable () -> Unit = {
        val room = if (besideBar == null) space.none else DSTheme.size.controlLg + space.sm * 2 + padX
        CompositionLocalProvider(LocalDSBesideBar provides room) { bottomBar?.invoke() }
    }

    var underStatusBar by remember { mutableStateOf(false) }
    val washReach = with(LocalDensity.current) { WASH_HEIGHT.roundToPx() }
    val hasTopBar = topBar != null
    // A Top Bar gets its fill as soon as the page scrolls. Without one the wash itself moves away.
    val washShows by remember(scroll, hasTopBar, washReach) {
        derivedStateOf { if (hasTopBar) scroll.value == 0 else scroll.value < washReach / 2 }
    }
    if (wash != null) StatusBarIcons(wash.takeIf { underStatusBar && washShows })

    val swiped = remember { SwipedRows() }
    CompositionLocalProvider(
        LocalSwipedRows provides swiped,
        LocalDSScreenColor provides color,
        LocalDSWashed provides (wash != null),
        LocalDSContentColor provides DSTheme.colors.text,
    ) {
        Layout(
            contents = listOf(page, topBar ?: {}, bar, button, control, player, notice),
            modifier =
                modifier
                    .fillMaxSize()
                    // Not so for a scaffold in a frame, or under something else.
                    .onGloballyPositioned { underStatusBar = it.fillsTop() }
                    .closesSwipedRow(swiped)
                    .background(color)
                    .topWash(wash, scroll)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    // Lifts a bottom bar and a floating control over the keyboard, and ends the content there.
                    .imePadding(),
        ) { parts, constraints ->
            val (pages, tops, bottoms, buttons, controls) = parts
            val strips = parts[STRIP]
            val notices = parts.last()
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val loose = Constraints(minWidth = width, maxWidth = width, maxHeight = height)
            val head = tops.map { it.measure(loose) }
            val foot = bottoms.map { it.measure(loose) }
            val beside = buttons.map { it.measure(loose.copy(minWidth = 0)) }
            val headHeight = head.maxOfOrNull { it.height } ?: 0
            val footHeight = foot.maxOfOrNull { it.height } ?: 0
            val floats = bottoms.any { it.layoutId == FLOATING_BAR }
            val across = (width - 2 * padX.roundToPx()).coerceAtLeast(0)
            val above = strips.map { it.measure(Constraints(across, across, 0, (height - headHeight - footHeight).coerceAtLeast(0))) }
            val stripHeight = above.maxOfOrNull { it.height + space.sm.roundToPx() } ?: 0
            covered.intValue = (if (floats) footHeight else 0) + stripHeight
            val room = (height - headHeight - if (floats) 0 else footHeight).coerceAtLeast(0)
            val body = pages.map { it.measure(Constraints.fixed(width, room)) }
            val over = controls.map { it.measure(Constraints(maxWidth = width, maxHeight = room)) }
            // The highest of what stands at the bottom.
            val besideTop = beside.maxOfOrNull { (footHeight + it.height) / 2 } ?: 0
            val taken = maxOf(footHeight + stripHeight + (over.maxOfOrNull { it.height } ?: 0), besideTop)
            val messages =
                notices.map {
                    it.measure(
                        Constraints(maxWidth = width, maxHeight = (height - headHeight - taken).coerceAtLeast(0)),
                    )
                }
            layout(width, height) {
                body.forEach { it.place(0, headHeight) }
                foot.forEach { it.place(0, height - it.height) }
                beside.forEach { it.placeRelative(width - it.width, height - (footHeight + it.height) / 2) }
                over.forEach { it.placeRelative(width - it.width, height - footHeight - stripHeight - it.height) }
                above.forEach { it.place((width - it.width) / 2, height - footHeight - stripHeight) }
                messages.forEach { it.placeRelative((width - it.width) / 2, height - taken - it.height) }
                head.forEach { it.place(0, 0) }
            }
        }
    }
}

/** [content] and then [foot], where [placement] puts them in the least height it is given. A [foot] that draws nothing takes no gap. */
@Composable
private fun PlacedContent(
    placement: DSScreenScaffoldPlacement,
    foot: @Composable () -> Unit,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val gap = DSTheme.space.lg
    Layout(
        contents =
            listOf({
                Column(content = content)
            }, { Box(propagateMinConstraints = true) { foot() } }),
        modifier,
    ) { parts, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val (body, last) = parts.map { it.first().measure(loose) }
        val places = placement.places(constraints.minHeight, body.height, last.height, gap.roundToPx())
        layout(constraints.constrainWidth(maxOf(body.width, last.width)), places.height) {
            body.placeRelative(0, places.content)
            last.placeRelative(0, places.foot)
        }
    }
}

/** The tops of a page's content and foot, and the [height] of the two together with the room around them. */
internal data class ContentPlaces(
    val content: Int,
    val foot: Int,
    val height: Int,
)

/** Where content [content] high and a foot [foot] high stand in a page with this much [room]. What is taller starts at the top. */
internal fun DSScreenScaffoldPlacement.places(
    room: Int,
    content: Int,
    foot: Int,
    gap: Int,
): ContentPlaces {
    val between = if (foot > 0) gap else 0
    val all = content + between + foot
    val height = maxOf(room, all)
    val top = if (this == DSScreenScaffoldPlacement.center) (height - all) / 2 else 0
    val last = if (this == DSScreenScaffoldPlacement.spread) height - foot else top + content + between
    return ContentPlaces(top, last, height)
}

/** Scrolls what gets focus clear of the [covered] pixels at the bottom, where a floating bar or a strip lies over the page. */
@OptIn(ExperimentalFoundationApi::class)
internal class AboveBars(
    private val own: BringIntoViewSpec,
    private val covered: () -> Int,
) : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = own.calculateScrollDistance(offset, size, (containerSize - covered()).coerceAtLeast(0f))
}

/** Whether this reaches the top of its window from side to side. */
private fun LayoutCoordinates.fillsTop(): Boolean = positionInRoot() == Offset.Zero && size.width == findRootCoordinates().size.width

/** [color] from the top edge down to nothing. It moves with [scroll]; read while drawing, so scrolling composes nothing. */
private fun Modifier.topWash(
    color: Color?,
    scroll: ScrollState,
): Modifier =
    if (color == null) {
        this
    } else {
        drawWithCache {
            val reach = WASH_HEIGHT.toPx()
            // Clear in the same colour: a fade to transparent black would look dirty half way.
            val fade = Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), endY = reach)
            onDrawBehind { translate(top = -scroll.value.toFloat()) { drawRect(fade, size = Size(size.width, reach)) } }
        }
    }

private val WASH_HEIGHT = 320.dp

/** Which of the scaffold's parts the strip is. */
private const val STRIP = 5

/** Leaves [height] free below the content. Read while measuring, so a change needs no new composition. */
private fun Modifier.bottomRoom(height: () -> Int): Modifier =
    layout { measurable, constraints ->
        val room = height()
        val placeable = measurable.measure(constraints.offset(vertical = -room))
        layout(placeable.width, constraints.constrainHeight(placeable.height + room)) { placeable.place(0, 0) }
    }
