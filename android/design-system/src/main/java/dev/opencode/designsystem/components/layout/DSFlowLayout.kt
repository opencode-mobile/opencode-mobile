package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.theme.DSTheme

/**
 * Lays [items] out in a row and wraps to the next line. [gap] takes the place of the style's, and [lineGap] is the room between lines, the
 * same as [gap] when left out. Each is a step of `DSTheme.space`, or a number of units for a layout that lies between two.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DSFlowLayout(
    modifier: Modifier = Modifier,
    gap: Dp? = null,
    lineGap: Dp? = null,
    items: @Composable () -> Unit,
) {
    val between = gap ?: DSTheme.component("flowLayout").space("gap")
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(between),
        verticalArrangement = Arrangement.spacedBy(lineGap ?: between),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { items() }
}
