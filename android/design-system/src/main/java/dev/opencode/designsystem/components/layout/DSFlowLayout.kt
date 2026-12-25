package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.theme.DSTheme

/** Lays [items] out in a row and wraps to the next line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DSFlowLayout(
    modifier: Modifier = Modifier,
    items: @Composable () -> Unit,
) {
    val gap = Arrangement.spacedBy(DSTheme.component("flowLayout").space("gap"))
    FlowRow(
        modifier = modifier,
        horizontalArrangement = gap,
        verticalArrangement = gap,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { items() }
}
