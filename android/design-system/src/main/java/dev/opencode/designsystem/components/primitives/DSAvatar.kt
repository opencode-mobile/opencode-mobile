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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.overPicture
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

enum class DSAvatarSize { small, medium, large, tiny }

enum class DSAvatarContent { initials, icon, image }

/**
 * A person or thing as [initials], a [glyph] or a picture. The initials also show while [source] is null. Without an
 * [accessibilityLabel] it is decoration, for use next to the name. [badge] is a `DSBadge`, centred on the edge of the circle
 * half way to the top end corner. A `tiny` one stands beside a line of small text, with one initial at most and no badge.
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
) {
    val tiny = size == DSAvatarSize.tiny
    if (badge != null && !tiny) {
        Box(modifier) {
            DSAvatar(initials, Modifier, size, content, glyph, source, accessibilityLabel)
            Box(Modifier.matchParentSize().onAvatarEdge()) { badge() }
        }
        return
    }
    val style = DSTheme.component("avatar")
    val type = if (tiny) DSTheme.type.labelSmall else style.text("text")
    val side =
        when (size) {
            DSAvatarSize.small -> DSTheme.size.controlSm
            DSAvatarSize.medium -> DSTheme.size.controlMd
            DSAvatarSize.large -> DSTheme.size.controlLg
            DSAvatarSize.tiny -> DSTheme.size.iconMd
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
                    when (size) {
                        DSAvatarSize.small, DSAvatarSize.tiny -> DSTheme.size.iconSm
                        DSAvatarSize.medium -> DSTheme.size.iconMd
                        DSAvatarSize.large -> DSTheme.size.iconLg
                    },
                )
            picture != null ->
                Image(picture, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else -> {
                val letters = if (tiny) initials.firstLetter() else initials
                DSLabel(letters, type.fitting(letters, side), maxLines = 1, direction = TextDirection.ContentOrLtr)
            }
        }
    }
}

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

/** Puts the middle of what is inside on a circle's edge at 45 degrees, towards the top end corner. */
private fun Modifier.onAvatarEdge(): Modifier =
    layout { measurable, constraints ->
        // Asked how wide it would like to be: it takes no room of its own.
        if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) return@layout layout(0, 0) {}
        val badge = measurable.measure(Constraints())
        val side = constraints.maxWidth
        layout(side, constraints.maxHeight) {
            badge.placeRelative((side * (1 - EDGE)).roundToInt() - badge.width / 2, (side * EDGE).roundToInt() - badge.height / 2)
        }
    }

/** How far the edge of a circle is from its box at 45 degrees, as a share of the width. */
private const val EDGE = 0.1464f
