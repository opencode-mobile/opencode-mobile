package dev.opencode.mobile.domain.icon

import dev.opencode.mobile.theme.LetterAccent
import kotlinx.serialization.Serializable

/**
 * A server's or project's custom badge: one [emoji] instead of the name's letter, and a picked
 * [color]. Null [emoji] keeps the letter; null [color] keeps the automatic color. Both null is
 * automatic, which is stored as no icon at all.
 */
data class ItemIcon(
    val emoji: String? = null,
    val color: LetterAccent? = null,
) {
    val isAutomatic: Boolean
        get() = emoji == null && color == null

    /** Null for an automatic icon, so storage never holds an empty object. */
    fun orNullIfAutomatic(): ItemIcon? = takeUnless { it.isAutomatic }

    companion object {
        val Automatic = ItemIcon()
    }
}

/** Stored form shared with iOS: `{"emoji":"🚀","color":"blue"}`, either key optional. */
@Serializable
data class StoredItemIcon(
    val emoji: String? = null,
    val color: String? = null,
)

fun ItemIcon.toStored(): StoredItemIcon = StoredItemIcon(emoji = emoji, color = color?.id)

/** Null when nothing usable is left: an invalid emoji or an unknown color reads as automatic. */
fun StoredItemIcon.toItemIcon(): ItemIcon? =
    ItemIcon(
        emoji = emoji?.takeIf(BadgeEmoji::isSingleEmoji),
        color = LetterAccent.fromId(color),
    ).orNullIfAutomatic()
