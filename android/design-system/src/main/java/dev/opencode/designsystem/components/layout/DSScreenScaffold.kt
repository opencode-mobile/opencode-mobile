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
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.semantics.traversalIndex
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
import dev.opencode.designsystem.components.actions.fabSide
import dev.opencode.designsystem.components.navigation.DSPlacesFocus
import dev.opencode.designsystem.components.navigation.HeaderPlace
import dev.opencode.designsystem.components.navigation.LocalDSBarPage
import dev.opencode.designsystem.components.navigation.LocalDSDockInset
import dev.opencode.designsystem.components.navigation.LocalDSHeaderPlace
import dev.opencode.designsystem.components.navigation.LocalDSPlacesFocus
import dev.opencode.designsystem.components.overlays.LocalDSSheetHost
import dev.opencode.designsystem.components.overlays.SheetHost
import dev.opencode.designsystem.components.overlays.behindSheet
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.ScrollStop
import dev.opencode.designsystem.draw.ground
import dev.opencode.designsystem.draw.holdFocus
import dev.opencode.designsystem.draw.isGlassHere
import dev.opencode.designsystem.draw.leastForAnything
import dev.opencode.designsystem.draw.passesFocusOn
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.draw.scrollsWithKeys
import dev.opencode.designsystem.draw.showsFocus
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.LocalDSStrongTitles
import dev.opencode.designsystem.theme.dsShape

/** The background of the scaffold around, which a Bottom Fade fades to. Null outside a scaffold. */
internal val LocalDSScreenColor = staticCompositionLocalOf<Color?> { null }

/** The page margin around the scaffold's strip, which a Mini Player trades for its own `inset`. Null outside the strip. */
internal val LocalDSStripMargin = staticCompositionLocalOf<Dp?> { null }

/** How far from the screen's end edge a Tab Bar ends to leave room for the scaffold's `besideBar` button; 0 without one. */
internal val LocalDSBesideBar = staticCompositionLocalOf { 0.dp }

/** True under a scaffold with a `wash`, where a Top Bar has no fill while the page is at its top. */
internal val LocalDSWashed = staticCompositionLocalOf { false }

/** How much further in than the style's own the margin of a scaffold with a `look` is, which its Top Bar follows. */
internal val LocalDSEdgeShift = staticCompositionLocalOf { 0.dp }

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

/** How far down the wash of a page goes: 320 units, 240, or as far as the screen is tall. */
enum class DSScreenScaffoldWashReach { regular, short, page }

/** Where `floatingStart` stands: in the lower corner, or at the side of the page, where the page does not scroll clear of it. */
enum class DSScreenScaffoldStartPlace { corner, side }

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
 * [washReach] says how far down it goes. Where it is behind the status bar, it decides whether the icons there are black or white.
 *
 * [side] is a `DSNavigationRail` for the places of the Tab Bar in [bottomBar]. From 600 dp of width on it stands beside everything
 * else and the Tab Bar is not drawn; [besideBar] then goes to the bottom end corner. What is on the page keeps its state either way.
 *
 * [placement] says where content stands that is shorter than the page. [foot] is the last part of the content: `spread` puts it
 * against the bottom edge. Both are for content that scrolls. `fill` gives the content all the room between the bars, without
 * margins or scrolling, for one part that brings its own, such as a `DSSplitPane`; what no bar has kept clear of the system bars
 * is left to it.
 *
 * Four more places lie over the page, and what stands in one is a Floating Action Button, a Floating Dock, Chips, a field or a raised Surface:
 * [floatingStart] in the other corner, [floatingCenter] between the two, or above them where it does not fit, [floatingBar], a row as wide
 * as the content under them, and [floatingTop], one under the Top Bar. A row gives the room that is left to a field, to a button that fills
 * its width or to what has `Modifier.dsFillsRow()`. With a field in it the [floatingBar] rises with the keyboard. Nothing in a place lets
 * the page through; a `tertiary` button has no fill there either, and needs a Surface under it. With [floatingEdge] `attached` a Floating
 * Action Button in a corner touches the side of the screen. With [startPlace] `side` what is in [floatingStart] stands at the side of the page,
 * lower than its middle, for a button that is always there. The page does not scroll clear of it there.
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
    floatingStart: (@Composable () -> Unit)? = null,
    floatingCenter: (@Composable () -> Unit)? = null,
    floatingBar: (@Composable () -> Unit)? = null,
    floatingTop: (@Composable () -> Unit)? = null,
    floatingEdge: DSScreenScaffoldFloatingEdge = DSScreenScaffoldFloatingEdge.inset,
    look: DSScreenScaffoldLook? = null,
    washReach: DSScreenScaffoldWashReach = DSScreenScaffoldWashReach.regular,
    startPlace: DSScreenScaffoldStartPlace = DSScreenScaffoldStartPlace.corner,
    content: @Composable ColumnScope.() -> Unit,
) {
    val floats = Floats(floatingStart, floatingCenter, floatingBar, floatingTop, floatingEdge, startPlace)
    val body: @Composable (Modifier) -> Unit = {
        ScaffoldBody(
            it,
            topBar,
            bottomBar,
            besideBar,
            floating,
            floats,
            strip,
            message,
            wash,
            washReach,
            placement,
            foot,
            scrolls,
            scroll,
            look,
            content,
        )
    }
    if (side == null) {
        body(modifier.passesFocusOn())
        return
    }
    BoxWithConstraints(modifier.passesFocusOn().fillMaxSize().saysItsWidth(leastForAnything())) {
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
    floats: Floats,
    strip: (@Composable () -> Unit)?,
    message: (@Composable () -> Unit)?,
    wash: Color?,
    reachOfWash: DSScreenScaffoldWashReach,
    placement: DSScreenScaffoldPlacement,
    foot: (@Composable () -> Unit)?,
    scrolls: Boolean,
    scroll: ScrollState,
    look: DSScreenScaffoldLook?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = DSTheme.component("screenScaffold", look)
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
    val header = remember { HeaderPlace() }
    val corners = listOfNotNull(besideBar.takeIf { besideSide }, floating)
    // With one of the other places in use all of them are one stack, which has its own room at the end of the page.
    val stacks = floats.areUsed
    val ordered = stacks || floats.startAtSide != null
    val inCorner = if (stacks) emptyList() else corners
    val fields = remember { RowFields() }
    val coveredTop = remember { mutableIntStateOf(0) }
    val clearAbove = if (topBar == null) Modifier.windowInsetsPadding(top) else Modifier.consumeWindowInsets(top)
    // The page ends at the keyboard already.
    val clear =
        clearAbove
            .consumeWindowInsets(ime)
            .then(if (bottomBar == null) Modifier.windowInsetsPadding(bottom) else Modifier.consumeWindowInsets(bottom))
    // The foot of a `spread` page is measured from the bottom of the screen, or from the keyboard, and not from the system's bar.
    val nothingBelow = bottomBar == null && strip == null && inCorner.isEmpty() && !stacks
    val endsLow = placement == DSScreenScaffoldPlacement.spread && foot != null && nothingBelow
    val density = LocalDensity.current
    val systemBelow = WindowInsets.safeDrawing.exclude(bars.used.union(ime))
    val ownRoom = with(density) { space.xl.roundToPx() }
    val lowest = { footRoom(ownRoom, systemBelow.getBottom(density)) }
    val clearAtRest =
        clearAbove.then(if (bottomBar == null) Modifier.windowInsetsPadding(rest) else Modifier).consumeWindowInsets(bottom)

    val fills: @Composable () -> Unit = {
        val left =
            Modifier
                .then(if (topBar == null) Modifier else Modifier.consumeWindowInsets(top))
                .consumeWindowInsets(ime)
                .then(if (bottomBar == null) Modifier else Modifier.consumeWindowInsets(bottom))
        CompositionLocalProvider(LocalDSCovered provides { covered.intValue }) {
            Column(left.topRoom { coveredTop.intValue }.fillMaxSize(), content = content)
        }
    }
    val page: @Composable () -> Unit = {
        val ends = if (endsLow) clearAbove.consumeWindowInsets(ime).consumeWindowInsets(bottom) else clear
        val inside = ends.topRoom { coveredTop.intValue }.bottomRoom { covered.intValue }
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
                Modifier
                    .verticalScroll(scroll)
                    .showsFocus(scroll, stop = stop, above = {
                        maxOf(bars.top, header.barHeight) + coveredTop.intValue
                    }, covered = over)
                    .then(inside)
                    .then(if (endsLow) Modifier.bottomRoom(lowest) else Modifier)
                    .padding(
                        start = padX,
                        end = padX,
                        top = if (topBar == null) space.xl else space.md,
                        // The last item can scroll clear of a floating control.
                        bottom =
                            when {
                                endsLow -> space.none
                                inCorner.isNotEmpty() -> maxOf(DSTheme.size.controlLg + space.xxl, cornerHeight + space.xl)
                                strip != null || stacks -> space.lg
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
            ) { CompositionLocalProvider(LocalDSOverPage provides true) { inCorner.forEach { it() } } }
        }
    }

    val player: @Composable () -> Unit = {
        strip?.let {
            CompositionLocalProvider(LocalDSStripMargin provides padX) {
                Box(clearAtRest, propagateMinConstraints = true) {
                    CompositionLocalProvider(LocalDSOverPage provides true) { InOrder(ordered, 5f, it) }
                }
            }
        }
    }

    val notice: @Composable () -> Unit = {
        // A floating control or a strip below already keeps clear of the system bar.
        val inset = if (inCorner.isEmpty() && strip == null && !floats.standLow(corners)) clear else Modifier.consumeWindowInsets(bottom)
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
        val room = if (besideBar == null) space.none else aside + DSTheme.component("fab").fabSide() + between
        if (bottomBar != null) {
            // One that rises stands on the keyboard and has no system bar under it.
            Box(if (kind.stays) Modifier else Modifier.consumeWindowInsets(ime), propagateMinConstraints = true) {
                CompositionLocalProvider(
                    LocalDSBesideBar provides room,
                    LocalDSBottomBarKind provides kind,
                ) { InOrder(ordered, 6f, bottomBar) }
            }
        }
    }

    var underStatusBar by remember { mutableStateOf(false) }
    val washReach = with(LocalDensity.current) { reachOfWash.on(header.pageHeight.toDp()).roundToPx() }
    val hasTopBar = topBar != null
    // A Top Bar gets its fill as soon as the page scrolls. Without one the wash itself moves away.
    val washShows by remember(scroll, hasTopBar, washReach) {
        derivedStateOf { if (hasTopBar) scroll.value == 0 else scroll.value < washReach / 2 }
    }
    if (wash != null) StatusBarIcons(wash.takeIf { underStatusBar && washShows })

    val barGround = barGround()
    val pageRadius = style.pageRadius(hasTopBar && barGround.isSurface, wash != null)
    val under = DSTheme.colors.ground(DSTheme.colors.surface)
    val round = dsShape(pageRadius).copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))
    val pageShape = if (pageRadius > 0.dp) Modifier.background(under).clip(round).background(color) else Modifier
    // A wash or a picture up to the top edge has that place.
    val statusFill = DSTheme.colors.bgSubtle.takeIf { style.option("statusFill") == "subtle" && wash == null && !header.isUsed }
    val swiped = remember { SwipedRows() }
    val fade = remember { PageFade() }
    val fadeOver = DSTheme.size.touch * 2
    val host = remember { SheetHost() }
    val covers = host.covers
    // The status bar's glyphs are light on the picture, which draws in the dark colours.
    if (header.isUsed) StatusBarIcons(Color.Black.takeIf { underStatusBar && !header.isPast })
    SideEffect {
        back.used = true
        host.hasPlaces = bottomBar != null && kind.stays && !besideSide
    }
    CompositionLocalProvider(
        LocalSwipedRows provides swiped,
        LocalDSFocusReturn provides back,
        LocalDSScreenColor provides color,
        LocalDSPageFade provides fade,
        LocalDSPageMargin provides padX,
        LocalDSEdgeShift provides padX - DSTheme.component("screenScaffold").space("padX"),
        LocalDSToEdge provides if (placement == DSScreenScaffoldPlacement.fill) 0.dp else padX,
        LocalDSCovered provides { 0 },
        LocalDSSheetHost provides host,
        LocalDSHeaderPlace provides header.takeIf { scrolls && placement != DSScreenScaffoldPlacement.fill },
        LocalDSWashed provides (wash != null),
        LocalDSContentColor provides DSTheme.colors.text,
        LocalDSStrongTitles provides true,
    ) {
        // The parts are in reading order, by which the focus goes on from what is taken away.
        Layout(
            contents =
                listOf(
                    {
                        if (topBar != null) {
                            Behind(covers) {
                                CompositionLocalProvider(
                                    LocalDSBarGround provides barGround,
                                    LocalDSBarPage provides scroll.takeIf { scrolls },
                                ) { InOrder(ordered, -2f, topBar) }
                            }
                        }
                    },
                    {
                        Behind(covers, pageShape) {
                            Box(propagateMinConstraints = true) {
                                if (placement == DSScreenScaffoldPlacement.fill) fills() else page()
                                fade.asked.lastOrNull()?.let {
                                    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                                        DSBottomFade(height = it.height, strength = it.strength)
                                    }
                                }
                            }
                        }
                    },
                    bar,
                    button,
                    { if (inCorner.isNotEmpty()) Behind(covers, content = control) },
                    { if (strip != null) Behind(covers, content = player) },
                    { if (message != null) Behind(covers, content = notice) },
                    { if (scrolls) Box(Modifier.scrollsWithKeys(stop)) },
                    {
                        if (kind.fadesBehind) Spacer(Modifier.fadesBehindBar(color, space.xxl))
                        if (kind.fadesOver) Spacer(Modifier.fadesOverBar(DSTheme.colors.bgSubtle))
                    },
                    { if (stacks) floats.top?.let { Behind(covers) { InPlace(-1f) { FloatingRow(remember { RowFields() }, padX, it) } } } },
                    { if (ordered) floats.start?.let { Behind(covers) { InPlace(1f, floats.attached(atEnd = false), it) } } },
                    {
                        if (stacks) {
                            floats.center?.let {
                                Behind(covers) {
                                    InPlace(2f) {
                                        CompositionLocalProvider(
                                            LocalDSDockInset provides padX,
                                            content = it,
                                        )
                                    }
                                }
                            }
                        }
                    },
                    {
                        if (stacks && corners.isNotEmpty()) {
                            Behind(covers) {
                                InPlace(3f, floats.attached(atEnd = true)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(space.md), horizontalAlignment = Alignment.End) {
                                        corners.forEach { it() }
                                    }
                                }
                            }
                        }
                    },
                    { if (stacks) floats.bar?.let { Behind(covers) { InPlace(4f) { FloatingRow(fields, padX, it) } } } },
                    { host.Sheet(onOpen = back::save, onClosed = back::restore) },
                    { if (header.isUsed) Behind(covers) { InOrder(true, -1.5f) { header.Bar() } } },
                    { if (statusFill != null) Spacer(Modifier.background(statusFill)) },
                ),
            modifier =
                modifier
                    .fillMaxSize()
                    .then(if (ordered || header.isUsed) Modifier.semantics { isTraversalGroup = true } else Modifier)
                    // Not so for a scaffold in a frame, or under something else.
                    .onGloballyPositioned { underStatusBar = it.fillsTop() }
                    .closesSwipedRow(swiped)
                    .then(back.modifier)
                    .background(color)
                    .topWash(wash, reachOfWash, scroll)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .onConsumedWindowInsetsChanged { bars.used = it }
                    .saysItsWidth(leastForAnything()),
        ) { parts, constraints ->
            val (tops, pages, bottoms, buttons, controls) = parts
            val (strips, notices, spots, fades) = parts.drop(STRIP)
            val (rows, starts, centers, ends, lows) = parts.drop(FLOATS)
            val sheets = parts[SHEET]
            val pinned = parts[HEADER].map { it.measure(Constraints(maxWidth = constraints.maxWidth, minWidth = constraints.maxWidth)) }
            val pinnedHeight = pinned.maxOfOrNull { it.height } ?: 0
            header.barHeight = pinnedHeight
            header.pageHeight = constraints.maxHeight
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
                    fadeOver = if (kind.fadesOver) fadeOver.roundToPx() else 0,
                )
            // The row under the Top Bar, clear of the status bar where there is none.
            val upper = rows.map { it.measure(Constraints(across, across, 0, height)) }
            val status = if (hasTopBar) 0 else (top.getTop(this) - bars.used.getTop(this)).coerceAtLeast(0)
            val statusHeight = (top.getTop(this) - bars.used.getTop(this)).coerceAtLeast(0)
            val statusGround = parts[STATUS].map { it.measure(Constraints.fixed(width, statusHeight)) }
            val upperTop = maxOf(headHeight + status, pinnedHeight) + space.sm.roundToPx()
            coveredTop.intValue = upper.maxOfOrNull { it.height + space.sm.roundToPx() } ?: 0
            header.top = coveredTop.intValue + status + (if (hasTopBar) space.md else space.xl).roundToPx()
            val single = Constraints(maxWidth = across, maxHeight = places.corner)
            val gap = space.sm.roundToPx()
            val first = starts.map { it.measure(single) }.firstOrNull()
            val inLine = first.takeIf { floats.startAtSide == null }
            val besideFirst = (across - (inLine?.let { it.width + gap } ?: 0)).coerceAtLeast(0)
            val last = ends.map { it.measure(single.copy(maxWidth = besideFirst)) }.firstOrNull()
            val middle = centers.map { it.measure(single) }.firstOrNull()
            val low = lows.map { it.measure(single.copy(minWidth = across)) }.firstOrNull()
            val typed = ime.getBottom(this) > bars.used.getBottom(this) && fields.hasAny
            val hasStrip = stripHeight > 0
            val below = if (bottomBar != null || hasStrip) 0 else (rest.getBottom(this) - bars.used.getBottom(this)).coerceAtLeast(0)
            val stack =
                FloatingStack(
                    floor = places.strip - below,
                    first = if (hasStrip) gap else space.lg.roundToPx(),
                    gap = gap,
                    bar = low?.height ?: 0,
                    start = if (floats.startAtSide == null) first?.height ?: 0 else 0,
                    center = middle?.height ?: 0,
                    end = last?.height ?: 0,
                    centerIsAbove = centerGoesAbove(inLine?.width ?: 0, middle?.width ?: 0, last?.width ?: 0, across, gap),
                    rise = if (typed) places.edge else null,
                )
            val edge = places.edge.takeIf { places.hasKeyboard }
            val stackTop = stack.top(edge)
            covered.intValue = maxOf(places.covered, stackTop?.let { places.pageEnd - it } ?: 0)
            val over = controls.map { it.measure(Constraints(maxWidth = width, maxHeight = places.corner)) }
            val overHeight = over.maxOfOrNull { it.height } ?: 0
            corner.isPlaced(over.firstOrNull(), places.over(overHeight), width, padX.roundToPx(), layoutDirection)
            val body = pages.map { it.measure(Constraints.fixed(width, places.page)) }
            // The highest of what stands at the bottom.
            val besideTop = places.barAtRest + (footHeight - (beside.maxOfOrNull { it.height } ?: 0)) / 2
            val lowest = minOf(places.message(minOf(places.strip - overHeight, besideTop)), stackTop ?: height)
            val messages =
                notices.map { it.measure(Constraints(maxWidth = width, maxHeight = (lowest - headHeight).coerceAtLeast(0))) }
            val fade = fades.map { it.measure(Constraints.fixed(width, places.fadeHeight.coerceAtLeast(0))) }
            val spot = spots.map { it.measure(Constraints.fixed(width, places.page)) }
            host.bar = height - places.barAtRest
            host.scrimEnd = if (barFloats) 0 else host.bar
            host.isUnderKeyboard = places.hides(places.barAtRest)
            val sheet = sheets.map { it.measure(Constraints.fixed(width, height)) }
            layout(width, height) {
                // The first to be placed is the first to get the focus, and still the topmost.
                head.forEach { it.place(0, 0, zIndex = 1f) }
                val side = padX.roundToPx()
                pinned.forEach { it.place(0, 0, zIndex = 1f) }
                upper.forEach { it.place(side, upperTop, zIndex = 1f) }
                statusGround.forEach { it.place(0, 0, zIndex = 1.5f) }
                body.forEach { it.place(0, headHeight) }

                fun Placeable?.placeIn(
                    x: Int,
                    y: Int,
                ) = this?.takeUnless { stack.hides(y, it.height, edge) }?.placeRelative(x, y, zIndex = 1f)
                val atSide = if (floats.edge == DSScreenScaffoldFloatingEdge.attached) 0 else side
                if (floats.startAtSide == null) {
                    first.placeIn(atSide, stack.startTop)
                } else {
                    val y = sidePlace(headHeight, places.barAtRest, first?.height ?: 0, statusBar = statusHeight)
                    if (!places.hides(y)) first?.placeRelative(atSide, y, zIndex = 1f)
                }
                middle.placeIn((width - (middle?.width ?: 0)) / 2, stack.centerTop)
                last.placeIn(width - atSide - (last?.width ?: 0), stack.endTop)
                if (low != null && (typed || !places.hides(stack.barTop))) low.place(side, stack.barTop, zIndex = 1f)
                if (!places.hides(places.bar)) fade.forEach { it.place(0, places.fade) }
                sheet.forEach { it.place(0, 0, zIndex = 2f) }
                // The bar stays in use over a sheet that stands above it.
                val barLayer = if (sheet.isEmpty()) 0f else 3f
                // What the keyboard covers is not placed, so that nothing in it can have the focus.
                if (!kind.stays || !places.hides(places.bar)) foot.forEach { it.place(0, places.bar, barLayer) }
                if (!places.hides(besideTop)) beside.forEach { it.placeRelative(width - it.width, besideTop, barLayer) }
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

/** The room under the foot of a `spread` page: its [own], or that of the [system]'s bar where that is taller. */
internal fun footRoom(
    own: Int,
    system: Int,
): Int = maxOf(own, system)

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

/** How far down a wash goes in a window this [page] high. */
internal fun DSScreenScaffoldWashReach.on(page: Dp): Dp =
    when (this) {
        DSScreenScaffoldWashReach.regular -> WASH_REGULAR
        DSScreenScaffoldWashReach.short -> WASH_SHORT
        DSScreenScaffoldWashReach.page -> page
    }

/**
 * The top of something [height] high at the side of a page: its middle is three fifths of the way from the Top Bar to the bottom bar.
 * The [topBar] counts from the top of the screen. On a page without one it starts under the [statusBar].
 */
internal fun sidePlace(
    topBar: Int,
    bottomBar: Int,
    height: Int,
    statusBar: Int = 0,
): Int {
    val top = maxOf(topBar, statusBar)
    return top + (bottomBar - top) * 3 / 5 - height / 2
}

/** The upper corners of the page. They show only under a Top Bar in the `surface` colour, and not on a wash. */
internal fun DSComponentStyle.pageRadius(
    underSurface: Boolean,
    isWashed: Boolean,
): Dp = if (underSurface && !isWashed) radius("pageRadius") else 0.dp

/** Whether the Top Bar of a scaffold is in the `surface` colour, which the bar says itself, since it may have a look. */
@Stable
internal class BarGround(
    isSurface: Boolean,
) {
    var isSurface by mutableStateOf(isSurface)
}

internal val LocalDSBarGround = staticCompositionLocalOf<BarGround?> { null }

@Composable
private fun barGround(): BarGround {
    val bar = DSTheme.component("topBar")
    return remember(bar) { BarGround(bar.option("fill") == "surface") }
}

/** [color] from the top edge down to nothing. It moves with [scroll]; read while drawing, so scrolling composes nothing. */
private fun Modifier.topWash(
    color: Color?,
    reachOfWash: DSScreenScaffoldWashReach,
    scroll: ScrollState,
): Modifier =
    if (color == null) {
        this
    } else {
        drawWithCache {
            val reach = reachOfWash.on(size.height.toDp()).toPx()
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

/** The page fading out to [color] above a docked bar, all of it gone at the bar's top edge. A sheet that stands on the bar lies over this. */
private fun Modifier.fadesOverBar(color: Color): Modifier =
    drawWithCache {
        val fade = Brush.verticalGradient(listOf(color.copy(alpha = 0f), color))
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

private val WASH_REGULAR = 320.dp
private val WASH_SHORT = 240.dp

/** Which of the scaffold's parts the strip is, and which the first of the floating places. */
private const val STRIP = 5
private const val FLOATS = 9
private const val SHEET = 14
private const val HEADER = 15
private const val STATUS = 16

/** What stands in the floating places beside `floating`. */
@Immutable
private class Floats(
    val start: (@Composable () -> Unit)?,
    val center: (@Composable () -> Unit)?,
    val bar: (@Composable () -> Unit)?,
    val top: (@Composable () -> Unit)?,
    val edge: DSScreenScaffoldFloatingEdge,
    place: DSScreenScaffoldStartPlace,
) {
    /** What stands at the side of the page and takes no part in the stack. */
    val startAtSide: (@Composable () -> Unit)? = start.takeIf { place == DSScreenScaffoldStartPlace.side }
    private val startInCorner = start.takeIf { startAtSide == null }

    val areUsed: Boolean
        get() = listOf(startInCorner, center, bar, top).any { it != null } || edge == DSScreenScaffoldFloatingEdge.attached

    /** Whether something of the stack, or in the [corners], is over the bottom of the page. */
    fun standLow(corners: List<Any>): Boolean = areUsed && (listOf(startInCorner, center, bar).any { it != null } || corners.isNotEmpty())

    /** The side of the screen that a button in a corner touches. One at the side of the page keeps its own corners. */
    fun attached(atEnd: Boolean): Boolean? =
        atEnd.takeIf { edge == DSScreenScaffoldFloatingEdge.attached && (atEnd || startAtSide == null) }
}

/** A part that a sheet [covers], or not. */
@Composable
private fun Behind(
    covers: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Box(modifier.behindSheet(covers), propagateMinConstraints = true) { content() }

/** A screen reader reaches [content] by its [index] and not by where it stands, which is lower than what comes after it for some. */
@Composable
private fun InOrder(
    isUsed: Boolean,
    index: Float,
    content: @Composable () -> Unit,
) {
    val order =
        Modifier.semantics {
            isTraversalGroup = true
            traversalIndex = index
        }
    Box(if (isUsed) order else Modifier, propagateMinConstraints = true) { content() }
}

/** What stands straight in a floating place, as the [index]th to be read, and at which side of the screen. */
@Composable
private fun InPlace(
    index: Float,
    attachedAtEnd: Boolean? = null,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalDSOverPage provides true, LocalDSAttachedAtEnd provides attachedAtEnd) {
    InOrder(true, index, content)
}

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
