package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.theme.DSTheme

enum class DSReadableColumnWidth { narrow, regular, wide }

/**
 * Keeps content at a readable width, centred on wide screens. The width is in characters, so it follows the text size. [maxWidth] takes
 * the place of that measure, for an app that has one width for all its pages.
 */
@Composable
fun DSReadableColumn(
    modifier: Modifier = Modifier,
    width: DSReadableColumnWidth = DSReadableColumnWidth.regular,
    maxWidth: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = maxWidth ?: width.measure())
                .fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun DSReadableColumnWidth.measure(): Dp {
    val characters =
        when (this) {
            DSReadableColumnWidth.narrow -> 45
            DSReadableColumnWidth.regular -> 65
            DSReadableColumnWidth.wide -> 90
        }
    val type = DSTheme.type.body.text
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // As CSS `ch`: the width of a zero. Ten of them, since a measured width is whole pixels.
    val ten =
        remember(measurer, type, density) {
            with(density) {
                measurer
                    .measure(TEN_ZEROS, type)
                    .size.width
                    .toDp()
            }
        }
    return ten * (characters / 10f)
}

private const val TEN_ZEROS = "0000000000"
