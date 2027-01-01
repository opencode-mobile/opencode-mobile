package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.goesBelow
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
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
import dev.opencode.designsystem.draw.ownShadow
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSSnackbarTone { neutral, success, danger }

enum class DSSnackbarAction { none, button }

/** Where a snackbar is in its movement: `entering` and `leaving` are its two ends. */
enum class DSSnackbarState { entering, shown, leaving }

/**
 * The bar itself, moving between its [state]s. To show one for a while over a screen, use `DSSnackbarHost`. [detail] is a second line, cut
 * at its end, and [actionContent] is drawn in place of the button. [onHeightChange] hears how far the bar reaches above the foot of its
 * place, the room that [modifier] gives it included, and 0 once it leaves.
 */
@Composable
fun DSSnackbar(
    message: String,
    modifier: Modifier = Modifier,
    tone: DSSnackbarTone = DSSnackbarTone.neutral,
    action: DSSnackbarAction = DSSnackbarAction.none,
    actionLabel: String = "",
    onAction: () -> Unit = {},
    state: DSSnackbarState = DSSnackbarState.shown,
    detail: String = "",
    actionContent: (@Composable () -> Unit)? = null,
    onHeightChange: (Dp) -> Unit = {},
) {
    val pose =
        when (state) {
            DSSnackbarState.entering -> SnackbarPose(way = 1f, opacity = 0.6f)
            DSSnackbarState.shown -> SnackbarPose.shown
            DSSnackbarState.leaving -> SnackbarPose(way = 0.5f, opacity = 0.3f)
        }
    val reach = remember { mutableIntStateOf(0) }
    TellHeight(state != DSSnackbarState.leaving, reach, onHeightChange)
    val says = SnackbarSays(message, tone, actionLabel.takeIf { action == DSSnackbarAction.button }, detail, actionContent)
    SnackbarBar(says, onAction, pose, Modifier.onSizeChanged { reach.intValue = it.height }.then(modifier))
}

/** Says how high the bar [reach]es in pixels while it is [up]. */
@Composable
internal fun TellHeight(
    up: Boolean,
    reach: IntState,
    onHeightChange: (Dp) -> Unit,
) {
    val density = LocalDensity.current
    val hears by rememberUpdatedState(onHeightChange)
    val height = reach.intValue
    LaunchedEffect(up, height, density) { hears(if (up) with(density) { height.toDp() } else 0.dp) }
}

/** What stands on a bar. */
@Immutable
internal class SnackbarSays(
    val message: String,
    val tone: DSSnackbarTone,
    val actionLabel: String?,
    val detail: String = "",
    val actionContent: (@Composable () -> Unit)? = null,
) {
    val hasAction: Boolean get() = actionLabel != null || actionContent != null

    fun isSameAs(other: SnackbarSays): Boolean =
        message == other.message && tone == other.tone && detail == other.detail && actionLabel == other.actionLabel
}

/** How much of its [way] in or out a snackbar has before it, from 1 to 0, and how much of it shows. */
internal data class SnackbarPose(
    val way: Float,
    val opacity: Float,
) {
    companion object {
        val shown = SnackbarPose(way = 0f, opacity = 1f)
        val gone = SnackbarPose(way = 1f, opacity = 0f)
    }
}

/** How a bar comes in, or with [entering] off how it goes. */
@Composable
internal fun DSComponentStyle.snackbarMove(entering: Boolean): FiniteAnimationSpec<Float> {
    val standard = DSTheme.motion.standardSpec<Float>()
    return if (entering) move("enter", standard) else move("leave", standard)
}

/**
 * Draws a snackbar and animates it to [pose]. Only its action takes touches, and the rest of it where [onTap] says so; [actionModifier] is
 * for the button.
 */
@Composable
internal fun SnackbarBar(
    says: SnackbarSays,
    onAction: () -> Unit,
    pose: SnackbarPose,
    modifier: Modifier = Modifier,
    actionModifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
) = CompositionLocalProvider(LocalDSGlassPlace provides DSGlassPlace.outside) {
    val style = DSTheme.component("snackbar")
    val tone = DSTone.of(says.tone.name)
    val fill = style.barFill(says.tone)
    val shape = style.shape("radius")
    val elevation = style.ownShadow()
    val spec = style.snackbarMove(entering = pose.way == 0f)
    val way = animateFloatAsState(pose.way, spec, label = "way")
    val opacity = animateFloatAsState(pose.opacity, spec, label = "opacity")
    val bySystem = style.option("shadowForm") == "system"
    val announces = style.option("announce")
    val faded =
        if (bySystem) {
            // The shadow and what fades are one layer. Inside another one the shadow would end at the bar's bounds.
            val height = if (fill.shadow(elevation).isNone) 0.dp else elevation.blur / 2
            Modifier.graphicsLayer {
                alpha = opacity.value.coerceIn(0f, 1f)
                shadowElevation = height.toPx()
                this.shape = shape
            }
        } else {
            Modifier.fadedAsOne(elevation) { opacity.value }
        }

    DSContainer(
        fill = fill,
        shape = shape,
        modifier =
            modifier
                .semantics { speak(announces, tone) }
                .travels(style.option("travel")) { way.value }
                .then(faded)
                .then(if (onTap == null) Modifier else Modifier.tapped(onTap)),
        elevation = if (bySystem) DSTheme.elevation.none else elevation,
    ) { BarRow(says, fill, onAction, actionModifier) }
}

/** With `toneShows: bar` a tone fills the bar, and its words are in the colour of words on it. */
@Composable
private fun DSComponentStyle.barFill(tone: DSSnackbarTone): DSFill {
    val stroke = stroke("stroke")
    if (!showsToneOnBar(tone)) return materialFill("material", dsFill(option("fill"), stroke = stroke).asGround())
    val solid = dsFill("solid", DSTone.of(tone.name), stroke)
    return if (tone == DSSnackbarTone.danger) solid.copy(content = DSTheme.colors.textInverse) else solid
}

private fun DSComponentStyle.showsToneOnBar(tone: DSSnackbarTone): Boolean =
    option("toneShows") == "bar" && tone != DSSnackbarTone.neutral

/** The icon chip of a tone, the words and the action. */
@Composable
private fun BarRow(
    says: SnackbarSays,
    fill: DSFill,
    onAction: () -> Unit,
    actionModifier: Modifier,
) {
    val style = DSTheme.component("snackbar")
    val space = DSTheme.space
    val padX = style.sizeBetween("padX") ?: space.lg
    val padEnd = style.sizeBetween("padEnd").takeIf { says.hasAction }
    val padY = style.sizeBetween("padY")
    val fills = style.option("width") == "fill"
    val onBar = style.showsToneOnBar(says.tone)
    Row(
        modifier =
            (if (fills) Modifier.fillMaxWidth() else Modifier.dsNaturalWidth())
                .defaultMinSize(minHeight = style.sizeBetween("height") ?: DSTheme.size.controlLg)
                .padding(start = padX, end = padEnd ?: padX)
                // A room of the style's own is that of the words. The target of the action may reach into it.
                .padding(vertical = if (padY == null) space.sm else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (says.tone != DSSnackbarTone.neutral && !onBar) ToneChip(says.tone)
        val inset = style.sizeBetween("actionPadX") ?: space.sm
        MessageAndAction(
            overflow = style.option("actionOverflow"),
            fills = fills,
            between = style.actionGap(),
            inset = inset,
            modifier = Modifier.weight(1f, fill = fills),
            words = { Words(says, fill, Modifier.padding(vertical = padY ?: 0.dp)) },
        ) {
            val label = says.actionLabel
            if (says.actionContent != null) {
                Box(actionModifier) { says.actionContent.invoke() }
            } else if (label != null) {
                val ink = if (style.option("fill") == "surface" && !onBar) DSTheme.colors.accentText else fill.content
                val look = dsFill(DSTheme.component("button").option("tertiaryFill")).copy(content = ink)
                val end = if (padEnd == null) Modifier.outset(end = inset) else Modifier
                MessageButton(label, onAction, look, padX = inset, modifier = actionModifier.then(end))
            }
        }
    }
}

/** From the words to the target of the action. Where the style says what that has at its sides, the gap ends at the action's words. */
@Composable
private fun DSComponentStyle.actionGap(): Dp {
    val gap = sizeBetween("gap") ?: DSTheme.space.md
    val inside = sizeBetween("actionPadX") ?: return gap
    return (gap - inside).coerceAtLeast(0.dp)
}

@Composable
private fun ToneChip(tone: DSSnackbarTone) =
    DSContainer(dsFill("solid", DSTone.of(tone.name)), dsShape(DSTheme.shape.full)) {
        Box(Modifier.size(DSTheme.size.iconLg), contentAlignment = Alignment.Center) {
            DSGlyphMark(if (tone == DSSnackbarTone.success) DSGlyph.check else DSGlyph.close, DSTheme.size.iconSm)
        }
    }

/** The message over its detail, one element for a screen reader. */
@Composable
private fun Words(
    says: SnackbarSays,
    fill: DSFill,
    modifier: Modifier,
) {
    val style = DSTheme.component("snackbar")
    if (says.detail.isEmpty()) {
        DSLabel(says.message, style.text("text"), modifier)
        return
    }
    Column(modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(style.sizeBetween("textGap") ?: 0.dp)) {
        DSLabel(says.message, style.text("text"))
        val weaker = fill.content.copy(alpha = fill.content.alpha * DETAIL)
        DSLabel(says.detail, style.text("detailText"), color = weaker, maxLines = 1)
    }
}

/** What a screen reader says by itself when the message appears. */
private fun SemanticsPropertyReceiver.speak(
    word: String,
    tone: DSTone,
) = when (word) {
    "none" -> Unit
    "polite" -> liveRegion = LiveRegionMode.Polite
    else -> announce(tone)
}

/** The bar with [way] before it: `rise` is lower by three fifths of its height, `slide` is under the edge and `scale` is smaller. */
@Composable
private fun Modifier.travels(
    word: String,
    way: () -> Float,
): Modifier =
    when (word) {
        "scale" ->
            graphicsLayer {
                scaleX = 1f - SHRINKS * way()
                scaleY = scaleX
            }
        "slide" -> {
            // From the top of the bar's place down to the edge of the window.
            val under = remember { mutableFloatStateOf(0f) }
            onGloballyPositioned { under.floatValue = it.findRootCoordinates().size.height - it.positionInRoot().y }
                .graphicsLayer { translationY = under.floatValue * way() }
        }
        else -> graphicsLayer { translationY = size.height * DROPS * way() }
    }

@Composable
private fun Modifier.tapped(onTap: () -> Unit): Modifier {
    val tap by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures { tap() } }
}

/**
 * The [words] with their [action] at the end, by the [overflow] of the style. With `under` it goes on a line below where the words would be
 * left less than [leastMessage]; there its label, which is [inset] from its edge, starts under the words. With `squeeze` it has all it asks
 * for and the words what is left, and with `halves` it has half of the room at most.
 */
@Composable
private fun MessageAndAction(
    overflow: String,
    fills: Boolean,
    between: Dp,
    inset: Dp,
    modifier: Modifier,
    words: @Composable () -> Unit,
    action: @Composable () -> Unit,
) {
    val roomy = DSTheme.size.touch * 2
    val stays = overflow == "squeeze" || overflow == "halves"
    DSAskedLayout(
        contents = listOf(words, action),
        modifier = modifier,
        narrowest = { parts -> parts.maxOf { it.firstOrNull()?.minIntrinsicWidth(Constraints.Infinity) ?: 0 } },
    ) { (texts, actions), constraints, take ->
        val gap = between.roundToPx()
        val message = texts.first()
        val side = actions.firstOrNull()
        val natural = side?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val whole = message.maxIntrinsicWidth(Constraints.Infinity)
        val least = leastMessage(message.minIntrinsicWidth(Constraints.Infinity), whole, roomy.roundToPx())
        val bounded = constraints.hasBoundedWidth
        val below = side != null && !stays && bounded && goesBelow(constraints.maxWidth, natural, gap, least)
        val edge = if (below) inset.roundToPx() else 0
        val most = if (overflow == "halves" && bounded) (constraints.maxWidth - gap) / 2 else constraints.maxWidth.plusInset(edge)
        val button = side?.let { take(it, Constraints(maxWidth = most.coerceAtLeast(0))) }
        val taken = if (button == null || below) 0 else button.width + gap
        val text = take(message, Constraints(maxWidth = constraints.maxWidth.plusInset(-taken).coerceAtLeast(0)))
        val height = if (below) text.height + (button?.height ?: 0) else maxOf(text.height, button?.height ?: 0)
        val asked = if (below) maxOf(text.width, (button?.width ?: 0) - edge) else text.width + taken
        val width = if (fills && bounded) constraints.maxWidth else asked
        layout(width, height) {
            text.placeRelative(0, if (below) 0 else (height - text.height) / 2)
            if (below) {
                button?.placeRelative(-edge, height - button.height)
            } else {
                button?.placeRelative(width - button.width, (height - button.height) / 2)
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
            val paint = Paint().apply { this.alpha = alpha.coerceAtLeast(0f) }
            canvas.saveLayer(Rect(-reach, -reach, size.width + reach, size.height + reach), paint)
            drawContent()
            canvas.restore()
        }
    }

/** How much of its height a bar drops, and of its size it shrinks. */
private const val DROPS = 0.6f
private const val SHRINKS = 0.2f

/** How strong the second line is. */
private const val DETAIL = 0.7f
