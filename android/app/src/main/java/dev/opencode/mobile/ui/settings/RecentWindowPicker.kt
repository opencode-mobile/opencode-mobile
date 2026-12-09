package dev.opencode.mobile.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.home.HomeSessionLadder
import dev.opencode.mobile.domain.home.RecentWindow
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntry
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset
import dev.opencode.mobile.ui.components.openCodeBottomSheetScrollTarget
import dev.opencode.mobile.ui.text.resolve

/**
 * The Recent window picker (#1217): one sheet for Settings and Home, so both offer the same
 * options and copy. Picking an option calls [onSelect] and then [onDismiss]. Actions are logged
 * under [analyticsScreenId], the screen the sheet opened from.
 */
@Composable
fun RecentWindowPickerSheet(
    visible: Boolean,
    selectedHours: Int,
    analyticsScreenId: String,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    OpenCodeBottomSheet(
        visible = visible,
        title = stringResource(R.string.settings_recent_window_title),
        scrollTargetKey = selectedHours,
        onDismissRequest = {
            ProductAnalytics.logUserAction(
                screenId = analyticsScreenId,
                actionId = ProductAnalytics.Action.RECENT_WINDOW_DISMISS,
            )
            onDismiss()
        },
    ) {
        Text(
            text = stringResource(R.string.settings_recent_window_message),
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-base"),
            modifier = Modifier.openCodeBottomSheetContentInset().padding(bottom = 8.dp),
        )
        RecentWindow.OPTIONS_HOURS.forEach { hours ->
            OpenCodeBottomSheetEntry(
                title = recentWindowHoursLabel(hours).resolve(),
                selected = hours == selectedHours,
                modifier = Modifier.openCodeBottomSheetScrollTarget(hours),
                onClick = {
                    ProductAnalytics.logUserAction(
                        screenId = analyticsScreenId,
                        actionId = ProductAnalytics.Action.RECENT_WINDOW_SELECT_HOURS,
                        parameters = mapOf(ProductAnalytics.Param.HOURS to hours.toString()),
                    )
                    onSelect(hours)
                    onDismiss()
                },
            )
        }
    }
}

/** The Recent window as Settings, the picker and an empty Recent name it: "24 hours", "3 days". */
internal fun recentWindowHoursLabel(hours: Int): UiText {
    val sanitized = HomeSessionLadder.sanitizeWindowHours(hours)
    // Whole days past one day read as days; 24 hours stays "24 hours".
    return if (sanitized > 24 && sanitized % 24 == 0) {
        UiText.plural(R.plurals.settings_recent_window_days, sanitized / 24)
    } else {
        UiText.plural(R.plurals.settings_recent_window_hours, sanitized)
    }
}
