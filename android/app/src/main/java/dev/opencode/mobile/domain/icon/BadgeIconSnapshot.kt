package dev.opencode.mobile.domain.icon

import androidx.compose.runtime.Immutable
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.ui.components.BadgeGlyph
import dev.opencode.mobile.ui.components.BadgeResolver
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.ui.components.ResolvedBadge

/**
 * One badge scope (the saved servers, or one server's projects): its keys in order, their
 * custom icons, the stored automatic colors, and every key's resolved color.
 */
@Immutable
data class BadgeIconScope(
    val keys: List<String> = emptyList(),
    val icons: Map<String, ItemIcon> = emptyMap(),
    val stored: Map<String, String> = emptyMap(),
) {
    val resolution: BadgeColorResolution by lazy {
        BadgeColorAssignment.resolve(keys.map { BadgeColorItem(it, icons[it]?.color) }, stored)
    }

    fun icon(key: String): ItemIcon? = icons[key]

    /** [key]'s color; a key outside the scope gets the least-used accent from its hash slot. */
    fun color(key: String): LetterAccent = resolution.colors[key] ?: BadgeColorAssignment.provisional(key, resolution.usage())

    /**
     * [key]'s color with [draft] in place of its icon, resolved against a copy of the stored
     * colors, and how many other items use each accent. The store is not touched.
     */
    fun preview(
        key: String,
        draft: ItemIcon,
    ): BadgeIconPreview {
        val previewKeys = if (key in keys) keys else keys + key
        val items = previewKeys.map { BadgeColorItem(it, if (it == key) draft.color else icons[it]?.color) }
        val resolved = BadgeColorAssignment.resolve(items, stored)
        val others =
            resolved.colors
                .filterKeys { it != key }
                .values
                .groupingBy { it }
                .eachCount()
        return BadgeIconPreview(color = resolved.colors.getValue(key), othersUsing = others)
    }
}

/** The editor's live result: the draft's color and each accent's count among the others. */
data class BadgeIconPreview(
    val color: LetterAccent,
    val othersUsing: Map<LetterAccent, Int>,
)

/**
 * Every badge's icon and color: the one source the app's badges read. The saved servers form one
 * scope and each server's projects another.
 */
@Immutable
data class BadgeIconSnapshot(
    val activeProfileId: String? = null,
    val servers: BadgeIconScope = BadgeIconScope(),
    val projects: Map<String, BadgeIconScope> = emptyMap(),
) : BadgeResolver {
    fun projectScope(profileId: String?): BadgeIconScope = projects[profileId ?: activeProfileId] ?: BadgeIconScope()

    fun scopeOf(subject: BadgeSubject): BadgeIconScope =
        when (subject.kind) {
            BadgeSubject.Kind.Server -> servers
            BadgeSubject.Kind.Project -> projectScope(subject.profileId)
        }

    override fun resolve(subject: BadgeSubject): ResolvedBadge {
        val scope = scopeOf(subject)
        return badgeFor(subject, scope.icon(subject.key), scope.color(subject.key))
    }

    companion object {
        val Empty = BadgeIconSnapshot()

        /** The badge [icon] gives [subject] in [color]: its emoji, or the name's letter. */
        fun badgeFor(
            subject: BadgeSubject,
            icon: ItemIcon?,
            color: LetterAccent,
        ): ResolvedBadge =
            ResolvedBadge(
                glyph = icon?.emoji?.let(BadgeGlyph::Emoji) ?: BadgeGlyph.letterOf(subject.name),
                accent = color,
            )
    }
}
