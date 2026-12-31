package dev.opencode.designsystem.draw

import androidx.compose.runtime.Composable
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.theme.DSComponentStyle

/** The shadow of the step that `elevation` names, with the blur, the offset and the strength that the style gives it between two steps. */
@Composable
internal fun DSComponentStyle.ownShadow(): DSElevation {
    val step = elevation("elevation")
    return step.copy(
        y = sizeBetween("shadowY") ?: step.y,
        blur = sizeBetween("shadow") ?: step.blur,
        opacity = sizeBetween("shadowStrength")?.value ?: step.opacity,
    )
}
