package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.spec.DSAvatarLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/** One of a [DSAvatarGroup], drawn as a `DSAvatar`. A screen reader reads its [name]. */
@Immutable
class DSAvatarGroupItem(
    val name: String,
    val initials: String,
    val content: DSAvatarContent = DSAvatarContent.initials,
    val glyph: DSGlyph = DSGlyph.user,
    val source: Painter? = null,
    val look: DSAvatarLook? = null,
)

/**
 * A few people or things in one line. More than four end in a count of the rest, or in the `more` glyph with `tiny` ones, which have no
 * room for a number. A style may let each lie under the one before it. A screen reader reads the group as one: its
 * [accessibilityLabel], or every name. It keeps its size with large text.
 */
@Composable
fun DSAvatarGroup(
    avatars: List<DSAvatarGroupItem>,
    modifier: Modifier = Modifier,
    size: DSAvatarSize = DSAvatarSize.small,
    accessibilityLabel: String? = null,
) {
    val (shown, rest) = avatarPlaces(avatars.size)
    val label = accessibilityLabel ?: avatars.map { it.name }.filter { it.isNotBlank() }.joinToString()
    val style = DSTheme.component("avatarGroup")
    val overlap = style.space("overlap")
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
        Row(
            modifier =
                modifier.clearAndSetSemantics {
                    if (label.isNotEmpty()) {
                        contentDescription = label
                        role = Role.Image
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(if (overlap > 0.dp) -overlap else style.space("gap")),
        ) {
            avatars.take(shown).forEachIndexed { index, it ->
                Under(index, size, overlap, it.look) {
                    DSAvatar(it.initials, size = size, content = it.content, glyph = it.glyph, source = it.source, look = it.look)
                }
            }
            if (rest > 0) {
                Under(shown, size, overlap) {
                    if (size == DSAvatarSize.tiny) {
                        DSAvatar("", size = size, content = DSAvatarContent.icon, glyph = DSGlyph.more)
                    } else {
                        DSAvatar("+$rest", size = size)
                    }
                }
            }
        }
    }
}

/**
 * The avatar in the place [index], which lies [overlap] under the one before it. A round one is cut out round that one with a little room,
 * so that two of one colour stay two, and the letters of the next stand in the middle of what is left to see.
 */
@Composable
private fun Under(
    index: Int,
    size: DSAvatarSize,
    overlap: Dp,
    look: DSAvatarLook? = null,
    avatar: @Composable () -> Unit,
) {
    if (overlap <= 0.dp) return avatar()
    val style = DSTheme.component("avatar", look)
    val side = LocalDSThumbnail.current?.avatar?.side(style) ?: size.side(style)
    val round = style.radius("radius") * 2 >= side
    val room = DSTheme.stroke.thin
    val cut =
        if (index == 0 || !round) {
            Modifier
        } else {
            Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                val middle = overlap.toPx() - this.size.height / 2
                val x = if (layoutDirection == LayoutDirection.Rtl) this.size.width - middle else middle
                drawCircle(Color.Black, this.size.height / 2 + room.toPx(), Offset(x, this.size.height / 2), blendMode = BlendMode.Clear)
            }
        }
    CompositionLocalProvider(LocalAvatarCovered provides if (index == 0) 0.dp else overlap) {
        Box(Modifier.zIndex(-index.toFloat()).then(cut)) { avatar() }
    }
}

/** How many of [count] avatars are drawn, and the number in the last place for those that are not, 0 when all are. */
internal fun avatarPlaces(count: Int): Pair<Int, Int> =
    if (count <= PLACES) count to 0 else PLACES - 1 to (count - PLACES + 1).coerceAtMost(MOST)

private const val PLACES = 4
private const val MOST = 99
