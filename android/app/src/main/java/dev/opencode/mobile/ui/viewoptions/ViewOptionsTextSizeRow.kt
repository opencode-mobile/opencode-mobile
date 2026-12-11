package dev.opencode.mobile.ui.viewoptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.preferences.AppearanceTextRegion
import dev.opencode.mobile.domain.preferences.AppearanceTextSize
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeStepSlider
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset

/**
 * A View options sheet's text size row (#1250): "Text size" and the current size on one line,
 * the design-system step slider below, as a plain sheet row. Logs `settings_text_size` under
 * [analyticsScreenId], as Appearance's slider does.
 */
@Composable
internal fun ViewOptionsTextSizeSlider(
    region: AppearanceTextRegion,
    regionTitle: String,
    selected: AppearanceTextSize,
    analyticsScreenId: String,
    onSelect: (AppearanceTextSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stepNames = AppearanceTextSize.entries.map { stringResource(it.labelRes()) }
    Column(
        modifier = modifier.openCodeBottomSheetContentInset().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.view_options_text_size),
                style = MaterialTheme.typography.bodyLarge,
                color = openCodeColor("text-strong"),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stepNames[selected.ordinal],
                style = MaterialTheme.typography.bodyMedium,
                color = openCodeColor("text-base"),
            )
        }
        OpenCodeStepSlider(
            stepNames = stepNames,
            selectedIndex = selected.ordinal,
            defaultIndex = AppearanceTextSize.DEFAULT.ordinal,
            onSelectedIndexChange = { index ->
                val size = AppearanceTextSize.atIndex(index)
                if (size == selected) return@OpenCodeStepSlider
                ProductAnalytics.logUserAction(
                    screenId = analyticsScreenId,
                    actionId = ProductAnalytics.Action.SETTINGS_TEXT_SIZE,
                    parameters =
                        mapOf(
                            ProductAnalytics.Param.TEXT_REGION to region.wireValue,
                            ProductAnalytics.Param.TEXT_SIZE to size.wireValue,
                        ),
                )
                onSelect(size)
            },
            accessibilityLabel = stringResource(R.string.appearance_text_size_accessibility, regionTitle),
        )
    }
}
