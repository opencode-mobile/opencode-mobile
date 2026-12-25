package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSAvatarSize { small, medium, large }

enum class DSAvatarContent { initials, icon, image }

/**
 * A person or thing as [initials], a [glyph] or a picture. The initials also show while [source] is null. Without an
 * [accessibilityLabel] it is decoration, for use next to the name.
 */
@Composable
fun DSAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    size: DSAvatarSize = DSAvatarSize.small,
    content: DSAvatarContent = DSAvatarContent.initials,
    glyph: DSGlyph = DSGlyph.user,
    source: Painter? = null,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("avatar")
    val type = style.text("text")
    val side =
        when (size) {
            DSAvatarSize.small -> DSTheme.size.controlSm
            DSAvatarSize.medium -> DSTheme.size.controlMd
            DSAvatarSize.large -> DSTheme.size.controlLg
        }
    // Grows with the user's text size, so the initials always fit.
    val textScale =
        with(LocalDensity.current) {
            type.text.fontSize
                .toDp()
                .value / type.text.fontSize.value
        }
    val picture = source?.takeIf { content == DSAvatarContent.image }
    val fill = dsFill(style.option("fill"), stroke = style.stroke("stroke"))
    DSContainer(
        // Behind a picture the fill would only show as a fringe, and hide a border in its own colour.
        fill = if (picture == null) fill else fill.copy(background = DSTheme.colors.surfaceSunken),
        shape = style.shape("radius"),
        modifier =
            modifier
                .clearAndSetSemantics {
                    accessibilityLabel?.let {
                        contentDescription = it
                        role = Role.Image
                    }
                }.size(side * maxOf(1f, textScale)),
        contentAlignment = Alignment.Center,
        clipContent = true,
    ) {
        when {
            content == DSAvatarContent.icon ->
                DSGlyphMark(
                    glyph,
                    when (size) {
                        DSAvatarSize.small -> DSTheme.size.iconSm
                        DSAvatarSize.medium -> DSTheme.size.iconMd
                        DSAvatarSize.large -> DSTheme.size.iconLg
                    },
                )
            picture != null ->
                Image(picture, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else -> DSLabel(initials, type, maxLines = 1)
        }
    }
}
