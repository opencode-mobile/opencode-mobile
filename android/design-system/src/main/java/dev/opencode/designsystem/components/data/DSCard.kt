package dev.opencode.designsystem.components.data

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.LocalDSRowGround
import dev.opencode.designsystem.components.lists.lineOnEdge
import dev.opencode.designsystem.components.primitives.LocalDSBareImage
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.LocalDSCarouselItem
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.blockPlace
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.inside
import dev.opencode.designsystem.draw.keepsStrongTitles
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSStrongTitles

enum class DSCardEmphasis { plain, raised, tonal }

enum class DSCardMedia { none, top }

/**
 * A block of related content, as wide as its parent allows. With [onClick] the whole card is pressable, and buttons in
 * [actions] stay buttons of their own.
 *
 * [content] is free space between the [body] and the [actions].
 *
 * It fills an item of a `DSCarousel` whose items are as tall as each other.
 *
 * `strokePlace` says whether the line lies `over` the edge, cutting what reaches it, or half on each side of the `edge`.
 *
 * [mediaContent] shows with [DSCardMedia.top], at the card's full width; without it the card draws a placeholder.
 */
@Composable
fun DSCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    body: String? = null,
    emphasis: DSCardEmphasis = DSCardEmphasis.plain,
    media: DSCardMedia = DSCardMedia.none,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    mediaContent: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    look: DSCardLook? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val style = DSTheme.component("card", look)
    val stroke = style.stroke("stroke")
    val fill =
        when (emphasis) {
            DSCardEmphasis.plain -> dsFill(style.option("fill"), stroke = stroke)
            DSCardEmphasis.raised -> dsFill("raised", stroke = stroke)
            DSCardEmphasis.tonal -> dsFill("tonal", stroke = stroke)
        }.asGround().copy(dashed = style.option("line") == "dashed")
    val place = Modifier.blockPlace(style.space("outset"))
    val item = LocalDSCarouselItem.current.inside
    val elevation = if (emphasis == DSCardEmphasis.raised) style.elevation("elevation") else DSTheme.elevation.none
    val shape = style.shape("radius")
    val titleInk = fill.cardTitleInk()
    val hasMedia = media == DSCardMedia.top
    // A picture reaches the edge of the card, and the line lies over it.
    val strokePlace = if (hasMedia && style.option("strokePlace") == "edge") "over" else style.option("strokePlace")
    val onEdge = strokePlace == "edge"
    val clips = hasMedia || strokePlace == "over"
    val drawnFill = if (onEdge) fill.copy(borderWidth = 0.dp) else fill
    val slotGap = style.sizeBetween("slotGap")?.let { (it - DSTheme.space.xs).coerceAtLeast(0.dp) } ?: DSTheme.space.xs
    val padding =
        Modifier.padding(
            horizontal = style.sizeBetween("padX") ?: style.space("pad"),
            vertical = style.sizeBetween("padY") ?: style.space("pad"),
        )
    val inside: @Composable () -> Unit = {
        OutOfBubble {
            CompositionLocalProvider(LocalDSCarouselItem provides item) {
                Column(Modifier.fillMaxWidth()) {
                    if (hasMedia) CardMedia(fill, mediaContent)
                    Column(
                        modifier = padding,
                        verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
                    ) {
                        title?.let {
                            DSLabel(
                                it,
                                DSTheme.type.heading,
                                if (onClick == null) Modifier.semantics { heading() } else Modifier,
                                color = titleInk,
                            )
                        }
                        body?.let { DSLabel(it, DSTheme.type.body, color = DSTheme.colors.textMuted) }
                        content?.let {
                            val gap = if (title == null && body == null) DSTheme.space.none else slotGap
                            Box(Modifier.fillMaxWidth().padding(top = gap).then(if (enabled) Modifier else Modifier.inert())) {
                                CompositionLocalProvider(LocalDSRowGround provides fill.background, content = it)
                            }
                        }
                        actions?.let { CardActions(enabled, it) }
                    }
                }
            }
        }
    }
    if (onClick == null) {
        DSContainer(
            fill = drawnFill,
            shape = shape,
            modifier =
                modifier
                    .then(place)
                    .fillMaxWidth()
                    .then(if (enabled) Modifier else Modifier.semantics { disabled() })
                    .dsDisabled(!enabled),
            elevation = elevation,
            clipContent = clips,
        ) {
            inside()
            if (onEdge) Spacer(Modifier.matchParentSize().lineOnEdge(fill, shape))
        }
    } else {
        DSPressable(
            onClick = onClick,
            fill = drawnFill,
            shape = shape,
            modifier = modifier.then(place).fillMaxWidth(),
            elevation = elevation,
            press = rememberDSPress(enabled),
            contentAlignment = Alignment.TopStart,
            clipContent = clips,
        ) {
            inside()
            if (onEdge) Spacer(Modifier.matchParentSize().lineOnEdge(fill, shape))
        }
    }
}

/** The colour of a title on this fill of a card. It is as strong on one that can be pressed as on any other, though that is a button. */
@Composable
internal fun DSFill.cardTitleInk(): Color =
    if (LocalDSStrongTitles.current && keepsStrongTitles(DSTheme.colors)) DSTheme.colors.textStrong else content

/** The media area and the line below it, which continues the card's border. */
@Composable
private fun CardMedia(
    fill: DSFill,
    content: (@Composable () -> Unit)?,
) {
    if (content == null) {
        val placeholder = DSTheme.colors
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(PLACEHOLDER_RATIO).background(placeholder.accentSoft),
            contentAlignment = Alignment.Center,
        ) { DSGlyphMark(DSGlyph.image, DSTheme.size.iconLg, color = placeholder.onAccentSoft) }
    } else {
        CompositionLocalProvider(LocalDSBareImage provides true) {
            Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { content() }
        }
    }
    if (fill.borderWidth > 0.dp) Spacer(Modifier.fillMaxWidth().height(fill.borderWidth).background(fill.border))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardActions(
    enabled: Boolean,
    actions: @Composable () -> Unit,
) {
    FlowRow(
        modifier = Modifier.padding(top = DSTheme.space.sm).then(if (enabled) Modifier else Modifier.inert()),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    ) { actions() }
}

/** Takes touch, keyboard focus and screen readers away from everything inside. */
private fun Modifier.inert(): Modifier =
    clearAndSetSemantics {}
        .focusProperties { canFocus = false }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }

private const val PLACEHOLDER_RATIO = 5f / 2f
