package dev.opencode.mobile.domain.session

import dev.opencode.mobile.data.remote.dto.ApiSessionActiveDto
import dev.opencode.mobile.domain.event.ResumeTiming
import dev.opencode.mobile.domain.event.SyncRouteClass
import dev.opencode.mobile.domain.filesystem.MissingFolderStore
import dev.opencode.mobile.domain.live.LiveStoreScope
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.sync.SyncCoordinator
import dev.opencode.mobile.network.ActiveConnectionManager
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-wide v2 read sharing behind [V2SessionRemote]: the cached `/api/location` answers and
 * the coalesced `/api/session/active` read. One instance, so every repository shares them.
 */
@Singleton
class V2SessionReads
    @Inject
    constructor(
        sessionCache: SessionCache,
        syncCoordinator: SyncCoordinator,
        activeConnectionManager: ActiveConnectionManager,
        liveStoreScope: LiveStoreScope,
        missingFolders: MissingFolderStore,
    ) {
        val location: V2LocationCache =
            V2LocationCache(
                connectionKey = activeConnectionManager::connectionIdentity,
                seed = { directory -> sessionCache.seedListScope(directory) },
                persist = { directory, scope -> sessionCache.rememberListScope(directory, scope) },
                revalidateInBackground = { block ->
                    liveStoreScope.coroutineScope.launch { syncCoordinator.runBackground(block) }
                },
                onFolderAnswer = missingFolders::record,
                onRequest = { ResumeTiming.countRequest(SyncRouteClass.Location) },
            )

        val activeSessions: CoalescedRead<Map<String, ApiSessionActiveDto>> = CoalescedRead(liveStoreScope.coroutineScope)
    }
