package dev.opencode.mobile.domain.push

import dev.opencode.mobile.domain.connection.ConnectionProbing
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.project.ServerProbeError
import dev.opencode.mobile.network.ServerConnection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PushAddressTest {
    private val lan = "http://192.168.1.2:4096"
    private val tailscale = "http://100.64.0.3:4096"
    private val profile =
        ConnectionProfile(
            baseUrl = lan,
            username = "opencode",
            password = "test-password",
            serverProtocol = ServerProtocol.V2,
            id = "profile-1",
            serverUrls = listOf(lan, tailscale),
        )

    @Test
    fun aReplyGoesToTheOtherSavedAddressWhenTheStoredOneIsUnreachable() =
        runTest {
            val probing = FakeProbing(silentHosts = setOf("192.168.1.2"))
            val reachable = PushAddress.reachable(profile, probing)
            assertEquals(tailscale, reachable.baseUrl.trimEnd('/'))
            assertEquals("profile-1", reachable.id)
            assertEquals("test-password", reachable.password)
            // The password went to the address that answered, and only there.
            assertEquals(listOf(tailscale), probing.authenticated.map { it.trimEnd('/') })
        }

    @Test
    fun theStoredAddressStaysWhenItIsTheOnlyOneThatAnswers() =
        runTest {
            val probing = FakeProbing(silentHosts = setOf("100.64.0.3"))
            assertEquals(profile, PushAddress.reachable(profile, probing))
        }

    @Test
    fun theStoredAddressStaysWhenNothingAnswers() =
        runTest {
            val probing = FakeProbing(silentHosts = setOf("192.168.1.2", "100.64.0.3"))
            assertEquals(profile, PushAddress.reachable(profile, probing))
            assertTrue(probing.authenticated.isEmpty())
        }

    @Test
    fun aProfileWithOneAddressIsNotProbed() =
        runTest {
            val probing = FakeProbing()
            val single = profile.copy(serverUrls = listOf(lan))
            assertEquals(single, PushAddress.reachable(single, probing))
            assertEquals(profile.copy(serverUrls = emptyList()), PushAddress.reachable(profile.copy(serverUrls = emptyList()), probing))
            assertTrue(probing.authenticated.isEmpty() && probing.unauthenticated.isEmpty())
        }

    @Test
    fun aCheckThatOutlastsItsBudgetFallsBackToTheStoredAddress() =
        runTest {
            val probing = FakeProbing(answerDelayMs = 60_000)
            assertEquals(profile, PushAddress.reachable(profile, probing))
            assertEquals(PushAddress.CHECK_BUDGET_MS, currentTime)
        }

    @Test
    fun registrationUsesTheOtherSavedAddressAndTheProtocolFoundThere() =
        runTest {
            // A v1 server at the address that answers gets the unsupported remote: no request is made.
            val probing = FakeProbing(silentHosts = setOf("192.168.1.2"), answers = ServerProtocol.V1)
            val remotes = ProfilePushRemotes(NoProfiles, Json, probing)
            val seen = remotes.boundTo(profile).withRemote(profile.id) { it }
            assertTrue(seen === UnsupportedPushRemote)
            assertEquals(listOf(tailscale), probing.authenticated.map { it.trimEnd('/') })
        }

    private object NoProfiles : ConnectionProfileStore {
        override suspend fun activeProfile(): ConnectionProfile? = null

        override suspend fun saveProfile(profile: ConnectionProfile) = Unit

        override suspend fun addedWorktrees(serverBaseUrl: String): List<String> = emptyList()

        override suspend fun addWorktree(
            serverBaseUrl: String,
            worktree: String,
        ) = Unit

        override suspend fun removeWorktree(
            serverBaseUrl: String,
            worktree: String,
        ) = Unit

        override suspend fun setAddedWorktrees(
            serverBaseUrl: String,
            worktrees: List<String>,
        ) = Unit

        override suspend fun clearAll() = Unit
    }

    private class FakeProbing(
        private val silentHosts: Set<String> = emptySet(),
        private val answerDelayMs: Long = 0,
        private val answers: ServerProtocol = ServerProtocol.V2,
    ) : ConnectionProbing {
        val unauthenticated = mutableListOf<String>()
        val authenticated = mutableListOf<String>()

        override suspend fun probe(connection: ServerConnection): ServerProtocol {
            val url = connection.baseUrl
            val hasPassword = !connection.password.isNullOrEmpty()
            synchronized(this) {
                if (hasPassword) authenticated += url else unauthenticated += url
            }
            delay(answerDelayMs)
            if (silentHosts.any { url.contains(it) }) throw ServerProbeError.Transport(IllegalStateException("down"))
            if (hasPassword) return answers
            throw ServerProbeError.Http(401, "Unauthorized")
        }
    }
}
