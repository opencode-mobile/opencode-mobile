package dev.opencode.mobile.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.lists.DSSectionHeaderAction
import dev.opencode.designsystem.components.lists.DSSectionHeaderEmphasis
import dev.opencode.designsystem.components.lists.DSSectionHeaderInset
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import java.util.Locale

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
 * ("Recent, Recent window: 24 hours"); it defaults to [value]. The Design System library draws it.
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
    val count = trailing as? OpenCodeSectionHeaderTrailing.Count
    val action = trailing as? OpenCodeSectionHeaderTrailing.Action
    val detail = count?.value?.toString() ?: (trailing as? OpenCodeSectionHeaderTrailing.Detail)?.text
    // Assistive technology reads this in place of the title, the value and the detail.
    val description =
        when {
            count != null && onClick == null ->
                "$title, ${pluralStringResource(R.plurals.component_section_header_item_count, count.value, count.value)}"
            value != null -> "$title, ${valueDescription ?: value}"
            // A clickable title keeps its own button semantics; the count reads on its own.
            else -> null
        }
    val plain = variant == OpenCodeSectionHeaderVariant.Plain
    OpenCodeLibraryPress(ring = LinkRing.takeIf { action != null }, before = HeaderControl) {
        SameCapitalsEverywhere(applies = !plain) {
            DSSectionHeader(
                title = title,
                modifier = modifier,
                action = if (action == null) DSSectionHeaderAction.none else DSSectionHeaderAction.link,
                actionContent = action?.label,
                onAction = { action?.onClick?.invoke() },
                emphasis = if (plain) DSSectionHeaderEmphasis.quiet else DSSectionHeaderEmphasis.default,
                inset = if (inset == OpenCodeSectionHeaderInset.Flush) DSSectionHeaderInset.none else DSSectionHeaderInset.page,
                value = value,
                pressable = onClick != null,
                onPress = { onClick?.invoke() },
                detail = detail,
                maxLines = 1,
                accessibilityLabel = description,
                titleIsHeading = false,
                detailIsHeard = count == null || onClick != null,
            )
        }
    }
}

/** What every control of the app has beside its press. */
private val HeaderControl: @Composable (Shape, Boolean) -> Modifier = { _, _ -> Modifier.openCodeLibraryControl() }

/** The library's ring round a link has smaller corners than the app's. That of the title is the same. */
private val LinkRing: @Composable (Shape, Boolean) -> Modifier =
    { _, enabled -> Modifier.openCodeFocusRing(OpenCodeSmallShape, enabled) }

/**
 * The library writes capitals by the rules of the phone's language, which takes the accents off Greek ones and puts a dot on a
 * Turkish I. The app's headers have the same capitals in every language.
 */
@Composable
private fun SameCapitalsEverywhere(
    applies: Boolean,
    content: @Composable () -> Unit,
) {
    if (!applies) {
        content()
        return
    }
    val here = LocalConfiguration.current
    val neutral = remember(here) { Configuration(here).apply { setLocale(Locale.ROOT) } }
    CompositionLocalProvider(LocalConfiguration provides neutral, content = content)
}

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
