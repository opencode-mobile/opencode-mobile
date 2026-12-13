package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import dev.opencode.mobile.domain.icon.BadgeColorAssignment
import dev.opencode.mobile.theme.LetterAccent

/**
 * The server or project a badge stands for. [key] is the profile id for a server (its name when
 * the id is empty) and the project's path for a project; [name] gives the letter.
 * [profileId] picks the server whose projects scope a project belongs to; null is the active one.
 */
@Immutable
data class BadgeSubject(
    val kind: Kind,
    val key: String,
    val name: String,
    val profileId: String? = null,
) {
    enum class Kind { Server, Project }

    companion object {
        fun server(
            profileId: String,
            name: String,
        ): BadgeSubject = BadgeSubject(Kind.Server, profileId.ifBlank { name }, name)

        fun project(
            path: String,
            name: String,
            profileId: String? = null,
        ): BadgeSubject = BadgeSubject(Kind.Project, path, name, profileId)
    }
}

/** A badge's glyph and accent, ready for the badge components. */
@Immutable
data class ResolvedBadge(
    val glyph: BadgeGlyph,
    val accent: LetterAccent,
)

/** Resolves a [BadgeSubject] to what its badge shows. The app provides one source for every badge. */
@Immutable
fun interface BadgeResolver {
    fun resolve(subject: BadgeSubject): ResolvedBadge
}

/**
 * The letter and the key's starting accent, for previews and the gallery, where no saved
 * servers or projects exist.
 */
object AutomaticBadgeResolver : BadgeResolver {
    override fun resolve(subject: BadgeSubject): ResolvedBadge =
        ResolvedBadge(
            glyph = BadgeGlyph.letterOf(subject.name),
            accent = BadgeColorAssignment.provisional(subject.key, emptyMap()),
        )
}

val LocalBadgeResolver = compositionLocalOf<BadgeResolver> { AutomaticBadgeResolver }

/** What [subject]'s badge shows, from the app's badge source. */
@Composable
@ReadOnlyComposable
fun resolvedBadge(subject: BadgeSubject): ResolvedBadge = LocalBadgeResolver.current.resolve(subject)

/** A list row's 32 dp badge for [subject], from the app's badge source. */
@Composable
@ReadOnlyComposable
fun badgeDecorator(
    subject: BadgeSubject,
    statusDot: OpenCodeListItemStatusTone? = null,
): StartDecorator.Letter =
    resolvedBadge(subject).let { badge -> StartDecorator.Letter(glyph = badge.glyph, accent = badge.accent, statusDot = statusDot) }
