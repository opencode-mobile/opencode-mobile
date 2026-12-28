package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.data.CornerBadge
import dev.opencode.designsystem.components.data.DSBadgePlace
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFixedSize
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.overPicture
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme

enum class DSAvatarSize { small, medium, large, tiny, mini, xl, xxl }

enum class DSAvatarContent { initials, icon, image }

/**
 * A person or thing as [initials], a [glyph] or a picture. The initials also show while [source] is null. Without an
 * [accessibilityLabel] it is decoration, for use next to the name. [badge] is a `DSBadge`, centred on the edge of the circle
 * half way to the end corner at [badgePlace]. A `tiny` one stands beside a line of small text, with one initial at most, and a `mini`
 * one in a line of captions, with no letters: without a picture or a glyph of its own it shows a person. Neither has a badge.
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
    badge: (@Composable () -> Unit)? = null,
    badgePlace: DSBadgePlace = DSBadgePlace.top,
) {
    // Beside large pictures in a list the faces are large too.
    val shown = LocalDSThumbnail.current?.avatar ?: size
    val tiny = shown == DSAvatarSize.tiny
    val mini = shown == DSAvatarSize.mini
    val side = shown.side()
    if (badge != null && !tiny && !mini) {
        // One thing to a screen reader: the person, then what the badge means.
        Box(modifier.semantics(mergeDescendants = true) {}) {
            DSAvatar(initials, Modifier, shown, content, glyph, source, accessibilityLabel)
            CornerBadge(badgePlace, side, EDGE, badge = badge)
        }
        return
    }
    val style = DSTheme.component("avatar")
    val type =
        when (shown) {
            DSAvatarSize.tiny -> DSTheme.type.labelSmall
            DSAvatarSize.xl -> style.text("text").sizedAs(DSTheme.type.title)
            DSAvatarSize.xxl -> style.text("text").sizedAs(DSTheme.type.display)
            else -> style.text("text")
        }
    val picture = source?.takeIf { content == DSAvatarContent.image }
    val fill = dsFill(style.option("fill"), stroke = style.stroke("stroke")).overPicture()
    DSContainer(
        // Behind a picture the fill would only show as a fringe, and hide a border in its own colour.
        fill = if (picture == null) fill else fill.copy(background = onGlass(DSTheme.colors.surfaceSunken)),
        shape = style.shape("radius"),
        modifier =
            modifier
                .clearAndSetSemantics {
                    accessibilityLabel?.let {
                        contentDescription = it
                        role = Role.Image
                    }
                }.size(side),
        contentAlignment = Alignment.Center,
        clipContent = true,
    ) {
        when {
            content == DSAvatarContent.icon ->
                DSGlyphMark(
                    glyph,
                    when (shown) {
                        DSAvatarSize.small, DSAvatarSize.tiny -> DSTheme.size.iconSm
                        DSAvatarSize.medium -> DSTheme.size.iconMd
                        DSAvatarSize.large, DSAvatarSize.xl, DSAvatarSize.xxl -> DSTheme.size.iconLg
                        DSAvatarSize.mini -> DSFixedSize.glyph
                    },
                )
            picture != null ->
                Image(picture, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            mini -> DSGlyphMark(DSGlyph.user, DSFixedSize.glyph)
            else -> {
                val letters = if (tiny) initials.firstLetter() else initials
                DSLabel(letters, type.fitting(letters, side), maxLines = 1, direction = TextDirection.ContentOrLtr)
            }
        }
    }
}

/** How wide an avatar of this size is. */
@Composable
private fun DSAvatarSize.side(): Dp =
    when (this) {
        DSAvatarSize.small -> DSTheme.size.controlSm
        DSAvatarSize.medium -> DSTheme.size.controlMd
        DSAvatarSize.large -> DSTheme.size.controlLg
        DSAvatarSize.tiny -> DSTheme.size.iconMd
        DSAvatarSize.mini -> DSFixedSize.mini
        DSAvatarSize.xl -> DSFixedSize.xl
        DSAvatarSize.xxl -> DSFixedSize.xxl
    }

/** This type at the size of [other]. */
private fun DSTypeRole.sizedAs(other: DSTypeRole): DSTypeRole =
    DSTypeRole(text.copy(fontSize = other.text.fontSize, lineHeight = other.text.lineHeight), family, uppercase)

/** This type, or a smaller one where [letters] would not fit in an avatar [side] across. The avatar does not grow with the text size. */
@Composable
private fun DSTypeRole.fitting(
    letters: String,
    side: Dp,
): DSTypeRole {
    val most =
        with(LocalDensity.current) { (side * letterShare(CHARACTER.findAll(letters).count())).takeIf { it < text.fontSize.toDp() }?.toSp() }
    if (most == null) return this
    return DSTypeRole(text.copy(fontSize = most, lineHeight = most * (text.lineHeight.value / text.fontSize.value)), family, uppercase)
}

/** How much of an avatar's width one em may take, for a number of [characters]. */
internal fun letterShare(characters: Int): Float =
    when (characters) {
        0, 1 -> 0.6f
        2 -> 0.45f
        3 -> 0.36f
        else -> 0.3f
    }

/** The first character as a person sees it: a letter with its accents, or an emoji joined from several. */
internal fun String.firstLetter(): String = CHARACTER.find(this)?.value.orEmpty()

private val CHARACTER = Regex("\\X")

/** How far the edge of a circle is from its box at 45 degrees, as a share of the width. */
private const val EDGE = 0.1464f
