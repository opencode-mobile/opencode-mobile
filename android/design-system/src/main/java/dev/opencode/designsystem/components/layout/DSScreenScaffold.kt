package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.actions.LocalSwipedRows
import dev.opencode.designsystem.components.actions.SwipedRows
import dev.opencode.designsystem.components.actions.closesSwipedRow
import dev.opencode.designsystem.components.navigation.DSPlacesFocus
import dev.opencode.designsystem.components.navigation.LocalDSPlacesFocus
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.ScrollStop
import dev.opencode.designsystem.draw.holdFocus
import dev.opencode.designsystem.draw.isGlassHere
import dev.opencode.designsystem.draw.passesFocusOn
import dev.opencode.designsystem.draw.scrollsWithKeys
import dev.opencode.designsystem.draw.showsFocus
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

/** True beside a scaffold's `side`, where the Tab Bar and a Top Bar's `menu` button give way to it. */
internal val LocalDSBesideSide = staticCompositionLocalOf { false }

/** True in the `side` of a window with room for a compact Navigation Rail only. */
internal val LocalDSNarrowSide = staticCompositionLocalOf { false }

/** How many pixels at the bottom of a `fill` content the bars of the scaffold around it lie over. */
internal val LocalDSCovered = staticCompositionLocalOf<() -> Int> { { 0 } }

/** How much a window has room for: nothing beside the page, a compact Navigation Rail, or an expanded one. */
internal enum class WindowRoom {
    Compact,
    Medium,
    Expanded,
    ;

    companion object {
        fun of(width: Dp): WindowRoom =
            when {
                width < 600.dp -> Compact
                width < 840.dp -> Medium
                else -> Expanded
            }
    }
}

enum class DSScreenScaffoldPlacement { top, center, spread, fill }

/**
 * A screen's frame. The bars run edge to edge and keep clear of the system bars themselves, as `DSTopBar`, `DSTabBar`
 * and `DSToolbar` do; the content gets the page margin. The keyboard and cutouts are kept clear, which needs an
 * edge-to-edge window. The keyboard covers a Tab Bar and what stands with it, [strip], [besideBar] and [floating]; any other
 * [bottomBar] rises with it, and the page ends there. The [floating] slot lies over the lower end corner of the content, or as wide as its content asks.
 * [besideBar] takes one round button, a regular Floating Action Button with only its icon, beside the Tab Bar in
 * [bottomBar]. [message] is the place for a `DSSnackbarHost`: above the bars and the buttons, taking no room from the page.
 * [strip] is a bar just above the bottom bar, as wide as the content or as a `DSMiniPlayer` says; the page can scroll clear of it.
 * [wash] is a colour that fades out from the top edge of the screen, behind the Top Bar and the content, and scrolls with it.
 * Where it is behind the status bar, it decides whether the icons there are black or white.
 *
 * [side] is a `DSNavigationRail` for the places of the Tab Bar in [bottomBar]. From 600 dp of width on it stands beside everything
 * else and the Tab Bar is not drawn; [besideBar] then goes to the bottom end corner. What is on the page keeps its state either way.
 *
 * [placement] says where content stands that is shorter than the page. [foot] is the last part of the content: `spread` puts it
 * against the bottom edge. Both are for content that scrolls. `fill` gives the content all the room between the bars, without
 * margins or scrolling, for one part that brings its own, such as a `DSSplitPane`; what no bar has kept clear of the system bars
 * is left to it.
 *
 * The content scrolls. Set [scrolls] to false for content that scrolls by itself, such as a lazy list; it then gets the
 * space between the bars, with side margins only. Pass a [scroll] state to tell the Top Bar when the page has scrolled.
 */
@Composable
fun DSScreenScaffold(
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    side: (@Composable () -> Unit)? = null,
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
    val body: @Composable (Modifier) -> Unit = {
        ScaffoldBody(it, topBar, bottomBar, besideBar, floating, strip, message, wash, placement, foot, scrolls, scroll, content)
    }
    if (side == null) {
        body(modifier.passesFocusOn())
        return
    }
    BoxWithConstraints(modifier.passesFocusOn().fillMaxSize()) {
        val room = WindowRoom.of(maxWidth)
        val sided = room != WindowRoom.Compact
        val places = remember { DSPlacesFocus() }
        // Asked before the one that goes is gone.
        val had = remember(sided) { places.isInside.also { places.moves = it } }
        LaunchedEffect(sided) {
            if (had) holdFocus({ places.isInside }) { places.chosen.requestFocus() }
            places.moves = false
        }
        Row(Modifier.fillMaxSize()) {
            if (sided) {
                Box(Modifier.fillMaxHeight().semantics { isTraversalGroup = true }) {
                    CompositionLocalProvider(
                        LocalDSNarrowSide provides (room == WindowRoom.Medium),
                        LocalDSPlacesFocus provides places,
                        content = side,
                    )
                }
            }
            val start = WindowInsets.safeDrawing.only(WindowInsetsSides.Start)
            Box(
                Modifier
                    .weight(1f)
                    .then(if (sided) Modifier.consumeWindowInsets(start) else Modifier)
                    .semantics { isTraversalGroup = true },
            ) {
                CompositionLocalProvider(LocalDSBesideSide provides sided, LocalDSPlacesFocus provides places) { body(Modifier) }
            }
        }
    }
}

@Composable
private fun ScaffoldBody(
    modifier: Modifier,
    topBar: (@Composable () -> Unit)?,
    bottomBar: (@Composable () -> Unit)?,
    besideBar: (@Composable () -> Unit)?,
    floating: (@Composable () -> Unit)?,
    strip: (@Composable () -> Unit)?,
    message: (@Composable () -> Unit)?,
    wash: Color?,
    placement: DSScreenScaffoldPlacement,
    foot: (@Composable () -> Unit)?,
    scrolls: Boolean,
    scroll: ScrollState,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = DSTheme.component("screenScaffold")
    val color = style.color("fill")
    val padX = style.space("padX")
    val space = DSTheme.space
    val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    // For what stays where it is when the keyboard comes.
    val rest = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom)
    val ime = WindowInsets.ime
    // What a floating bar and a strip cover. Written while measuring them, before the content that reads it is measured.
    val covered = remember { mutableIntStateOf(0) }
    val corner = remember { CornerControl() }
    val stop = remember(scroll) { ScrollStop(scroll, onlyAsked = true) }
    val bars = remember { SystemBars() }
    bars.Follow(hasTop = topBar != null, hasBottom = bottomBar != null)
    val kind = remember { BottomBarKind() }
    val coveredOutside = LocalDSCovered.current
    // Without a Tab Bar to stand beside, a round button is one more thing in the corner.
    val besideSide = LocalDSBesideSide.current
    // Where the focus was before it went to a message.
    val back = remember { DSPaneFocus() }
    val inCorner = listOfNotNull(besideBar.takeIf { besideSide }, floating)
    val clearAbove = if (topBar == null) Modifier.windowInsetsPadding(top) else Modifier.consumeWindowInsets(top)
    // The page ends at the keyboard already.
    val clear =
        clearAbove
            .consumeWindowInsets(ime)
            .then(if (bottomBar == null) Modifier.windowInsetsPadding(bottom) else Modifier.consumeWindowInsets(bottom))
    val clearAtRest =
        clearAbove.then(if (bottomBar == null) Modifier.windowInsetsPadding(rest) else Modifier).consumeWindowInsets(bottom)

    val fills: @Composable () -> Unit = {
        val left =
            Modifier
                .then(if (topBar == null) Modifier else Modifier.consumeWindowInsets(top))
                .consumeWindowInsets(ime)
                .then(if (bottomBar == null) Modifier else Modifier.consumeWindowInsets(bottom))
        CompositionLocalProvider(LocalDSCovered provides { covered.intValue }) {
            Column(left.fillMaxSize(), content = content)
        }
    }
    val page: @Composable () -> Unit = {
        val inside = clear.bottomRoom { covered.intValue }
        // What gets focus comes clear of what lies over the page.
        val over =
            remember(covered, corner, bars) {
                { left: Float, right: Float ->
                    maxOf(covered.intValue, bars.bottom) + if (corner.covers(left, right)) corner.height else 0
                }
            }
        val cornerHeight = with(LocalDensity.current) { corner.own.toDp() }
        val margins =
            if (scrolls) {
                Modifier.verticalScroll(scroll).showsFocus(scroll, stop = stop, above = { bars.top }, covered = over).then(inside).padding(
                    start = padX,
                    end = padX,
                    top = if (topBar == null) space.xl else space.md,
                    // The last item can scroll clear of a floating control.
                    bottom =
                        when {
                            inCorner.isNotEmpty() -> maxOf(DSTheme.size.controlLg + space.xxl, cornerHeight + space.xl)
                            strip != null -> space.lg
                            else -> space.xl
                        },
                )
            } else {
                inside.padding(horizontal = padX)
            }
        val room = Modifier.fillMaxSize().then(margins).keepsFocus(LocalDSPaneFocus.current)
        if (!scrolls || (placement == DSScreenScaffoldPlacement.top && foot == null)) {
            Column(room, content = content)
        } else {
            PlacedContent(placement, { foot?.invoke() }, room, content)
        }
    }
    val control: @Composable () -> Unit = {
        if (inCorner.isNotEmpty()) {
            Column(
                clearAtRest.padding(start = padX, end = padX, bottom = space.lg).onMeasured { corner.own = it.height },
                Arrangement.spacedBy(space.md),
                Alignment.End,
            ) { inCorner.forEach { it() } }
        }
    }

    val player: @Composable () -> Unit = {
        strip?.let {
            CompositionLocalProvider(LocalDSStripMargin provides padX) { Box(clearAtRest, propagateMinConstraints = true) { it() } }
        }
    }

    val notice: @Composable () -> Unit = {
        // A floating control or a strip below already keeps clear of the system bar.
        val inset = if (inCorner.isEmpty() && strip == null) clear else Modifier.consumeWindowInsets(bottom)
        message?.let {
            val focus = Modifier.focusProperties { onEnter = { back.save() } }.focusGroup()
            Box(inset.padding(start = padX, end = padX, bottom = space.md).then(focus)) { it() }
        }
    }

    // Below it the same room as below the bar, so the middles of the two line up.
    val tabBar = DSTheme.component("tabBar")
    val barFloats = tabBar.option("container") == "floating"
    val aside = if (barFloats) tabBar.space("inset") else padX
    val place = LocalDSGlassPlace.current
    val besidePlace = if (!barFloats && tabBar.isGlassHere("material")) DSGlassPlace.onGlass else place
    val button: @Composable () -> Unit = {
        besideBar?.takeIf { !besideSide }?.let {
            Box(
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = aside, bottom = if (barFloats) space.md else space.none),
            ) {
                // On a docked bar it stands inside the bar's glass.
                CompositionLocalProvider(LocalDSGlassPlace provides besidePlace, content = it)
            }
        }
    }
    val bar: @Composable () -> Unit = {
        // The button is as wide as a regular Floating Action Button.
        val between = if (barFloats) tabBar.space("besideGap") else space.sm
        val room = if (besideBar == null) space.none else aside + DSTheme.size.controlLg + space.sm + between
        if (bottomBar != null) {
            // One that rises stands on the keyboard and has no system bar under it.
            Box(if (kind.stays) Modifier else Modifier.consumeWindowInsets(ime), propagateMinConstraints = true) {
                CompositionLocalProvider(LocalDSBesideBar provides room, LocalDSBottomBarKind provides kind, content = bottomBar)
            }
        }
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
    SideEffect { back.used = true }
    CompositionLocalProvider(
        LocalSwipedRows provides swiped,
        LocalDSFocusReturn provides back,
        LocalDSScreenColor provides color,
        LocalDSPageMargin provides padX,
        LocalDSToEdge provides if (placement == DSScreenScaffoldPlacement.fill) 0.dp else padX,
        LocalDSCovered provides { 0 },
        LocalDSWashed provides (wash != null),
        LocalDSContentColor provides DSTheme.colors.text,
    ) {
        // The parts are in reading order, by which the focus goes on from what is taken away.
        Layout(
            contents =
                listOf(
                    topBar ?: {},
                    if (placement == DSScreenScaffoldPlacement.fill) fills else page,
                    bar,
                    button,
                    control,
                    player,
                    notice,
                    { if (scrolls) Box(Modifier.scrollsWithKeys(stop)) },
                    { if (kind.fadesBehind) Spacer(Modifier.fadesBehindBar(color, space.xxl)) },
                ),
            modifier =
                modifier
                    .fillMaxSize()
                    // Not so for a scaffold in a frame, or under something else.
                    .onGloballyPositioned { underStatusBar = it.fillsTop() }
                    .closesSwipedRow(swiped)
                    .then(back.modifier)
                    .background(color)
                    .topWash(wash, scroll)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .onConsumedWindowInsetsChanged { bars.used = it },
        ) { parts, constraints ->
            val (tops, pages, bottoms, buttons, controls) = parts
            val (strips, notices, spots, fades) = parts.drop(STRIP)
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val loose = Constraints(minWidth = width, maxWidth = width, maxHeight = height)
            val head = tops.map { it.measure(loose) }
            val foot = bottoms.map { it.measure(loose) }
            val beside = buttons.map { it.measure(loose.copy(minWidth = 0)) }
            val headHeight = head.maxOfOrNull { it.height } ?: 0
            val footHeight = foot.maxOfOrNull { it.height } ?: 0
            val across = (width - 2 * padX.roundToPx()).coerceAtLeast(0)
            val above = strips.map { it.measure(Constraints(across, across, 0, (height - headHeight - footHeight).coerceAtLeast(0))) }
            val stripHeight = above.maxOfOrNull { it.height + space.sm.roundToPx() } ?: 0
            val places =
                ScaffoldPlaces(
                    height = height,
                    head = headHeight,
                    foot = footHeight,
                    strip = stripHeight,
                    outside = coveredOutside(),
                    keyboard = (ime.getBottom(this) - bars.used.getBottom(this)).coerceIn(0, height),
                    floats = kind.floats,
                    rises = footHeight > 0 && !kind.stays,
                    fade = if (kind.fadesBehind) space.xxl.roundToPx() else 0,
                )
            covered.intValue = places.covered
            val over = controls.map { it.measure(Constraints(maxWidth = width, maxHeight = places.corner)) }
            val overHeight = over.maxOfOrNull { it.height } ?: 0
            corner.isPlaced(over.firstOrNull(), places.over(overHeight), width, padX.roundToPx(), layoutDirection)
            val body = pages.map { it.measure(Constraints.fixed(width, places.page)) }
            // The highest of what stands at the bottom.
            val besideTop = places.barAtRest + (footHeight - (beside.maxOfOrNull { it.height } ?: 0)) / 2
            val lowest = places.message(minOf(places.strip - overHeight, besideTop))
            val messages =
                notices.map { it.measure(Constraints(maxWidth = width, maxHeight = (lowest - headHeight).coerceAtLeast(0))) }
            val fade = fades.map { it.measure(Constraints.fixed(width, (height - places.fade).coerceAtLeast(0))) }
            val spot = spots.map { it.measure(Constraints.fixed(width, places.page)) }
            layout(width, height) {
                // The first to be placed is the first to get the focus, and still the topmost.
                head.forEach { it.place(0, 0, zIndex = 1f) }
                body.forEach { it.place(0, headHeight) }
                if (!places.hides(places.bar)) fade.forEach { it.place(0, places.fade) }
                // What the keyboard covers is not placed, so that nothing in it can have the focus.
                if (!kind.stays || !places.hides(places.bar)) foot.forEach { it.place(0, places.bar) }
                if (!places.hides(besideTop)) beside.forEach { it.placeRelative(width - it.width, besideTop) }
                if (!places.hides(places.strip - overHeight)) {
                    over.forEach { it.placeRelative(width - it.width, places.strip - it.height) }
                }
                if (!places.hides(places.strip)) above.forEach { it.place((width - it.width) / 2, places.strip) }
                messages.forEach { it.placeRelative((width - it.width) / 2, lowest - it.height) }
                spot.forEach { it.place(0, headHeight) }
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

/** What stands in the lower end corner, over the page. Written while measuring it, before the page that reads it is measured. */
@Stable
internal class CornerControl {
    /** Its height by itself, and the [height] of the part that lies over the page, with the room below it. */
    var own by mutableIntStateOf(0)
    var height by mutableIntStateOf(0)
        private set
    private var left by mutableIntStateOf(0)
    private var right by mutableIntStateOf(0)

    /** Whether it lies over a part of the page that reaches from [from] to [to]. */
    fun covers(
        from: Float,
        to: Float,
    ): Boolean = height > 0 && from < right && to > left

    fun isPlaced(
        control: Placeable?,
        over: Int,
        page: Int,
        margin: Int,
        direction: LayoutDirection,
    ) {
        height = over
        val wide = control?.width ?: 0
        left = if (direction == LayoutDirection.Ltr) page - wide + margin else margin
        right = if (direction == LayoutDirection.Ltr) page - margin else wide - margin
    }
}

/** How much the system's own bars lie over a page that has no bar of its own there. The page scrolls under them. */
@Stable
private class SystemBars {
    /** What something round the scaffold has made room for already. */
    var used by mutableStateOf(WindowInsets(0))
    var top by mutableIntStateOf(0)
        private set
    var bottom by mutableIntStateOf(0)
        private set

    @Composable
    fun Follow(
        hasTop: Boolean,
        hasBottom: Boolean,
    ) {
        // The page ends at the keyboard, which therefore lies over nothing.
        val left = WindowInsets.safeDrawing.exclude(used.union(WindowInsets.ime))
        val density = LocalDensity.current
        LaunchedEffect(left, density, hasTop, hasBottom) {
            snapshotFlow { left.getTop(density) to left.getBottom(density) }.collect { (above, below) ->
                top = if (hasTop) 0 else above
                bottom = if (hasBottom) 0 else below
            }
        }
    }
}

private fun Modifier.onMeasured(size: (IntSize) -> Unit): Modifier =
    layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        size(IntSize(content.width, content.height))
        layout(content.width, content.height) { content.place(0, 0) }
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

/**
 * The page fading out to [color] behind a floating bar, from [above] over the bar down to the bottom of the screen. It has no
 * semantics and takes no taps.
 */
private fun Modifier.fadesBehindBar(
    color: Color,
    above: Dp,
): Modifier =
    drawWithCache {
        val fade = Brush.verticalGradient(*fadeBehindStops(color, above.toPx() / size.height.coerceAtLeast(1f)))
        onDrawBehind { drawRect(fade) }
    }

/** Clear to nearly all of [color] in a straight line until [edge], the bar's top edge, and in another one to all of it. */
internal fun fadeBehindStops(
    color: Color,
    edge: Float,
): Array<Pair<Float, Color>> =
    arrayOf(
        0f to color.copy(alpha = 0f),
        edge.coerceAtMost(1f) to color.copy(alpha = color.alpha * AT_BAR),
        1f to color,
    )

/** How much of the page is gone at the top edge of a floating bar. */
private const val AT_BAR = 0.9f

private val WASH_HEIGHT = 320.dp

/** Which of the scaffold's parts the strip is. */
private const val STRIP = 5

/**
 * Remembers which control in a pane had the focus. A focus group knows only the ones right inside it, so the group is the content
 * itself, inside of what scrolls it.
 */
@Stable
internal class DSPaneFocus {
    private val requester = FocusRequester()
    private var saved = false
    internal var used = false

    val modifier = Modifier.focusRequester(requester).focusGroup()

    fun save() {
        saved = used && requester.saveFocusedChild()
    }

    fun restore(): Boolean = used && saved && requester.restoreFocusedChild()
}

/** Set by a Split Pane for the content of its list, which gets the focus back when the list shows again. */
internal val LocalDSPaneFocus = staticCompositionLocalOf<DSPaneFocus?> { null }

/** The focus on a screen, which goes back to where it was when the button of a message has been used. */
internal val LocalDSFocusReturn = staticCompositionLocalOf<DSPaneFocus?> { null }

@Composable
private fun Modifier.keepsFocus(focus: DSPaneFocus?): Modifier {
    if (focus == null) return this
    DisposableEffect(focus) {
        focus.used = true
        onDispose { focus.used = false }
    }
    return then(focus.modifier)
}

/** Leaves [height] free below the content. Read while measuring, so a change needs no new composition. */
private fun Modifier.bottomRoom(height: () -> Int): Modifier =
    layout { measurable, constraints ->
        val room = height()
        val placeable = measurable.measure(constraints.offset(vertical = -room))
        layout(placeable.width, constraints.constrainHeight(placeable.height + room)) { placeable.place(0, 0) }
    }
