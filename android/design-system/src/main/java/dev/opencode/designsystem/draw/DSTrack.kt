package dev.opencode.designsystem.draw

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

// What Meter, Progress Bar, Progress Ring and Slider share.

/** The spec's thicknesses for the `track` setting. */
internal fun DSComponentStyle.trackThickness(): Dp =
    when (option("track")) {
        "slim" -> 4.dp
        "chunky" -> 14.dp
        else -> 8.dp
    }

/** The unfilled track, in what the `trackColor` setting names. */
@Composable
internal fun DSComponentStyle.trackFill(): DSFill {
    val sunken = dsFill("sunken", stroke = stroke("stroke"))
    return when (option("trackColor")) {
        "sunken" -> sunken
        "borderSoft" -> sunken.copy(background = DSTheme.colors.borderSoft)
        "surface" -> sunken.copy(background = DSTheme.colors.surface)
        else -> sunken.copy(background = DSTheme.colors.border)
    }
}
