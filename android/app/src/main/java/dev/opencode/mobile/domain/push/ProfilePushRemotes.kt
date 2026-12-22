package dev.opencode.mobile.domain.push

import dev.opencode.mobile.data.remote.SessionsApi
import dev.opencode.mobile.domain.connection.ConnectionProbing
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileIdentity
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.connection.ServerAddressProbe
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.network.KtorClientFactory
import dev.opencode.mobile.network.ServerConnection
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reaches any saved Connection Profile's server with its stored credentials, not only the active
 * one: a push can arrive for, and a notification button can answer, any profile. Each call opens
 * its own client and closes it afterwards.
 */
@Singleton
class ProfilePushRemotes
    @Inject
    constructor(
        private val profileStore: ConnectionProfileStore,
        private val json: Json,
        private val probing: ConnectionProbing,
    ) : PushRemoteProvider {
        override suspend fun <T> withRemote(
            profileId: String,
            block: suspend (PushRemote) -> T,
        ): T? {
            val profile = profile(profileId) ?: return null
            return withRemote(profile, block)
        }

        /**
         * Registration and unregistering, at the saved address that answers now ([PushAddress],
         * #1176), with the protocol detected there.
         */
        suspend fun <T> withRemote(
            profile: ConnectionProfile,
            block: suspend (PushRemote) -> T,
        ): T {
            val target = PushAddress.reachable(profile, probing)
            if (target.serverProtocol == ServerProtocol.V1) return block(UnsupportedPushRemote)
            return withClient(target) { client -> block(HttpPushRemote(client, json)) }
        }

        /**
         * The profile's v2 session API, for replies from a notification and for reconcile; null
         * when the profile is gone. A profile with several saved addresses is asked at the one
         * that answers now ([PushAddress]), since the phone may have left the stored one's network.
         */
        suspend fun <T> withSessions(
            profileId: String,
            block: suspend (SessionsApi) -> T,
        ): T? {
            val profile = profile(profileId) ?: return null
            return withClient(PushAddress.reachable(profile, probing)) { client -> block(SessionsApi(client, json)) }
        }

        /** A provider bound to [profile] as it is now, for use after its credentials are deleted. */
        fun boundTo(profile: ConnectionProfile): PushRemoteProvider =
            object : PushRemoteProvider {
                override suspend fun <T> withRemote(
                    profileId: String,
                    block: suspend (PushRemote) -> T,
                ): T? = if (profileId == profile.id) withRemote(profile, block) else null
            }

        suspend fun profile(profileId: String): ConnectionProfile? = profileStore.listProfiles().firstOrNull { it.id == profileId }

        /** Every saved profile, in the order the Servers screen lists them. */
        suspend fun profiles(): List<ConnectionProfile> = profileStore.listProfiles()

        /**
         * One check of [profile]'s server for the Notifications screen (#1273): its protocol and
         * opencode version from the health probe, then, on v2, whether it offers core push. Asked at
         * the saved address that answers now ([PushAddress]). Throws when the server can't be reached.
         */
        suspend fun probePush(profile: ConnectionProfile): ServerPushProbe {
            val target = PushAddress.reachable(profile, probing)
            val server = probing.probeServer(ServerConnection.fromProfile(target))
            if (server.protocol == ServerProtocol.V1) {
                return ServerPushProbe(ServerProtocol.V1, server.version, PushAvailability.Unsupported)
            }
            val availability =
                withClient(target.copy(serverProtocol = server.protocol)) { client -> HttpPushRemote(client, json).availability() }
            return ServerPushProbe(server.protocol, server.version, availability)
        }

        private suspend fun <T> withClient(
            profile: ConnectionProfile,
            block: suspend (HttpClient) -> T,
        ): T {
            val client = KtorClientFactory.create(ServerConnection.fromProfile(profile), json, allowRedirects = false)
            return try {
                block(client)
            } finally {
                client.close()
            }
        }
    }

/** What one check of a server says about notifications (#1273). [version] is null when the server didn't say. */
data class ServerPushProbe(
    val protocol: ServerProtocol,
    val version: String?,
    val availability: PushAvailability,
)

/**
 * Which of a profile's saved addresses a notification reply, a reconcile or a registration goes
 * to (#1171, #1176). The app's own choice
 * ([ServerAddressProbe.reachableProfile]: Tailscale first, credentials to one host only) is run
 * again here, because a reply can come hours after the app last checked and on another network.
 * Nothing is stored: the active connection keeps its own address.
 */
object PushAddress {
    /** Leaves room for the reply itself inside the 8 s a notification action gets. */
    const val CHECK_BUDGET_MS = 5_000L

    /**
     * [profile] at the address that answers now. The stored address stays when the profile has one
     * address, when none answers, or when the check takes longer than [budgetMs].
     */
    suspend fun reachable(
        profile: ConnectionProfile,
        probing: ConnectionProbing,
        budgetMs: Long = CHECK_BUDGET_MS,
    ): ConnectionProfile {
        if (ConnectionProfileIdentity.normalizeServerUrls(profile.serverUrls).size < 2) return profile
        return try {
            withTimeoutOrNull(budgetMs) { ServerAddressProbe.reachableProfile(profile, probing) } ?: profile
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            profile
        }
    }
}
