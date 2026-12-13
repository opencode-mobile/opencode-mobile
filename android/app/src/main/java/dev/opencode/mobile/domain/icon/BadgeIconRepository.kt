package dev.opencode.mobile.domain.icon

import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The badge icons of the saved servers and their projects, re-read whenever the Connection
 * Profile store changes. Each read resolves the automatic colors and stores them when they
 * differ, so a color stays put as items come and go (and the first read migrates old installs).
 */
@Singleton
class BadgeIconRepository
    @Inject
    constructor(
        private val store: ConnectionProfileStore,
    ) {
        // Process-lifetime, like the store it mirrors; sharing stops when nobody watches.
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        val snapshot: StateFlow<BadgeIconSnapshot> =
            store
                .configurationRevisions()
                .onStart { emit(Unit) }
                .conflate()
                .mapLatest { readSnapshot() }
                .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BadgeIconSnapshot.Empty)

        suspend fun setServerIcon(
            profileId: String,
            icon: ItemIcon?,
        ) = store.setServerIcon(profileId, icon?.orNullIfAutomatic())

        suspend fun setProjectIcon(
            profileId: String,
            path: String,
            icon: ItemIcon?,
        ) = store.setProjectIcon(profileId, path, icon?.orNullIfAutomatic())

        internal suspend fun readSnapshot(): BadgeIconSnapshot {
            val catalog = store.catalogWithoutPasswords()
            val records = store.badgeIconRecords()
            val servers =
                BadgeIconScope(
                    keys = catalog.profiles.map { profile -> profile.id.ifBlank { profile.displayName } },
                    icons =
                        catalog.profiles
                            .mapNotNull { profile -> profile.icon?.let { profile.id.ifBlank { profile.displayName } to it } }
                            .toMap(),
                    stored = records.serverColors,
                )
            val projects =
                catalog.profiles.filter { it.id.isNotBlank() }.associate { profile ->
                    profile.id to
                        BadgeIconScope(
                            keys = store.addedWorktreesForProfile(profile.id, profile.baseUrl).distinct(),
                            icons = records.projectIcons[profile.id].orEmpty(),
                            stored = records.projectColors[profile.id].orEmpty(),
                        )
                }
            persistChanges(servers, projects)
            // The snapshot holds what is now stored, so an editor preview resolves against it.
            return BadgeIconSnapshot(
                activeProfileId = catalog.activeId,
                servers = servers.copy(stored = servers.resolution.nextStored),
                projects = projects.mapValues { (_, scope) -> scope.copy(stored = scope.resolution.nextStored) },
            )
        }

        private suspend fun persistChanges(
            servers: BadgeIconScope,
            projects: Map<String, BadgeIconScope>,
        ) {
            val serverChange = servers.resolution.nextStored.takeIf { it != servers.stored }
            val projectChanges =
                projects
                    .filterValues { scope -> scope.resolution.nextStored != scope.stored }
                    .mapValues { (_, scope) -> scope.resolution.nextStored }
            if (serverChange == null && projectChanges.isEmpty()) return
            try {
                // The write changes the store again; the next read finds nothing to change.
                store.saveBadgeColors(serverChange, projectChanges)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Colors still resolve from this read; the next change retries the write.
                DiagnosticLog.warning(DiagnosticLogArea.Connection, "badge colors were not stored", error)
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
