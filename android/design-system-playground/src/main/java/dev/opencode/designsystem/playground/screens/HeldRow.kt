package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import dev.opencode.designsystem.components.overlays.DSContextMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.theme.DSTheme

/** A [row] called [name] with a Context Menu of its own. With [startsOpen] the page scrolls to it and the menu is open. */
@Composable
internal fun HeldRow(
    name: String,
    startsOpen: Boolean,
    sections: List<List<DSMenuItem>>,
    row: @Composable () -> Unit,
) {
    var open by sample<String?>("held") { null }
    var begun by sample("begun") { false }
    // The row and its menu.
    val room = with(LocalDensity.current) { (DSTheme.size.touch * 6).toPx() }
    val spot = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        if (!startsOpen || begun) return@LaunchedEffect
        begun = true
        spot.bringIntoView(Rect(0f, 0f, 1f, room))
        open = name
    }
    if (open == name) Covers(name)
    Box(Modifier.bringIntoViewRequester(spot), propagateMinConstraints = true) {
        DSContextMenu(
            open = open == name,
            onOpenChange = {
                if (it) {
                    open = name
                } else if (open == name) {
                    open = null
                }
            },
            sections = sections,
            accessibilityLabel = name,
            openLabel = "Show actions",
            target = row,
        )
    }
}
