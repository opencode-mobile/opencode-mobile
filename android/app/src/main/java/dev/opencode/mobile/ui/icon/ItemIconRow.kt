package dev.opencode.mobile.ui.icon

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.icon.ItemIcon
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSectionHeaderInset
import dev.opencode.mobile.ui.components.badgeDecorator
import dev.opencode.mobile.ui.components.displayName

/**
 * What an icon is, in words: "Automatic · Blue" with nothing customised, else the glyph ("Emoji
 * 🚀" or "Letter") and the color (a picked name, or "Auto · Blue").
 */
@Composable
fun itemIconSummary(
    icon: ItemIcon?,
    color: LetterAccent,
): String {
    val name = color.displayName()
    if (icon == null || icon.isAutomatic) return stringResource(R.string.item_icon_summary_automatic, name)
    val colorPart = if (icon.color != null) name else stringResource(R.string.item_icon_auto_color, name)
    val emoji = icon.emoji
    return if (emoji != null) {
        stringResource(R.string.item_icon_summary_emoji, emoji, colorPart)
    } else {
        stringResource(R.string.item_icon_summary_letter, colorPart)
    }
}

/** Edit server's Icon section: the badge, "Icon", and its summary; a tap opens the editor. */
@Composable
fun ServerIconSection(
    subject: BadgeSubject,
    icon: ItemIcon?,
    color: LetterAccent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier = modifier) {
        OpenCodeSectionHeader(title = stringResource(R.string.item_icon_row_title), inset = OpenCodeSectionHeaderInset.Flush)
        OpenCodeListItem(
            title = stringResource(R.string.item_icon_row_title),
            subtitle = itemIconSummary(icon, color),
            style = OpenCodeListItemStyle.Card,
            startDecorator = badgeDecorator(subject),
            accessory = OpenCodeListItemAccessory.Disclosure,
            enabled = enabled,
            onClick = onClick,
            modifier = Modifier.testTag(ItemIconRowTags.SERVER_ICON_ROW),
        )
    }
}

object ItemIconRowTags {
    const val SERVER_ICON_ROW = "edit_server_icon_row"
}
