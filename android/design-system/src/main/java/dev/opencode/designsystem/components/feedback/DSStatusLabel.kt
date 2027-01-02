package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape
import kotlin.math.PI
import kotlin.math.cos

enum class DSStatusLabelTone { neutral, success, warning, danger, working }

/** A dot and a word for the state of something, such as a connection. `working` pulses. [maxLines] cuts the word. */
@Composable
fun DSStatusLabel(
    label: String,
    modifier: Modifier = Modifier,
    tone: DSStatusLabelTone = DSStatusLabelTone.neutral,
    maxLines: Int = Int.MAX_VALUE,
) {
    val style = DSTheme.component("statusLabel")
    val type = style.text("text")
    val space = DSTheme.space
    val working = tone == DSStatusLabelTone.working
    val ink = tone.ink()

    when (style.option("marker")) {
        "pill" ->
            DSContainer(dsFill("tonal", tone.spec), dsShape(DSTheme.shape.full), modifier) {
                Row(
                    modifier = Modifier.padding(horizontal = space.sm, vertical = space.xs),
                    horizontalArrangement = Arrangement.spacedBy(space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (working) StatusDot(tone, LocalDSContentColor.current)
                    DSLabel(label, type, maxLines = maxLines)
                }
            }
        "none" -> DSLabel(label, type, modifier.then(if (working) Modifier.pulse() else Modifier), color = ink, maxLines = maxLines)
        else ->
            Row(
                modifier = modifier,
                horizontalArrangement = Arrangement.spacedBy(style.space("gap")),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(tone, tone.line(), side = style.sizeBetween("dot") ?: space.sm)
                // `text` is the colour of the place it stands in.
                val word = if (style.option("color") == "textMuted") DSTheme.colors.textMuted else LocalDSContentColor.current
                DSLabel(label, type, color = word, maxLines = maxLines)
            }
    }
}

private val DSStatusLabelTone.spec: DSTone
    get() = if (this == DSStatusLabelTone.working) DSTone.accent else DSTone.of(name)

/** The colour of the state on the page. */
@Composable
internal fun DSStatusLabelTone.ink(): Color = if (spec == DSTone.neutral) DSTheme.colors.textMuted else DSTheme.colors.tone(spec).ink

/** The same for a dot. */
@Composable
internal fun DSStatusLabelTone.line(): Color = if (spec == DSTone.neutral) DSTheme.colors.textMuted else DSTheme.colors.tone(spec).line

/** The marker of a state in [color]; `working` pulses. */
@Composable
internal fun StatusDot(
    tone: DSStatusLabelTone,
    color: Color,
    modifier: Modifier = Modifier,
    side: Dp = DSTheme.space.sm,
) = Spacer(
    modifier
        .then(if (tone == DSStatusLabelTone.working) Modifier.pulse() else Modifier)
        .size(side)
        .background(color, dsShape(DSTheme.shape.full)),
)

/** Fades down and back, for ever. */
@Composable
private fun Modifier.pulse(): Modifier {
    val turn = rememberSlowTurn(LinearEasing)
    return graphicsLayer { alpha = 1f - FADE * (1 - cos(2 * PI * turn.value).toFloat()) / 2 }
}

/** How much of the marker goes at the lowest point of the pulse. */
private const val FADE = 0.6f
