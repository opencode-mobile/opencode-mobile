package dev.opencode.mobile.domain.push

import dev.opencode.mobile.data.remote.SessionsApi
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.network.KtorClientFactory
import dev.opencode.mobile.network.ServerConnection
import io.ktor.client.HttpClient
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
    ) : PushRemoteProvider {
        override suspend fun <T> withRemote(
            profileId: String,
            block: suspend (PushRemote) -> T,
        ): T? {
            val profile = profile(profileId) ?: return null
            return withRemote(profile, block)
        }

        suspend fun <T> withRemote(
            profile: ConnectionProfile,
            block: suspend (PushRemote) -> T,
        ): T {
            if (profile.serverProtocol == ServerProtocol.V1) return block(UnsupportedPushRemote)
            return withClient(profile) { client -> block(HttpPushRemote(client, json)) }
        }

        /** The profile's v2 session API, for replies from a notification; null when the profile is gone. */
        suspend fun <T> withSessions(
            profileId: String,
            block: suspend (SessionsApi) -> T,
        ): T? {
            val profile = profile(profileId) ?: return null
            return withClient(profile) { client -> block(SessionsApi(client, json)) }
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
