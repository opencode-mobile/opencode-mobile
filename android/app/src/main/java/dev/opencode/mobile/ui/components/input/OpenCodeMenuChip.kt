package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChipLetter
import dev.opencode.designsystem.components.inputs.DSChipRole
import dev.opencode.designsystem.components.inputs.DSChipTrailing
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSSingleChip
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.theme.LocalOpenCodeDarkTheme
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.badgeColors
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.requiredGlyph

private val MenuChipLook = DSChipsLook.own("opencode.menu")
private val MenuChipShape = RoundedCornerShape(percent = 50)

/** Visible height of a Menu Chip; its touch target can be taller. */
internal val MenuChipMinHeight = 32.dp

/** How an [OpenCodeMenuChip] acts. */
enum class OpenCodeMenuChipVariant {
    /** Shows the current choice and opens a menu of the others; a chevron trails the title. */
    Menu,

    /** Turns a filter on or off, such as "Include archived"; `selected` is on. */
    Toggle,

    /** One option of a single choice, such as a project filter; `selected` is the chosen one. */
    Choice,
}

/** What leads an [OpenCodeMenuChip]'s title. */
sealed interface OpenCodeMenuChipLeading {
    data class Icon(
        val imageVector: ImageVector,
    ) : OpenCodeMenuChipLeading

    /** A project letter, as on its list rows. */
    data class Letter(
        val glyph: BadgeGlyph,
        val accent: LetterAccent,
    ) : OpenCodeMenuChipLeading {
        constructor(character: Char, accent: LetterAccent) : this(BadgeGlyph.letter(character), accent)
    }
}

/**
 * A capsule in a row of filters, such as search's scope and "Include archived". [variant] Menu
 * shows the current choice and opens a menu of the others, with [selected] marking a choice other
 * than the default; Toggle turns its filter on and off, with [selected] as on; Choice is one
 * option of a single choice (a row of them, such as project filters), with [selected] as the
 * chosen one and no chevron. All draw [selected] with the interactive tint. The Design System library draws it.
 */
@Composable
fun OpenCodeMenuChip(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: OpenCodeMenuChipLeading? = null,
    selected: Boolean = false,
    variant: OpenCodeMenuChipVariant = OpenCodeMenuChipVariant.Menu,
    enabled: Boolean = true,
    /** Read before the title, such as "Search scope"; the title alone otherwise. */
    accessibilityLabel: String? = null,
) {
    // As tall as a finger needs: the chip stands in the middle of that, and the focus ring goes round all of it.
    val place =
        modifier
            // A screen reader frames all that takes a finger, and not the chip alone.
            .semantics {}
            .defaultMinSize(minHeight = MenuChipMinHeight)
            .openCodeFocusRing(MenuChipShape, enabled)
            .minimumInteractiveComponentSize()
    // The ripple is in the colour of the chip's own words.
    val ink = openCodeColor(if (selected) "interactive" else "text-base")
    OpenCodeLibraryPress(ring = { shape, _ -> Modifier.clip(shape) }, ink = ink, lineOver = true) {
        DSSingleChip(
            item =
                DSChip(
                    label = title,
                    leadingIcon = (leading as? OpenCodeMenuChipLeading.Icon)?.imageVector?.requiredGlyph,
                    leadingLetter = (leading as? OpenCodeMenuChipLeading.Letter)?.libraryLetter(),
                    trailing = if (variant == OpenCodeMenuChipVariant.Menu) DSChipTrailing.menu else DSChipTrailing.none,
                    accessibilityLabel = accessibilityLabel ?: title,
                    role =
                        when (variant) {
                            OpenCodeMenuChipVariant.Menu -> DSChipRole.menu
                            OpenCodeMenuChipVariant.Toggle -> DSChipRole.switch
                            OpenCodeMenuChipVariant.Choice -> DSChipRole.auto
                        },
                ),
            onPress = onClick,
            modifier = place,
            selected = selected,
            selection =
                when (variant) {
                    OpenCodeMenuChipVariant.Menu -> DSChipsSelection.none
                    OpenCodeMenuChipVariant.Toggle -> DSChipsSelection.multiple
                    OpenCodeMenuChipVariant.Choice -> DSChipsSelection.single
                },
            enabled = enabled,
            look = MenuChipLook,
            offersExpand = false,
        )
    }
}

@Composable
private fun OpenCodeMenuChipLeading.Letter.libraryLetter(): DSChipLetter {
    val (fill, color) = accent.badgeColors(LocalOpenCodeDarkTheme.current)
    return DSChipLetter(glyph.text, fill, color)
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeMenuChipPreview() {
    OpenCodeTheme(darkTheme = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
            OpenCodeMenuChip(title = "All projects", onClick = {}, leading = OpenCodeMenuChipLeading.Icon(OpenCodeIcons.Widgets))
            OpenCodeMenuChip(
                title = "acme-invoices",
                onClick = {},
                leading = OpenCodeMenuChipLeading.Letter('A', LetterAccent.Cyan),
                selected = true,
            )
        }
    }
}
