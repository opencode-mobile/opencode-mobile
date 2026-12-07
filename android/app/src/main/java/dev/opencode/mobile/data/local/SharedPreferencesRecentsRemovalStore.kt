package dev.opencode.mobile.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.home.RecentsRemoval
import dev.opencode.mobile.domain.home.RecentsRemovalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remove from Recents (#1217), one JSON list per Connection Profile id. Holds session ids and
 * timestamps only, no titles or server content. Reads are cached in memory; writes go to disk
 * off the caller's thread.
 */
@Singleton
class SharedPreferencesRecentsRemovalStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val json: Json,
    ) : RecentsRemovalStore {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private val cache = ConcurrentHashMap<String, List<RecentsRemoval>>()

        @OptIn(ExperimentalCoroutinesApi::class)
        private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

        override fun load(profileId: String): List<RecentsRemoval> = cache.getOrPut(profileId) { read(profileId) }

        override fun save(
            profileId: String,
            removals: List<RecentsRemoval>,
        ) {
            val snapshot = removals.toList()
            cache[profileId] = snapshot
            writes.launch { write(profileId, snapshot) }
        }

        private fun read(profileId: String): List<RecentsRemoval> {
            val raw = prefs.getString(key(profileId), null) ?: return emptyList()
            return runCatching { json.decodeFromString<List<StoredRemoval>>(raw).map { it.toDomain() } }
                .getOrElse { error ->
                    // The type only: the stored text holds session ids and the error may quote it.
                    DiagnosticLog.warning(
                        DiagnosticLogArea.Session,
                        "Recents removals unreadable (${error::class.simpleName}); starting with none",
                    )
                    emptyList()
                }
        }

        private fun write(
            profileId: String,
            removals: List<RecentsRemoval>,
        ) {
            val editor = prefs.edit()
            if (removals.isEmpty()) {
                editor.remove(key(profileId))
            } else {
                editor.putString(key(profileId), json.encodeToString(removals.map(StoredRemoval::from)))
            }
            editor.apply()
        }

        private fun key(profileId: String): String = "$KEY_PREFIX$profileId"

        @Serializable
        private data class StoredRemoval(
            val sessionId: String,
            val updatedAtMs: Long,
            val removedAtMs: Long,
        ) {
            fun toDomain() = RecentsRemoval(sessionId = sessionId, updatedAtEpochMs = updatedAtMs, removedAtEpochMs = removedAtMs)

            companion object {
                fun from(removal: RecentsRemoval) =
                    StoredRemoval(
                        sessionId = removal.sessionId,
                        updatedAtMs = removal.updatedAtEpochMs,
                        removedAtMs = removal.removedAtEpochMs,
                    )
            }
        }

        companion object {
            private const val PREFS_NAME = "recents_removals"
            private const val KEY_PREFIX = "profile:"
        }
    }
