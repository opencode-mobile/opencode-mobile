package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.lists.goesBelow
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSSnackbarTone { neutral, success, danger }

enum class DSSnackbarAction { none, button }

/** Where a snackbar is in its movement: `entering` and `leaving` are its two ends. */
enum class DSSnackbarState { entering, shown, leaving }

/** The bar itself, moving between its [state]s. To show one for a while over a screen, use `DSSnackbarHost`. */
@Composable
fun DSSnackbar(
    message: String,
    modifier: Modifier = Modifier,
    tone: DSSnackbarTone = DSSnackbarTone.neutral,
    action: DSSnackbarAction = DSSnackbarAction.none,
    actionLabel: String = "",
    onAction: () -> Unit = {},
    state: DSSnackbarState = DSSnackbarState.shown,
) {
    val pose =
        when (state) {
            DSSnackbarState.entering -> SnackbarPose(drop = 0.6f, opacity = 0.6f)
            DSSnackbarState.shown -> SnackbarPose.shown
            DSSnackbarState.leaving -> SnackbarPose(drop = 0.3f, opacity = 0.3f)
        }
    SnackbarBar(message, tone, actionLabel.takeIf { action == DSSnackbarAction.button }, onAction, pose, modifier)
}

/** How far down a snackbar sits, in its own heights, and how much of it shows. */
internal data class SnackbarPose(
    val drop: Float,
    val opacity: Float,
) {
    companion object {
        val shown = SnackbarPose(drop = 0f, opacity = 1f)
        val gone = SnackbarPose(drop = 0.6f, opacity = 0f)
    }
}

/** Draws a snackbar and animates it to [pose]. Only its action takes touches; [actionModifier] is for that button. */
@Composable
internal fun SnackbarBar(
    message: String,
    tone: DSSnackbarTone,
    actionLabel: String?,
    onAction: () -> Unit,
    pose: SnackbarPose,
    modifier: Modifier = Modifier,
    actionModifier: Modifier = Modifier,
) = CompositionLocalProvider(LocalDSGlassPlace provides DSGlassPlace.outside) {
    val style = DSTheme.component("snackbar")
    val space = DSTheme.space
    val messageTone = DSTone.of(tone.name)
    val word = style.option("fill")
    val fill = style.materialFill("material", dsFill(word, stroke = style.stroke("stroke")).asGround())
    val elevation = style.elevation("elevation")
    val drop = animateFloatAsState(pose.drop, DSTheme.motion.standardSpec(), label = "drop")
    val opacity = animateFloatAsState(pose.opacity, DSTheme.motion.standardSpec(), label = "opacity")

    DSContainer(
        fill = fill,
        shape = style.shape("radius"),
        modifier =
            modifier
                .semantics { announce(messageTone) }
                .graphicsLayer { translationY = size.height * drop.value }
                .fadedAsOne(elevation) { opacity.value },
        elevation = elevation,
    ) {
        Row(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .defaultMinSize(minHeight = DSTheme.size.controlLg)
                    .padding(horizontal = space.lg, vertical = space.sm),
            horizontalArrangement = Arrangement.spacedBy(space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tone != DSSnackbarTone.neutral) {
                DSContainer(dsFill("solid", messageTone), dsShape(DSTheme.shape.full)) {
                    Box(Modifier.size(DSTheme.size.iconLg), contentAlignment = Alignment.Center) {
                        val glyph = if (tone == DSSnackbarTone.success) DSGlyph.check else DSGlyph.close
                        DSGlyphMark(glyph, DSTheme.size.iconSm)
                    }
                }
            }
            MessageAndAction(message, inset = space.sm, modifier = Modifier.weight(1f, fill = false)) {
                actionLabel?.let { label ->
                    val content = if (word == "surface") DSTheme.colors.accentText else fill.content
                    val tertiary = dsFill(DSTheme.component("button").option("tertiaryFill")).copy(content = content)
                    MessageButton(label, onAction, tertiary, padX = space.sm, modifier = actionModifier.outset(end = space.sm))
                }
            }
        }
    }
}

/**
 * The [message] with its [action] at the end, or on a line below where the message would be left less than [leastMessage]. There
 * the action's label, which is [inset] from its edge, starts under the message.
 */
@Composable
private fun MessageAndAction(
    message: String,
    inset: Dp,
    modifier: Modifier,
    action: @Composable () -> Unit,
) {
    val between = DSTheme.space.md
    val roomy = DSTheme.size.touch * 2
    DSAskedLayout(
        contents = listOf({ DSLabel(message, DSTheme.type.body) }, action),
        modifier = modifier,
        narrowest = { parts -> parts.maxOf { it.firstOrNull()?.minIntrinsicWidth(Constraints.Infinity) ?: 0 } },
    ) { (texts, actions), constraints, take ->
        val gap = between.roundToPx()
        val words = texts.first()
        val side = actions.firstOrNull()
        val natural = side?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val whole = words.maxIntrinsicWidth(Constraints.Infinity)
        val least = leastMessage(words.minIntrinsicWidth(Constraints.Infinity), whole, roomy.roundToPx())
        val below = side != null && constraints.hasBoundedWidth && goesBelow(constraints.maxWidth, natural, gap, least)
        val edge = if (below) inset.roundToPx() else 0
        val button = side?.let { take(it, Constraints(maxWidth = constraints.maxWidth.plusInset(edge))) }
        val taken = if (button == null || below) 0 else button.width + gap
        val text = take(words, Constraints(maxWidth = constraints.maxWidth.plusInset(-taken).coerceAtLeast(0)))
        val height = if (below) text.height + (button?.height ?: 0) else maxOf(text.height, button?.height ?: 0)
        layout(if (below) maxOf(text.width, (button?.width ?: 0) - edge) else text.width + taken, height) {
            text.placeRelative(0, if (below) 0 else (height - text.height) / 2)
            if (below) {
                button?.placeRelative(-edge, height - button.height)
            } else {
                button?.placeRelative(text.width + gap, (height - button.height) / 2)
            }
        }
    }
}

/** This and [more], unless it is endless. */
private fun Int.plusInset(more: Int): Int = if (this == Constraints.Infinity) this else this + more

/** How narrow a message as wide as [whole] may get beside its action: its longest [word], or [roomy] when it is that long. */
internal fun leastMessage(
    word: Int,
    whole: Int,
    roomy: Int,
): Int = maxOf(word, minOf(whole, roomy))

/**
 * Fades the bar as one picture, so its shadow does not show through its fill. A plain alpha layer would cut that shadow
 * off at the bar's bounds.
 */
private fun Modifier.fadedAsOne(
    elevation: DSElevation,
    opacity: () -> Float,
): Modifier =
    drawWithContent {
        val alpha = opacity()
        if (alpha >= 1f) {
            drawContent()
        } else {
            val reach = (maxOf(elevation.x, elevation.y) + elevation.blur * 2).toPx()
            val canvas = drawContext.canvas
            canvas.saveLayer(Rect(-reach, -reach, size.width + reach, size.height + reach), Paint().apply { this.alpha = alpha })
            drawContent()
            canvas.restore()
        }
    }
