package dev.opencode.designsystem.playground.tool

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.dsPageScroll

/** A page of the tool: [top] and [bottom] stay, and [content] has the room between them, which ends at the on-screen keyboard. */
@Composable
internal fun ToolPage(
    top: @Composable () -> Unit,
    bottom: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
) {
    val ime = WindowInsets.ime
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    Layout(
        contents = listOf(top, content, bottom ?: {}),
        modifier = Modifier.fillMaxSize().background(Tool.colors.page).windowInsetsPadding(sides),
    ) { (tops, pages, bottoms), constraints ->
        val loose = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
        val head = tops.map { it.measure(loose) }
        val foot = bottoms.map { it.measure(loose) }
        val headHeight = head.maxOfOrNull { it.height } ?: 0
        val footHeight = foot.maxOfOrNull { it.height } ?: 0
        val keyboard = ime.getBottom(this)
        val room = (constraints.maxHeight - headHeight - maxOf(footHeight, keyboard)).coerceAtLeast(0)
        val page = pages.map { it.measure(Constraints.fixed(constraints.maxWidth, room)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            head.forEach { it.place(0, 0, zIndex = 1f) }
            page.forEach { it.place(0, headHeight) }
            // The keyboard covers the bar, and what is covered cannot have the focus.
            if (keyboard < footHeight || keyboard == 0) foot.forEach { it.place(0, constraints.maxHeight - footHeight) }
        }
    }
}

/** The scrolling column of a page. What [above] says lies over its top. */
@Composable
internal fun ToolScroll(
    scroll: ScrollState,
    hasBar: Boolean,
    modifier: Modifier = Modifier,
    above: () -> Int = { 0 },
    content: @Composable ColumnScope.() -> Unit,
) {
    val system = WindowInsets.navigationBars
    val density = LocalDensity.current
    Column(
        modifier
            .fillMaxSize()
            .dsPageScroll(
                scroll = scroll,
                edge = TOOL_RING_ROOM,
                above = above,
                covered = { if (hasBar) 0 else system.getBottom(density) },
            ).consumeWindowInsets(WindowInsets.ime)
            .then(if (hasBar) Modifier else Modifier.windowInsetsPadding(system.only(WindowInsetsSides.Bottom)))
            .padding(bottom = 64.dp),
        content = content,
    )
}
