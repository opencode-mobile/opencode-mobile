package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.OpenCodeMediumShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons

private val FeatureItemIconTileSize = 40.dp
private val FeatureItemIconSize = 20.dp
private val FeatureItemSpacing = 14.dp

/** Fill opacity of the success color behind an [OpenCodeFeatureItemTone.Success] icon tile. */
private const val FEATURE_ROW_SUCCESS_FILL_ALPHA = 0.14f

/** Color treatment of an [OpenCodeFeatureItem]'s icon tile. */
enum class OpenCodeFeatureItemTone {
    /** Raised neutral tile, for something new or improved. */
    Neutral,

    /** Success-tinted tile, for a fix. */
    Success,
}

/**
 * One feature or change in a list such as release notes: a 40 dp rounded-square icon tile, a
 * semibold title, and an optional secondary [body] that wraps. Static, not tappable; TalkBack
 * reads title and body as one element and skips the decorative icon.
 */
@Composable
fun OpenCodeFeatureItem(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    body: String? = null,
    tone: OpenCodeFeatureItemTone = OpenCodeFeatureItemTone.Neutral,
) {
    val tileColor =
        when (tone) {
            OpenCodeFeatureItemTone.Neutral -> openCodeColor("surface-raised-base")
            OpenCodeFeatureItemTone.Success -> openCodeColor("success").copy(alpha = FEATURE_ROW_SUCCESS_FILL_ALPHA)
        }
    val iconColor =
        when (tone) {
            OpenCodeFeatureItemTone.Neutral -> openCodeColor("icon-strong-base")
            OpenCodeFeatureItemTone.Success -> openCodeColor("success")
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(FeatureItemSpacing),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier =
                Modifier
                    .size(FeatureItemIconTileSize)
                    .background(tileColor, OpenCodeMediumShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(FeatureItemIconSize),
            )
        }
        // Release notes are English in every language. Title and body read as one block in the
        // text's own direction, so a sentence's full stop stays at its end and both lines align to
        // the same side, as on iOS.
        val textDirection =
            when (firstStrongLayoutDirection(title, body)) {
                LayoutDirection.Ltr -> TextDirection.Ltr
                LayoutDirection.Rtl -> TextDirection.Rtl
                null -> TextDirection.Content
            }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style =
                    MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        textDirection = textDirection,
                        textAlign = TextAlign.Start,
                    ),
                color = openCodeColor("text-strong"),
                modifier = Modifier.fillMaxWidth(),
            )
            if (!body.isNullOrBlank()) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = textDirection, textAlign = TextAlign.Start),
                    color = openCodeColor("text-weak"),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeFeatureItemPreview() {
    OpenCodeTheme(darkTheme = false) {
        Column {
            OpenCodeFeatureItem(
                title = "Start a session as a draft",
                body = "Write first, then pick the project and worktree.",
                icon = OpenCodeIcons.Edit,
            )
            OpenCodeFeatureItem(
                title = "Back gesture fix",
                body = "Going back no longer opens message actions.",
                icon = OpenCodeIcons.Check,
                tone = OpenCodeFeatureItemTone.Success,
            )
        }
    }
}
