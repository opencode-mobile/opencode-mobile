package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.IconButtonFrame
import dev.opencode.designsystem.components.feedback.ProgressTrack
import dev.opencode.designsystem.components.layout.LocalDSStripMargin
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.LocalDSBareImage
import dev.opencode.designsystem.components.primitives.LocalDSImageShape
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOnTint
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.claimFocus
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.draw.tinted
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.trackThickness
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

/** The colour of an action: `accent` is for one that is on, such as Saved. Its glyph and its label say so too. */
enum class DSMiniPlayerActionTone { default, accent }

/** One icon button of a [DSMiniPlayer]. */
@Immutable
class DSMiniPlayerAction(
    val glyph: DSGlyph,
    val label: String,
    val glyphFill: DSIconFill = DSIconFill.outline,
    val tone: DSMiniPlayerActionTone = DSMiniPlayerActionTone.default,
    val onClick: () -> Unit,
)

/**
 * What is playing, on a strip above the bottom bar: put it in the `strip` slot of a `DSScreenScaffold`. A tap on it outside its
 * one to three [actions] runs [onClick]. The last action is the main one: the others give way to the words when there is little
 * room. A screen reader reads the title and the subtitle, or [accessibilityLabel] in their place, then the actions and the
 * [progress], a fraction from 0 to 1. Without one there is no bar.
 *
 * [tint] is a colour taken from the picture, for the mode the page is in. It is the ground of the strip as far as the words can be read on
 * it: the rest is the page's own colour.
 */
@Composable
fun DSMiniPlayer(
    source: Painter?,
    title: String,
    actions: List<DSMiniPlayerAction>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    progress: Float? = null,
    accessibilityLabel: String? = null,
    tint: Color? = null,
) {
    val style = DSTheme.component("miniPlayer")
    val hasAccent = actions.any { it.tone == DSMiniPlayerActionTone.accent }
    val fill = style.stripFill(tint, hasAccent)
    val subtitleColor =
        when {
            tint != null -> DSTheme.colors.text.copy(alpha = ON_TINT)
            style.option("fill") == "inverse" -> fill.faded()
            else -> DSTheme.colors.textMuted
        }
    // On inverse and on glass nothing vouches for the colour.
    val lit = DSTheme.colors.accentText.takeIf { fill.showsAccent(style.option("fill") == "inverse" && tint == null) }
    val name = accessibilityLabel ?: listOfNotNull(title, subtitle?.ifEmpty { null }).joinToString()
    // The scaffold's strip is as wide as the page's content.
    val reach = LocalDSStripMargin.current?.let { it - style.space("inset") } ?: 0.dp
    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = style.shape("radius"),
        modifier =
            Modifier.outset(start = reach, end = reach).then(modifier).semantics {
                contentDescription = name
                isTraversalGroup = true
            },
        elevation = style.elevation("elevation"),
        press = rememberDSPress(),
    ) {
        // What holds the strip pressed or focused does not hold what is in it.
        DSForcedState(DSInteractionState.enabled) {
            Strip(source, title, subtitle, actions, style, subtitleColor, lit)
            progress?.let { PlayerProgress(it, title, style) }
        }
    }
}

/** The ground of the strip: the style's, or what a [tint] makes of the page's colour, on which one that is on [hasAccent] too. */
@Composable
internal fun DSComponentStyle.stripFill(
    tint: Color?,
    hasAccent: Boolean,
): DSFill {
    val stroke = stroke("stroke")
    if (tint == null) return materialFill("material", dsFill(option("fill"), stroke = stroke).asGround())
    val colors = DSTheme.colors
    val on = listOfNotNull(DSOnTint(colors.text.copy(alpha = ON_TINT)), DSOnTint(colors.accentText, MARK).takeIf { hasAccent })
    return DSFill(colors.tinted(tint, on), colors.text, colors.border, stroke)
}

internal fun DSFill.showsAccent(isInverse: Boolean): Boolean = !isInverse && material == DSFillMaterial.solid

private fun DSFill.faded(): Color = content.copy(alpha = content.alpha * INVERSE_MUTED)

@Composable
private fun Strip(
    source: Painter?,
    title: String,
    subtitle: String?,
    actions: List<DSMiniPlayerAction>,
    style: DSComponentStyle,
    subtitleColor: Color,
    accent: Color?,
) {
    val picture = style.size("pictureSize")
    val padding = style.space("padding")
    val gap = style.space("gap")
    val side = style.size("actionSize")
    val shown = remember { ShownActions() }
    Layout(
        contents =
            listOf(
                { Picture(source, picture, style) },
                { DSLabel(title, style.text("titleText"), Modifier.clearAndSetSemantics {}, maxLines = 1) },
                {
                    if (!subtitle.isNullOrEmpty()) {
                        DSLabel(subtitle, style.text("subtitleText"), Modifier.clearAndSetSemantics {}, subtitleColor, maxLines = 1)
                    }
                },
                { Actions(actions, side, shown, accent) },
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(picture + padding * 2)
                // The picture, the least words and the main action.
                .saysItsWidth(picture + (padding + gap) * 2 + LEAST_WORDS + if (actions.isEmpty()) 0.dp else side),
    ) { (pictures, titles, subtitles, buttons), constraints ->
        val any = Constraints()
        val cover = pictures.first().measure(any)
        val controls = buttons.map { it.measure(any) }
        val edge = padding.roundToPx()
        val apart = gap.roundToPx()
        val across = controls.firstOrNull()?.width ?: 0
        val taken = 2 * edge + cover.width + 2 * apart
        val natural = taken + (titles + subtitles).maxOf { it.maxIntrinsicWidth(constraints.maxHeight) } + across * controls.size
        val wide = if (constraints.hasBoundedWidth) constraints.maxWidth else natural
        // What the words and the actions share.
        val room = (wide - taken).coerceAtLeast(0)
        val kept = keptActions(controls.size, room, across, LEAST_WORDS.roundToPx())
        val words = Constraints(maxWidth = (room - across * kept.size).coerceAtLeast(0))
        val name = titles.first().measure(words)
        val second = subtitles.firstOrNull()?.measure(words)
        val high = constraints.maxHeight
        layout(wide, high) {
            // Not while only the intrinsic size is asked for.
            shown.count = kept.size
            cover.placeRelative(edge, (high - cover.height) / 2)
            val start = edge + cover.width + apart
            val under = second?.takeIf { name.height + it.height <= high }
            val top = (high - name.height - (under?.height ?: 0)) / 2
            name.placeRelative(start, top)
            under?.placeRelative(start, top + name.height)
            kept.forEachIndexed { place, index ->
                val button = controls[index]
                button.placeRelative(wide - edge - across * (kept.size - place), (high - button.height) / 2)
            }
        }
    }
}

@Composable
private fun Picture(
    source: Painter?,
    size: Dp,
    style: DSComponentStyle,
) = CompositionLocalProvider(LocalDSBareImage provides true, LocalDSImageShape provides style.shape("pictureRadius")) {
    DSImage(source, accessibilityLabel = null, modifier = Modifier.width(size))
}

/** How many actions have room, written while placing them, and which one has keyboard focus. */
@Stable
private class ShownActions {
    var count by mutableIntStateOf(0)
    var focused = -1
}

@Composable
private fun Actions(
    actions: List<DSMiniPlayerAction>,
    side: Dp,
    shown: ShownActions,
    /** The colour of one that is on, null where it is drawn as the others. */
    accent: Color?,
) {
    val main = remember { FocusRequester() }
    LaunchedEffect(shown, actions.size) {
        snapshotFlow { shown.count }.collect { count ->
            if (shown.focused in (count - 1).coerceAtLeast(0) until actions.lastIndex) {
                claimFocus()
                main.requestFocus()
            }
        }
    }
    actions.forEachIndexed { index, action ->
        key(index) {
            val last = if (index == actions.lastIndex) Modifier.focusRequester(main) else Modifier
            val ink = accent?.takeIf { action.tone == DSMiniPlayerActionTone.accent } ?: LocalDSContentColor.current
            IconButtonFrame(
                accessibilityLabel = action.label,
                onClick = action.onClick,
                fill = dsFill("ghost").copy(content = ink),
                shape = DSTheme.component("iconButton").shape("radius"),
                side = side,
                elevation = DSTheme.elevation.none,
                press = rememberDSPress(),
                modifier =
                    last.onFocusChanged {
                        if (it.isFocused) {
                            shown.focused = index
                        } else if (shown.focused == index) {
                            shown.focused = -1
                        }
                    },
            ) { DSGlyphMark(action.glyph, DSTheme.size.iconMd, solid = action.glyphFill == DSIconFill.solid) }
        }
    }
}

/**
 * Which of [count] actions, each [side] wide, show in the [room] they share with the words, which keep [words]. They go from the
 * end, except the last one, which always stays.
 */
internal fun keptActions(
    count: Int,
    room: Int,
    side: Int,
    words: Int,
): List<Int> {
    if (count == 0) return emptyList()
    val kept = (count downTo 2).firstOrNull { room - side * it >= words } ?: 1
    return (0 until kept - 1) + (count - 1)
}

/** The bar over the strip's edge. It is read after the actions, as an element of its own. */
@Composable
private fun BoxScope.PlayerProgress(
    value: Float,
    label: String,
    style: DSComponentStyle,
) {
    val place = style.option("progress")
    val inset = place == "inset"
    val bar = DSTheme.component("progressBar")
    // A whole edge is cut off by the strip's corners, inside its line.
    val stroke = style.stroke("stroke")
    val inside = Modifier.padding(stroke).clip(dsShape((style.radius("radius") - stroke).coerceAtLeast(0.dp)))
    Box(
        modifier = Modifier.matchParentSize().then(if (inset) Modifier.padding(horizontal = style.space("padding")) else inside),
        contentAlignment = if (place == "top") Alignment.TopCenter else Alignment.BottomCenter,
    ) {
        ProgressTrack(
            value = value,
            modifier = Modifier.semantics(mergeDescendants = true) { traversalIndex = 1f },
            barColor = DSTheme.colors.tone(DSTone.of(style.option("progressColor"))).solid,
            shape = if (inset) bar.shape("radius") else RectangleShape,
            thickness = if (style.option("progressTrack") == "line") DSTheme.stroke.thick else bar.trackThickness(),
            accessibilityLabel = label,
        )
    }
}

/** The width the words keep. */
private val LEAST_WORDS = 96.dp

/** How much of the text colour a subtitle has on a tint. */
private const val ON_TINT = 0.8f

/** The least contrast of a glyph with what is behind it. */
private const val MARK = 3f

/** How much of the content colour a subtitle has on `inverse`. */
private const val INVERSE_MUTED = 0.7f
