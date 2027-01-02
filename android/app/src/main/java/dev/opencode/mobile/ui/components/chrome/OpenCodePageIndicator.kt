package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeTheme

/** Pager position dots: the current page is a wide capsule, the others short dots. The Design System library draws them. */
@Composable
fun OpenCodePageIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
    require(pageCount > 0) { "Page Indicator needs at least one page" }
    DSPageIndicator(
        count = pageCount,
        current = currentPage + 1,
        modifier = modifier,
        accessibilityLabel = stringResource(R.string.component_page_indicator_label, currentPage + 1, pageCount),
    )
}

@Preview(showBackground = true)
@Composable
private fun OpenCodePageIndicatorPreview() {
    OpenCodeTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            repeat(3) { page -> OpenCodePageIndicator(pageCount = 3, currentPage = page) }
        }
    }
}
