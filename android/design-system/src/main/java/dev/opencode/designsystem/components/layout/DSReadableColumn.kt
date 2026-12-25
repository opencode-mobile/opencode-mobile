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
import dev.opencode.designsystem.theme.DSTheme

enum class DSReadableColumnWidth { narrow, regular, wide }

/** Keeps content at a readable width, centred on wide screens. The width is in characters, so it follows the text size. */
@Composable
fun DSReadableColumn(
    modifier: Modifier = Modifier,
    width: DSReadableColumnWidth = DSReadableColumnWidth.regular,
    content: @Composable ColumnScope.() -> Unit,
) {
    val characters =
        when (width) {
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
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = ten * (characters / 10f))
                .fillMaxWidth(),
        content = content,
    )
}

private const val TEN_ZEROS = "0000000000"
