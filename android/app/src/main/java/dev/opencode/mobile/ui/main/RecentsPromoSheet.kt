package dev.opencode.mobile.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonSize
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeSkeletonIllustration
import dev.opencode.mobile.ui.components.OpenCodeSkeletonIllustrationTopic
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset

object RecentsPromoSheetTags {
    const val SHEET = "recentsPromoSheet"
    const val TRY = "recentsPromoTry"
    const val NOT_NOW = "recentsPromoNotNow"
}

/**
 * The one-time sheet inviting the day-by-day Home to try Recents (#1238). Swipe down and a tap
 * outside count as Not now.
 */
@Composable
fun RecentsPromoSheet(
    visible: Boolean,
    onTry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenCodeBottomSheet(
        visible = visible,
        title = stringResource(R.string.recents_promo_title),
        onDismissRequest = onDismiss,
        modifier = modifier.testTag(RecentsPromoSheetTags.SHEET),
        // Every line in view: the illustration, the body and the footer.
        height = OpenCodeBottomSheetHeight.FitAllContent,
        pinnedBottom = {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.recents_promo_try)),
                onClick = onTry,
                size = OpenCodeButtonSize.Large,
                modifier = Modifier.testTag(RecentsPromoSheetTags.TRY),
            )
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.recents_promo_not_now)),
                onClick = onDismiss,
                contrast = OpenCodeButtonContrast.Text,
                size = OpenCodeButtonSize.Large,
                modifier =
                    Modifier
                        .padding(top = 8.dp)
                        .testTag(RecentsPromoSheetTags.NOT_NOW),
            )
            Text(
                text = stringResource(R.string.recents_promo_switch_back),
                style = MaterialTheme.typography.labelMedium,
                color = openCodeColor("text-weak"),
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
            )
        },
    ) {
        Column(
            modifier = Modifier.openCodeBottomSheetContentInset(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OpenCodeSkeletonIllustration(
                topic = OpenCodeSkeletonIllustrationTopic.RecentsHome,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(184.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(openCodeColor("surface-raised-base"))
                        .padding(top = 20.dp),
            )
            Text(
                text = stringResource(R.string.recents_promo_body),
                style = MaterialTheme.typography.bodyMedium,
                color = openCodeColor("text-base"),
            )
        }
    }
}
