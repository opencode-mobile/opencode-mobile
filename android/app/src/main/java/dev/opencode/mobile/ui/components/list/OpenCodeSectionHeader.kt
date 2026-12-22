package dev.opencode.mobile.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor

private val SectionHeaderInsetStandard = 16.dp
private val SectionHeaderTopPadding = 16.dp
private val SectionHeaderBottomPadding = 4.dp
private val SectionHeaderTrailingSpacing = 8.dp
private val SectionHeaderLabelTracking = 0.5.sp

/** How the title text is treated. */
enum class OpenCodeSectionHeaderVariant {
    /** Short group label rendered uppercase with semibold label weight (`SERVER`, `RECENT`). */
    Label,

    /** Free text kept as written and truncated to one line (a directory path, a summary line). */
    Plain,
}

/** Optional content on the trailing edge of the header. */
sealed interface OpenCodeSectionHeaderTrailing {
    /** Quiet item count for the group below. */
    data class Count(
        val value: Int,
    ) : OpenCodeSectionHeaderTrailing

    /** Quiet trailing detail, such as the current choice of the group below. */
    data class Detail(
        val text: String,
    ) : OpenCodeSectionHeaderTrailing

    /** Compact text action scoped to the group below. */
    data class Action(
        val label: String,
        val onClick: () -> Unit,
    ) : OpenCodeSectionHeaderTrailing
}

/** Horizontal inset relative to the container edge. */
enum class OpenCodeSectionHeaderInset {
    /** Aligns with `OpenCodeListItem` text (16dp). */
    Standard,

    /** No horizontal inset; the container already positions the header. */
    Flush,
}

/**
 * Caption-level title above a group of rows or a region, with an optional trailing count or action.
 *
 * A [value] follows the title as `TITLE · value`, the value in the interactive color and kept as
 * written. With [onClick], title and value are one button (a header that opens a picker for the
 * value). [valueDescription] is what assistive technology reads for the value, after the title
 * ("Recent, Recent window: 24 hours"); it defaults to [value].
 */
@Composable
fun OpenCodeSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    variant: OpenCodeSectionHeaderVariant = OpenCodeSectionHeaderVariant.Label,
    trailing: OpenCodeSectionHeaderTrailing? = null,
    inset: OpenCodeSectionHeaderInset = OpenCodeSectionHeaderInset.Standard,
    value: String? = null,
    valueDescription: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val horizontalInset =
        when (inset) {
            OpenCodeSectionHeaderInset.Standard -> SectionHeaderInsetStandard
            OpenCodeSectionHeaderInset.Flush -> 0.dp
        }
    val countDescription =
        (trailing as? OpenCodeSectionHeaderTrailing.Count)?.let {
            "$title, ${pluralStringResource(R.plurals.component_section_header_item_count, it.value, it.value)}"
        }
    val semanticsModifier =
        when {
            // A clickable title keeps its own button semantics; the count reads on its own.
            trailing is OpenCodeSectionHeaderTrailing.Count && onClick == null ->
                Modifier.clearAndSetSemantics {
                    contentDescription = countDescription.orEmpty()
                }
            else -> Modifier
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(semanticsModifier)
                .padding(
                    start = horizontalInset,
                    end = horizontalInset,
                    top = SectionHeaderTopPadding,
                    bottom = SectionHeaderBottomPadding,
                ),
        horizontalArrangement = Arrangement.spacedBy(SectionHeaderTrailingSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionHeaderTitle(
            title = title,
            variant = variant,
            value = value,
            valueDescription = valueDescription,
            onClick = onClick,
            modifier = Modifier.weight(1f),
        )
        when (trailing) {
            is OpenCodeSectionHeaderTrailing.Count ->
                Text(
                    text = trailing.value.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-weak"),
                )
            is OpenCodeSectionHeaderTrailing.Detail ->
                Text(
                    text = trailing.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-weak"),
                    maxLines = 1,
                )
            is OpenCodeSectionHeaderTrailing.Action ->
                Text(
                    text = trailing.label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = openCodeColor("interactive"),
                    modifier =
                        Modifier
                            .openCodeFocusRing(OpenCodeSmallShape)
                            .clickable(role = Role.Button, onClick = trailing.onClick),
                )
            null -> Unit
        }
    }
}

/** The title, its optional ` · value`, and the one button they form with an [onClick]. */
@Composable
private fun SectionHeaderTitle(
    title: String,
    variant: OpenCodeSectionHeaderVariant,
    value: String?,
    valueDescription: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val titleColor = openCodeColor("text-base")
    val valueColor = openCodeColor("interactive")
    val shownTitle =
        when (variant) {
            OpenCodeSectionHeaderVariant.Label -> title.uppercase()
            OpenCodeSectionHeaderVariant.Plain -> title
        }
    val text =
        buildAnnotatedString {
            append(shownTitle)
            if (value != null) {
                append(SECTION_HEADER_VALUE_SEPARATOR)
                withStyle(SpanStyle(color = valueColor)) { append(value) }
            }
        }
    val description = value?.let { "$title, ${valueDescription ?: it}" }
    val interaction =
        if (onClick != null) {
            Modifier
                .openCodeFocusRing(OpenCodeSmallShape)
                .clickable(role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        Text(
            text = text,
            style =
                when (variant) {
                    OpenCodeSectionHeaderVariant.Label -> MaterialTheme.typography.labelSmall
                    OpenCodeSectionHeaderVariant.Plain -> MaterialTheme.typography.bodySmall
                },
            fontWeight = if (variant == OpenCodeSectionHeaderVariant.Label) FontWeight.SemiBold else null,
            letterSpacing =
                if (variant == OpenCodeSectionHeaderVariant.Label) SectionHeaderLabelTracking else TextUnit.Unspecified,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                interaction.then(
                    if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
                ),
        )
    }
}

private const val SECTION_HEADER_VALUE_SEPARATOR = " · "

@Preview(showBackground = true)
@Composable
private fun OpenCodeSectionHeaderPreview() {
    OpenCodeTheme(darkTheme = false) {
        Column {
            OpenCodeSectionHeader(title = "Server")
            OpenCodeSectionHeader(
                title = "Sources/App/Features",
                variant = OpenCodeSectionHeaderVariant.Plain,
                trailing = OpenCodeSectionHeaderTrailing.Count(3),
            )
            OpenCodeSectionHeader(
                title = "3 waiting",
                variant = OpenCodeSectionHeaderVariant.Plain,
                trailing = OpenCodeSectionHeaderTrailing.Action("Clear all") {},
            )
            OpenCodeSectionHeader(title = "Context breakdown", inset = OpenCodeSectionHeaderInset.Flush)
            OpenCodeSectionHeader(
                title = "Recent",
                value = "24h",
                valueDescription = "Recent window: 24 hours",
                onClick = {},
                trailing = OpenCodeSectionHeaderTrailing.Action("All sessions") {},
            )
        }
    }
}
