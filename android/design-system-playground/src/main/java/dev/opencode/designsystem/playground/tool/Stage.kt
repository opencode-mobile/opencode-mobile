package dev.opencode.designsystem.playground.tool

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSHostedPart

/** Whether what is round this is a stage already, as a column of Compare is. */
internal val LocalOnStage = compositionLocalOf { false }

/** Room at the sides of what the tool draws on a page. On a stage the stage has it already. */
@Composable
internal fun Modifier.toolSides(): Modifier = if (LocalOnStage.current) this else padding(horizontal = Tool.margin)

/**
 * The only place where a style shows: a panel in the style's own `bg` with the tool's edge. On a narrow window it runs from side to
 * side. On another stage this is only the column of what lies on it.
 */
@Composable
internal fun Stage(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val parts = @Composable { Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(24.dp), content = content) }
    if (LocalOnStage.current) {
        parts()
        return
    }
    val panel =
        if (Tool.isWide) {
            val shape = RoundedCornerShape(ToolRadius.stage)
            Modifier.padding(horizontal = Tool.margin).clip(shape).toolEdge(shape)
        } else {
            Modifier.edgesAcross()
        }
    CompositionLocalProvider(LocalOnStage provides true) {
        DSHostedPart(modifier.fillMaxWidth().then(panel), side = if (Tool.isWide) 24.dp else 16.dp, vertical = 24.dp, content = parts)
    }
}

/** The tool's edge above and below, over what is drawn there. */
@Composable
private fun Modifier.edgesAcross(): Modifier {
    val color = Tool.colors.edge
    return drawWithContent {
        drawContent()
        val width = 1.dp.toPx()
        listOf(width / 2, size.height - width / 2).forEach { y -> drawLine(color, Offset(0f, y), Offset(size.width, y), width) }
    }
}
