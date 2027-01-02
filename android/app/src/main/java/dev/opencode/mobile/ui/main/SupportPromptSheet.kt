package dev.opencode.mobile.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonSize
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset
import dev.opencode.mobile.ui.settings.AppMark

object SupportPromptSheetTags {
    const val SHEET = "supportPromptSheet"
    const val SEE_HOW = "supportPromptSeeHow"
    const val NOT_NOW = "supportPromptNotNow"
}

/**
 * The one-time popup that leads to Support us, the day after an update (#1430). Swipe down and a
 * tap outside count as Maybe next time. It must not mention reviews: App Store guideline 5.6.1
 * disallows custom review prompts, and both apps say the same.
 */
@Composable
fun SupportPromptSheet(
    visible: Boolean,
    onSeeHow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenCodeBottomSheet(
        visible = visible,
        title = stringResource(R.string.settings_support_us_title),
        onDismissRequest = onDismiss,
        modifier = modifier.testTag(SupportPromptSheetTags.SHEET),
        height = OpenCodeBottomSheetHeight.FitAllContent,
        pinnedBottom = {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.support_prompt_see_how)),
                onClick = onSeeHow,
                size = OpenCodeButtonSize.Large,
                modifier = Modifier.testTag(SupportPromptSheetTags.SEE_HOW),
            )
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.support_prompt_not_now)),
                onClick = onDismiss,
                contrast = OpenCodeButtonContrast.Text,
                size = OpenCodeButtonSize.Large,
                modifier =
                    Modifier
                        .padding(top = 8.dp)
                        .testTag(SupportPromptSheetTags.NOT_NOW),
            )
        },
    ) {
        Row(
            modifier = Modifier.openCodeBottomSheetContentInset().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppMark(size = 48.dp)
            Text(
                text = stringResource(R.string.support_us_body),
                style = MaterialTheme.typography.bodyMedium,
                color = openCodeColor("text-base"),
            )
        }
    }
}
