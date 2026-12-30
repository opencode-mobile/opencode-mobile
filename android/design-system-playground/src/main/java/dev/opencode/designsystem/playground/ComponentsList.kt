package dev.opencode.designsystem.playground

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.playground.pages.sampleFor
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolGlyph
import dev.opencode.designsystem.playground.tool.ToolRow
import dev.opencode.designsystem.playground.tool.ToolScroll
import dev.opencode.designsystem.playground.tool.ToolSearchField
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.ToolType
import dev.opencode.designsystem.playground.tool.toolControl
import dev.opencode.designsystem.playground.tool.toolSides
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary

/** The built components by group, under a search field, and the planned ones in a group that starts closed. */
@Composable
internal fun ComponentsList(
    library: DSLibrary,
    seen: String,
    open: (PlaygroundPage) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var plannedShown by rememberSaveable { mutableStateOf(false) }
    val index = remember(library, query) { componentIndex(library.catalog, query) { sampleFor(it) != null } }
    val scroll = rememberScrollState()
    val row = remember { SeenRow() }
    // Back from a page that a swipe led to, the list shows where that page is, also when the search does not.
    LaunchedEffect(Unit) {
        if (seen.isEmpty()) return@LaunchedEffect
        if (index.groups.none { (_, components) -> components.any { it.id == seen } }) query = ""
        withFrameNanos {}
        row.scrollInto(scroll)
    }
    ToolScroll(scroll, hasBar = true) {
        Box(Modifier.toolSides().padding(top = 16.dp)) { ToolSearchField(query, { query = it }, "Search components") }
        if (index.groups.isEmpty()) ToolText("No components match", Modifier.toolSides().padding(top = 24.dp), color = Tool.colors.muted)
        index.groups.forEach { (group, components) ->
            key(group.id) {
                GroupLabel(group.title)
                components.forEach { spec ->
                    key(spec.id) {
                        LinkRow(spec.title, if (spec.id == seen) Modifier.onPlaced { row.place = it } else Modifier) {
                            open(PlaygroundPage.Component(spec.id))
                        }
                    }
                }
            }
        }
        if (index.planned.isNotEmpty()) {
            PlannedLabel(index.planned.size, plannedShown) { plannedShown = !plannedShown }
            if (plannedShown) {
                index.planned.forEach { spec ->
                    key(spec.id) { LinkRow(spec.title, summary = spec.summary) { open(PlaygroundPage.Component(spec.id)) } }
                }
            }
        }
    }
}

@Composable
private fun PlannedLabel(
    count: Int,
    shown: Boolean,
    onClick: () -> Unit,
) = ToolRow(
    Modifier
        .padding(top = 16.dp)
        .fillMaxWidth()
        .toolControl(onClick, radius = 0.dp, inside = true)
        .heightIn(min = 44.dp)
        .padding(horizontal = Tool.margin),
) {
    ToolText("Planned", Modifier.weight(1f), ToolType.label, Tool.colors.faint)
    ToolText("$count", style = ToolType.caption, color = Tool.colors.muted)
    ToolGlyph(if (shown) DSGlyph.chevronUp else DSGlyph.chevronDown, size = 12.dp)
}

/** The row of the component that was seen last. */
private class SeenRow {
    var place: LayoutCoordinates? = null

    /** Puts the row in the middle, unless it is in view. */
    suspend fun scrollInto(scroll: ScrollState) {
        val row = place?.takeIf { it.isAttached } ?: return
        val top = row.positionInParent().y.toInt()
        val shown = scroll.value..scroll.value + scroll.viewportSize - row.size.height
        if (top !in shown) scroll.scrollTo((top - (scroll.viewportSize - row.size.height) / 2).coerceAtLeast(0))
    }
}
