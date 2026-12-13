package dev.opencode.mobile.domain.connection

import dev.opencode.mobile.domain.icon.ItemIcon
import java.util.UUID

class DuplicateConnectionProfileException(
    val conflictingId: String,
) : IllegalStateException("A Connection Profile for this server and username already exists")

data class ConnectionProfileCatalog(
    val profiles: List<ConnectionProfile> = emptyList(),
    val activeId: String? = null,
) {
    fun activeProfile(): ConnectionProfile? = profiles.firstOrNull { it.id == activeId }

    fun save(profile: ConnectionProfile): ConnectionProfileCatalog {
        val normalizedUrl = ConnectionProfileIdentity.normalizeBaseUrl(profile.baseUrl)
        val username = ConnectionProfileIdentity.normalizeUsername(profile.username)
        val id = profile.id.ifBlank { UUID.randomUUID().toString() }
        // The icon changes only through setIcon: a form save does not carry it.
        val existing = profiles.firstOrNull { it.id == id }
        val stored =
            profile.copy(
                icon = if (existing != null) existing.icon else profile.icon?.orNullIfAutomatic(),
                id = id,
                baseUrl = normalizedUrl,
                username = username,
                name = profile.name.trim(),
                serverUrls = ConnectionProfileIdentity.normalizeServerUrls(profile.serverUrls),
            )
        val conflict =
            profiles.firstOrNull { existing ->
                existing.id != id && ConnectionProfileIdentity.overlapsConnection(existing, stored)
            }
        if (conflict != null) {
            throw DuplicateConnectionProfileException(conflict.id)
        }
        val existingIndex = profiles.indexOfFirst { it.id == id }
        val nextProfiles =
            if (existingIndex < 0) {
                profiles + stored
            } else {
                profiles.toMutableList().also { it[existingIndex] = stored }
            }
        val nextActive = if (existingIndex < 0 || activeId == null) id else activeId
        return copy(profiles = nextProfiles, activeId = nextActive)
    }

    /** Sets or clears (null) [id]'s badge icon; an automatic icon is stored as none. */
    fun setIcon(
        id: String,
        icon: ItemIcon?,
    ): ConnectionProfileCatalog {
        if (profiles.none { it.id == id }) return this
        return copy(profiles = profiles.map { if (it.id == id) it.copy(icon = icon?.orNullIfAutomatic()) else it })
    }

    fun apply(id: String): ConnectionProfileCatalog {
        if (profiles.none { it.id == id }) return this
        return copy(activeId = id)
    }

    fun remove(id: String): ConnectionProfileCatalog {
        val index = profiles.indexOfFirst { it.id == id }
        if (index < 0) return this
        val remaining = profiles.filterNot { it.id == id }
        val nextActive =
            when {
                remaining.isEmpty() -> null
                activeId != id -> activeId
                else -> remaining[minOf(index, remaining.lastIndex)].id
            }
        return copy(profiles = remaining, activeId = nextActive)
    }
}
