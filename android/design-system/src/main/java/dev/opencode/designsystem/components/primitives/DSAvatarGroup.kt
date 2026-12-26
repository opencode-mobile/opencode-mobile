package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Density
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
)

/**
 * A few people or things in one line. More than four end in a count of the rest. A screen reader reads the group as one: its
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
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
        Row(
            modifier =
                modifier.clearAndSetSemantics {
                    if (label.isNotEmpty()) {
                        contentDescription = label
                        role = Role.Image
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(DSTheme.component("avatarGroup").space("gap")),
        ) {
            avatars.take(shown).forEach { DSAvatar(it.initials, size = size, content = it.content, glyph = it.glyph, source = it.source) }
            if (rest > 0) DSAvatar("+$rest", size = size)
        }
    }
}

/** How many of [count] avatars are drawn, and the number in the last place for those that are not, 0 when all are. */
internal fun avatarPlaces(count: Int): Pair<Int, Int> =
    if (count <= PLACES) count to 0 else PLACES - 1 to (count - PLACES + 1).coerceAtMost(MOST)

private const val PLACES = 4
private const val MOST = 99
