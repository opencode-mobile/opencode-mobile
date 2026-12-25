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
import androidx.compose.ui.graphics.graphicsLayer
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

/** A dot and a word for the state of something, such as a connection. `working` pulses. */
@Composable
fun DSStatusLabel(
    label: String,
    modifier: Modifier = Modifier,
    tone: DSStatusLabelTone = DSStatusLabelTone.neutral,
) {
    val style = DSTheme.component("statusLabel")
    val type = style.text("text")
    val space = DSTheme.space
    val working = tone == DSStatusLabelTone.working
    val statusTone = if (working) DSTone.accent else DSTone.of(tone.name)
    val ink = if (statusTone == DSTone.neutral) DSTheme.colors.textMuted else DSTheme.colors.tone(statusTone).ink
    val pulse = if (working) Modifier.pulse() else Modifier
    val dot =
        Modifier
            .then(pulse)
            .size(space.sm)

    when (style.option("marker")) {
        "pill" ->
            DSContainer(dsFill("tonal", statusTone), dsShape(DSTheme.shape.full), modifier) {
                Row(
                    modifier = Modifier.padding(horizontal = space.sm, vertical = space.xs),
                    horizontalArrangement = Arrangement.spacedBy(space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (working) Spacer(dot.background(LocalDSContentColor.current, dsShape(DSTheme.shape.full)))
                    DSLabel(label, type)
                }
            }
        "none" -> DSLabel(label, type, modifier.then(pulse), color = ink)
        else ->
            Row(
                modifier = modifier,
                horizontalArrangement = Arrangement.spacedBy(space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(dot.background(ink, dsShape(DSTheme.shape.full)))
                DSLabel(label, type)
            }
    }
}

/** Fades down and back, for ever. */
@Composable
private fun Modifier.pulse(): Modifier {
    val turn = rememberSlowTurn(LinearEasing)
    return graphicsLayer { alpha = 1f - FADE * (1 - cos(2 * PI * turn.value).toFloat()) / 2 }
}

/** How much of the marker goes at the lowest point of the pulse. */
private const val FADE = 0.6f
