package dev.opencode.designsystem.components.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.data.OverlaidPicture
import dev.opencode.designsystem.components.data.PictureCorners
import dev.opencode.designsystem.components.layout.LocalDSScreenColor
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.components.layout.pageMargin
import dev.opencode.designsystem.components.overlays.behindSheet
import dev.opencode.designsystem.components.overlays.outsideTap
import dev.opencode.designsystem.components.primitives.LocalDSBareImage
import dev.opencode.designsystem.components.primitives.LocalDSImageFills
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOnTint
import dev.opencode.designsystem.draw.LocalDSOnPicture
import dev.opencode.designsystem.draw.OnPicture
import dev.opencode.designsystem.draw.holdFocus
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.draw.shade
import dev.opencode.designsystem.draw.tinted
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSMediaHeaderLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.WithSettings
import dev.opencode.designsystem.theme.dsShape
import kotlin.math.ceil

enum class DSMediaHeaderHeight { regular, short, tall }

enum class DSMediaHeaderTitlePlace { over, under }

/**
 * The first part of a page in place of a Top Bar: a [picture] from side to side and up to the top of the screen, which scrolls with the
 * page, usually a `DSImage`. Put it first in the content of a `DSScreenScaffold` that has no Top Bar and scrolls. [leading], a button
 * with its [leadingLabel], and [actions] stand on the picture and stay; once the picture has scrolled past them they are a Top Bar with
 * the [title].
 *
 * [avatar], [title] and [subtitle] stand on the picture or, with [titlePlace] `under`, are the first thing on the page, as they are when
 * they take too much of the picture. Where the style lets the picture run out into the page, [tint] is what it runs out into: a colour taken
 * from the picture, for the mode the page is in, as far as the words can be read on it. Outside a scaffold the bar stays on the picture; [scrolled] shows it as it is later.
 */
@Composable
fun DSMediaHeader(
    picture: @Composable () -> Unit,
    title: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    avatar: (@Composable () -> Unit)? = null,
    height: DSMediaHeaderHeight = DSMediaHeaderHeight.regular,
    titlePlace: DSMediaHeaderTitlePlace = DSMediaHeaderTitlePlace.over,
    leading: DSTopBarLeading = DSTopBarLeading.none,
    onLeading: () -> Unit = {},
    leadingLabel: String? = null,
    actions: List<DSBarItem> = emptyList(),
    scrolled: Boolean = false,
    look: DSMediaHeaderLook? = null,
    tint: Color? = null,
) {
    val style = DSTheme.component("mediaHeader", look)
    val place = LocalDSHeaderPlace.current
    val margin = pageMargin()
    val side = LocalDSToEdge.current
    val pageRadius = style.radius("pageRadius")
    val space = DSTheme.space
    var ownBar by remember { mutableIntStateOf(0) }
    val barHeight = with(LocalDensity.current) { (place?.barHeight ?: ownBar).toDp() }
    val density = LocalDensity.current
    val whole = LocalWindowInfo.current.containerSize.height
    val isPast = place?.isPast ?: scrolled
    val glyphSize = style.pictureGlyph()
    val bar: @Composable () -> Unit = { HeaderBar(isPast, title, leading, onLeading, leadingLabel, actions, glyphSize) }
    place?.Show(bar)

    val hasWords = title != null || subtitle != null || avatar != null
    val over = titlePlace == DSMediaHeaderTitlePlace.over
    val runsOut = style.option("foot") == "page" && pageRadius == 0.dp
    val ground = LocalDSScreenColor.current ?: DSTheme.colors.bg
    val tinted = if (runsOut && tint != null) DSTheme.colors.headerTint(tint) else null
    val tintReach = DSTheme.size.touch * TINT_TOUCHES
    val tallest = style.sizeBetween("height") ?: TALLEST_REGULAR
    val centered = style.option("titleAlign") == "center"
    val words: @Composable (Boolean) -> Unit = { avatarStandsOut ->
        HeaderWords(
            title = title,
            titleType = style.text("titleText"),
            subtitle = subtitle,
            subtitleType = style.text("subtitleText"),
            avatar = avatar,
            avatarStandsOut = avatarStandsOut,
            centered = centered,
            subtitleAbove = style.option("subtitlePlace") == "above",
        )
    }
    val least = DSTheme.size.touch * 3
    // It reaches over the page's margin and over the room at its top.
    val measurer = rememberTextMeasurer()
    val longest: Density.() -> Int = {
        val words = listOf(title to style.text("titleText"), subtitle to style.text("subtitleText"))
        val widths = words.map { (text, type) -> text?.let { measurer.measure(it, type.text).multiParagraph.minIntrinsicWidth } ?: 0f }
        maxOf(ceil(widths.max()).toInt() + 2 * (margin - side).roundToPx(), least.roundToPx())
    }
    BoxWithConstraints(modifier.saysItsWidth(longest).reachesOut(side) { place?.top ?: 0 }) {
        // Asked in here, where the scaffold has measured itself.
        val window = with(density) { (place?.pageHeight ?: whole).toDp() }
        val tall = height.on(maxWidth, window, tallest)
        Column(if (tinted == null) Modifier else Modifier.tintBelow(tinted, tall, tintReach)) {
            Box {
                OverlaidPicture(
                    picture = {
                        Box(
                            Modifier.fillMaxWidth().height(tall).clipToBounds().onGloballyPositioned {
                                place?.pictureEnd = it.positionInWindow().y + it.size.height
                            },
                            propagateMinConstraints = true,
                        ) { CompositionLocalProvider(LocalDSBareImage provides true, LocalDSImageFills provides true, content = picture) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    // On a picture that runs out into the page the words are the page's own.
                    dark = !runsOut || DSTheme.isDark,
                    fades = true,
                    atTop = false,
                    padX = margin,
                    padTop = space.none,
                    padBottom = space.lg + pageRadius,
                    corners = PictureCorners(),
                    words = if (over && hasWords) ({ words(false) }) else null,
                    indicator = null,
                    outside = margin,
                    topRoom = barHeight,
                    runsInto = (tinted ?: ground).takeIf { runsOut },
                    shade = tinted?.shade(),
                )
                if (pageRadius > 0.dp) {
                    val flat = CornerSize(0.dp)
                    val upper = dsShape(pageRadius).copy(bottomStart = flat, bottomEnd = flat)
                    Spacer(
                        Modifier
                            .padding(top = (tall - pageRadius).coerceAtLeast(0.dp))
                            .fillMaxWidth()
                            .height(pageRadius)
                            .background(ground, upper),
                    )
                }
            }
            if (!over && hasWords) {
                Box(Modifier.padding(horizontal = margin).padding(top = if (avatar == null) space.lg else space.none)) { words(true) }
            }
        }
        if (place == null) Box(Modifier.onSizeChanged { ownBar = it.height }) { bar() }
    }
}

/** The glyph of the buttons on the picture: that of a compact Icon Button, or what the style sets. */
@Composable
internal fun DSComponentStyle.pictureGlyph(): Dp =
    option("actionGlyph").takeIf { it != "auto" }?.let { DSTheme.size[it] } ?: DSTheme.size.iconSm

/** What a [tint] makes of the page's colour: the words are read on it, and `text` on its shade over any picture. */
internal fun DSColors.headerTint(tint: Color): Color =
    tinted(tint, on = listOf(DSOnTint(text), DSOnTint(textMuted)), shaded = listOf(DSOnTint(text)))

/** From where to where a tint runs out into the page, from the top of the header: from the picture's own edge, wherever the words are. */
internal fun tintSpan(
    picture: Float,
    reach: Float,
): ClosedFloatingPointRange<Float> = picture..picture + reach

/** [tint] running out into the page under a [picture] this high, behind what stands there. */
private fun Modifier.tintBelow(
    tint: Color,
    picture: Dp,
    reach: Dp,
): Modifier =
    drawBehind {
        val span = tintSpan(picture.toPx(), reach.toPx())
        val fade = Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0f)), span.start, span.endInclusive)
        drawRect(fade, Offset(0f, span.start), Size(size.width, span.endInclusive - span.start))
    }

/** A word that is wider than the page breaks at any letter and without a hyphen, whatever the style's font would do. */
internal fun DSTypeRole.breaksInside(): DSTypeRole =
    DSTypeRole(text.copy(lineBreak = LineBreak.Simple, hyphens = Hyphens.None), family, uppercase)

/** How tall the picture is on a page this [width] wide in a window this [window] high. */
internal fun DSMediaHeaderHeight.on(
    width: Dp,
    window: Dp,
    tallest: Dp = TALLEST_REGULAR,
): Dp {
    if (width >= MEDIUM) return minOf(ON_WIDE, window * MOST_OF_WINDOW)
    val own =
        when (this) {
            DSMediaHeaderHeight.regular -> minOf(width, tallest)
            DSMediaHeaderHeight.short -> width * SHORT
            DSMediaHeaderHeight.tall -> width * TALL
        }
    return minOf(own, window * MOST_OF_WINDOW)
}

/** The [avatar], the title and the subtitle, in that order or with the subtitle before the title, which is read first all the same. */
@Composable
private fun HeaderWords(
    title: String?,
    titleType: DSTypeRole,
    subtitle: String?,
    subtitleType: DSTypeRole,
    avatar: (@Composable () -> Unit)?,
    avatarStandsOut: Boolean,
    centered: Boolean,
    subtitleAbove: Boolean,
) {
    val colors = DSTheme.colors
    val align = if (centered) TextAlign.Center else TextAlign.Start
    val smaller: @Composable () -> Unit = {
        val color = if (LocalDSOnPicture.current) colors.text else colors.textMuted
        subtitle?.let { DSLabel(it, subtitleType.breaksInside(), Modifier.semantics { traversalIndex = 1f }, color = color, align = align) }
    }
    Column(
        Modifier.then(if (centered) Modifier.fillMaxWidth() else Modifier).semantics { isTraversalGroup = true },
        Arrangement.spacedBy(DSTheme.space.sm),
        if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        avatar?.let { Box(if (avatarStandsOut) Modifier.halfAbove() else Modifier) { it() } }
        if (subtitleAbove) smaller()
        title?.let { DSLabel(it, titleType.breaksInside(), Modifier.semantics { heading() }, color = colors.text, align = align) }
        if (!subtitleAbove) smaller()
    }
}

/** The buttons on the picture and, once the page [isPast] it, the style's own Top Bar in their place. The focus stays on the same button. */
@Composable
private fun HeaderBar(
    isPast: Boolean,
    title: String?,
    leading: DSTopBarLeading,
    onLeading: () -> Unit,
    leadingLabel: String?,
    actions: List<DSBarItem>,
    /** Of the glyphs on the picture. */
    glyphSize: Dp,
) {
    val focus = remember { HeaderFocus() }
    val shown by animateFloatAsState(if (isPast) 1f else 0f, DSTheme.motion.quickSpec(), label = "header")
    LaunchedEffect(isPast) { focus.goTo(isPast) }
    Box {
        Box(Modifier.barLayer(isOn = !isPast) { 1f - shown }) {
            OnPicture(dark = true) {
                WithSettings("topBar", ON_PICTURE) {
                    CompositionLocalProvider(
                        LocalDSBarGlyph provides glyphSize,
                        LocalDSHeaderButton provides { focus.Place(false, LEADING, it) },
                    ) {
                        DSTopBar(
                            title = null,
                            leading = leading,
                            onLeading = onLeading,
                            leadingLabel = leadingLabel,
                            leadingEmphasis = DSIconButtonEmphasis.secondary,
                            leadingLook = DSIconButtonLook.onPicture,
                            actions = actions.mapIndexed { index, item -> item.inHeader(true) { focus.Place(false, index, it) } },
                        )
                    }
                }
            }
        }
        val ground = LocalDSScreenColor.current ?: DSTheme.colors.bg
        val solid = if (isPast) Modifier.outsideTap {} else Modifier
        Box(Modifier.barLayer(isOn = isPast) { shown }.background(ground).then(solid)) {
            CompositionLocalProvider(LocalDSHeaderButton provides { focus.Place(true, LEADING, it) }) {
                DSTopBar(
                    title = title,
                    leading = leading,
                    onLeading = onLeading,
                    leadingLabel = leadingLabel,
                    actions = actions.mapIndexed { index, item -> item.inHeader(false) { focus.Place(true, index, it) } },
                    scrolled = true,
                )
            }
        }
    }
}

/** The action as a Media Header draws it, [onPicture] or in its Top Bar, inside [around]. */
private fun DSBarItem.inHeader(
    onPicture: Boolean,
    around: @Composable (@Composable () -> Unit) -> Unit,
): DSBarItem {
    if (this !is DSBarAction) return this
    val item = this
    return DSBarAction(
        glyph = glyph,
        label = label,
        emphasis = if (onPicture) DSIconButtonEmphasis.secondary else emphasis,
        enabled = enabled,
        badge = badge,
        look = if (onPicture) DSIconButtonLook.onPicture else look,
        anchor = { button -> around { item.anchor(button) } },
        badgeContent = badgeContent,
        badgePlace = badgePlace,
        onClick = onClick,
    )
}

/** One of the two bars. The one that is not [isOn] takes no focus and is not read, and is gone once it does not show. */
private fun Modifier.barLayer(
    isOn: Boolean,
    alpha: () -> Float,
): Modifier =
    zIndex(if (isOn) 1f else 0f)
        .behindSheet(!isOn)
        .layout { measurable, constraints ->
            val content = measurable.measure(constraints)
            layout(content.width, content.height) {
                if (isOn || alpha() > 0f) content.placeWithLayer(0, 0) { this.alpha = alpha().coerceIn(0f, 1f) }
            }
        }

/** Which button of the two bars has the focus. */
private class HeaderFocus {
    private val requesters = mutableMapOf<Pair<Boolean, Int>, FocusRequester>()
    private var at: Pair<Boolean, Int>? = null

    @Composable
    fun Place(
        isPast: Boolean,
        index: Int,
        button: @Composable () -> Unit,
    ) {
        val key = isPast to index
        val requester = remember(key) { requesters.getOrPut(key) { FocusRequester() } }
        Box(
            Modifier
                .onFocusChanged {
                    if (it.hasFocus) {
                        at = key
                    } else if (at == key) {
                        at = null
                    }
                }.focusRequester(requester)
                .focusGroup()
                // As wide in both bars, so that a glyph stays where it is when the bar has no circles.
                .widthIn(min = DSTheme.component("topBar").size("actionSize")),
            contentAlignment = Alignment.Center,
        ) { button() }
    }

    suspend fun goTo(isPast: Boolean) {
        val to = isPast to (at ?: return).second
        val requester = requesters[to] ?: return
        if (at != to) holdFocus({ at == to }) { requester.requestFocus() }
    }
}

/**
 * Where a scaffold keeps the bar of a Media Header, which stays while the picture scrolls away under it. Positions are in pixels, down
 * the window.
 */
@Stable
internal class HeaderPlace {
    private var bar by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var barEnd by mutableFloatStateOf(0f)
    var barHeight by mutableIntStateOf(0)
    var pageHeight by mutableIntStateOf(0)
    var pictureEnd by mutableFloatStateOf(Float.POSITIVE_INFINITY)

    /** The room that the page keeps above its first part. */
    var top by mutableIntStateOf(0)

    val isUsed: Boolean get() = bar != null

    /** Whether the picture has gone under the bar. */
    val isPast: Boolean by derivedStateOf { pictureEnd <= barEnd + 0.5f }

    @Composable
    fun Show(content: @Composable () -> Unit) {
        SideEffect { bar = content }
        DisposableEffect(this) {
            onDispose {
                bar = null
                pictureEnd = Float.POSITIVE_INFINITY
            }
        }
    }

    @Composable
    fun Bar() {
        bar?.let { Box(Modifier.onGloballyPositioned { barEnd = it.positionInWindow().y + it.size.height }) { it() } }
    }
}

internal val LocalDSHeaderPlace = staticCompositionLocalOf<HeaderPlace?> { null }

/** The size of the glyphs of a Top Bar's icon buttons where its place says it and not the style. */
internal val LocalDSBarGlyph = staticCompositionLocalOf<Dp?> { null }

/** Goes round the leading button of a Top Bar that belongs to a Media Header, whose title the page has already. Null in any other. */
internal val LocalDSHeaderButton = staticCompositionLocalOf<(@Composable (@Composable () -> Unit) -> Unit)?> { null }

/** Wider than its place by [side] at both sides, and higher by [top]. */
private fun Modifier.reachesOut(
    side: Dp,
    top: () -> Int,
): Modifier =
    layout { measurable, constraints ->
        val out = side.roundToPx()
        val above = top()
        val content = measurable.measure(Constraints.fixedWidth(constraints.maxWidth + 2 * out))
        layout(constraints.maxWidth, (content.height - above).coerceAtLeast(0)) { content.place(-out, -above) }
    }

/** Stands with its upper half over what is above it. */
private fun Modifier.halfAbove(): Modifier =
    layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        val half = content.height / 2
        layout(content.width, content.height - half) { content.place(0, -half) }
    }

/** The bar on the picture: round buttons on their own, and nothing else. */
private val ON_PICTURE =
    mapOf(
        "fill" to "transparent",
        "ruleAlways" to "false",
        "actionFill" to "tonal",
        "actionGroup" to "separate",
        "actionMaterial" to "solid",
        "actionStroke" to "none",
    )

/** How far a tint reaches into the page, in times `touch`. */
private const val TINT_TOUCHES = 3

private const val LEADING = -1
private const val SHORT = 0.56f
private const val TALL = 1.25f
private const val MOST_OF_WINDOW = 0.6f
private val TALLEST_REGULAR = 400.dp
private val MEDIUM = 600.dp
private val ON_WIDE = 320.dp
