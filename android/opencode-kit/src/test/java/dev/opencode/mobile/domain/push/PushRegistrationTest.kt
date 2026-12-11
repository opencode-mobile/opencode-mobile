package dev.opencode.mobile.domain.push

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class PushRegistrationTest {
    private val day = 24L * 60 * 60 * 1000
    private val origin = "https://relay.example.com"
    private val profile = "profile-1"

    private class MemoryStore : PushRegistrationStore {
        val records = linkedMapOf<String, PushRegistrationRecord>()

        override suspend fun all(): List<PushRegistrationRecord> = records.values.toList()

        override suspend fun put(record: PushRegistrationRecord) {
            records[record.profileId] = record
        }

        override suspend fun remove(profileId: String) {
            records.remove(profileId)
        }
    }

    private inner class FakeRelay : RelayClient {
        val calls = mutableListOf<Triple<String, String, String>>()
        var failure: RelayException? = null

        override suspend fun register(
            token: String,
            platform: String,
            ref: String,
        ): RelayCallback {
            failure?.let { throw it }
            calls += Triple(token, platform, ref)
            return RelayCallback("$origin/v2/notify/sealed${calls.size}", clock.now + 30 * day)
        }
    }

    private class FakeRemote : PushRemote {
        var availability = PushAvailability.Offered

        /** Every call fails as if the server couldn't be reached. */
        var unreachable = false
        var unregisterFailure: Exception? = null
        var registerFailure: PushRemoteException? = null
        val registered = mutableListOf<Pair<String, PushDeviceRegistration>>()
        val unregistered = mutableListOf<String>()
        val serverKey: String
        val serverPrivate: ByteArray

        init {
            val pair = PushCrypto.generateKeyPair()
            serverPrivate = pair.privateKey
            serverKey = PushCrypto.encodeKey(pair.publicKey)
        }

        override suspend fun availability(): PushAvailability {
            if (unreachable) throw java.io.IOException("unreachable")
            return availability
        }

        override suspend fun register(
            deviceID: String,
            registration: PushDeviceRegistration,
        ): String {
            registerFailure?.let { throw it }
            registered += deviceID to registration
            return serverKey
        }

        override suspend fun unregister(deviceID: String) {
            unregisterFailure?.let { throw it }
            unregistered += deviceID
        }

        override suspend fun update(
            deviceID: String,
            paused: Boolean?,
            level: PushLevel?,
        ) = Unit
    }

    private class Clock(
        var now: Long,
    ) : PushClock {
        override fun nowMillis(): Long = now
    }

    private val clock = Clock(1_800_000_000_000)
    private val store = MemoryStore()
    private val keys = PushKeyStore(InMemoryPushKeyVault())
    private val relay = FakeRelay()
    private val remote = FakeRemote()
    private var token: String? = "token-1"
    private val profiles = mutableSetOf(profile)

    private val remotes =
        object : PushRemoteProvider {
            override suspend fun <T> withRemote(
                profileId: String,
                block: suspend (PushRemote) -> T,
            ): T? = if (profileId in profiles) block(remote) else null
        }

    private var enabled = true
    private val pending = InMemoryPushPendingDeleteStore()

    private fun registration(relay: RelayClient? = this.relay) =
        PushRegistration(
            enabled = { enabled },
            store = store,
            keyStore = keys,
            relay = relay,
            remotes = remotes,
            tokens = { token },
            clock = clock,
            deviceName = "Test phone",
            pendingDeletes = pending,
        )

    @Test
    fun turningOnMintsRegistersAndSavesTheSharedKey() =
        runTest {
            val outcome = registration().setLevel(profile, PushLevel.NeedsMe)
            assertEquals(PushRegistrationOutcome.Registered, outcome)
            val record = requireNotNull(store.records[profile])
            assertTrue(PushCrypto.isValidRef(record.ref))
            assertEquals(PushLevel.NeedsMe, record.accepted)
            assertEquals(listOf(Triple("token-1", "android", record.ref)), relay.calls)
            val (deviceID, body) = remote.registered.single()
            assertEquals(record.ref, deviceID)
            assertEquals("$origin/v2/notify/sealed1", body.callbackURL)
            assertEquals(PushLevel.NeedsMe, body.level)
            assertEquals("android", body.platform)
            assertEquals("Test phone", body.name)
            // The saved key opens what the server seals for this phone.
            val serverSide = PushCrypto.sharedKey(remote.serverPrivate, body.publicKey, record.ref)
            val box = PushCrypto.seal("""{"v":1,"type":"turn"}""", record.ref, serverSide, ByteArray(12))
            assertEquals("""{"v":1,"type":"turn"}""", PushCrypto.open(box, record.ref, requireNotNull(keys.sharedKey(record.ref))))
        }

    @Test
    fun aSavedCallbackIsReusedWhileMoreThanThreeDaysRemain() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            clock.now += 26 * day
            registration.setLevel(profile, PushLevel.Everything)
            assertEquals(1, relay.calls.size)
            assertEquals(2, remote.registered.size)
            assertEquals(remote.registered[0].second.callbackURL, remote.registered[1].second.callbackURL)
            assertEquals(PushLevel.Everything, remote.registered[1].second.level)
        }

    @Test
    fun aCallbackWithThreeDaysOrLessLeftIsMintedAgain() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            clock.now += 27 * day
            registration.setLevel(profile, PushLevel.NeedsMe)
            assertEquals(2, relay.calls.size)
            assertNotEquals(remote.registered[0].second.callbackURL, remote.registered[1].second.callbackURL)
        }

    @Test
    fun aNewTokenMintsAgainAndRefreshNoticesIt() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            assertTrue(registration.refreshAll().isEmpty())
            token = "token-2"
            assertEquals(mapOf(profile to PushRegistrationOutcome.Registered), registration.refreshAll())
            assertEquals("token-2", relay.calls.last().first)
            assertEquals(2, remote.registered.size)
        }

    @Test
    fun refreshRegistersAtMostOnceADay() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            clock.now += day - 1
            assertNull(registration.refresh(profile))
            clock.now += 1
            assertEquals(PushRegistrationOutcome.Registered, registration.refresh(profile))
            // Reused: the callback still has 29 days.
            assertEquals(1, relay.calls.size)
            assertEquals(2, remote.registered.size)
            assertEquals(PushRegistrationOutcome.Registered, registration.refresh(profile, force = true))
        }

    @Test
    fun aRefusedRelayKeepsTheChoiceAndTheMintedCallbackForARetry() =
        runTest {
            val registration = registration()
            remote.registerFailure = PushRemoteException(PushRemoteException.Reason.RelayNotAllowed, 400)
            // opencode before 2.4.5 refuses relays other than its own: the server needs an update.
            assertEquals(PushRegistrationOutcome.ServerUpdateNeeded, registration.setLevel(profile, PushLevel.NeedsMe))
            val record = requireNotNull(store.records[profile])
            assertEquals(PushLevel.NeedsMe, record.desired)
            assertNull(record.accepted)
            assertEquals(PushRegistrationOutcome.ServerUpdateNeeded.name, record.lastFailure)
            assertNotNull(record.callbackURL)

            remote.registerFailure = null
            assertEquals(mapOf(profile to PushRegistrationOutcome.Registered), registration.refreshAll())
            assertEquals(1, relay.calls.size)
            val after = requireNotNull(store.records[profile])
            assertEquals(PushLevel.NeedsMe, after.accepted)
            assertNull(after.lastFailure)
        }

    @Test
    fun serversWithoutPushAreReported() =
        runTest {
            // A v2 server without core push: no callback is minted for it.
            remote.availability = PushAvailability.NotOffered
            assertEquals(PushRegistrationOutcome.ServerUpdateNeeded, registration().setLevel(profile, PushLevel.NeedsMe))
            assertEquals(PushRegistrationOutcome.ServerUpdateNeeded.name, store.records[profile]?.lastFailure)
            remote.availability = PushAvailability.Unsupported
            assertEquals(PushRegistrationOutcome.Unsupported, registration().setLevel(profile, PushLevel.NeedsMe))
            assertTrue(relay.calls.isEmpty())
            assertTrue(remote.registered.isEmpty())
        }

    @Test
    fun aDeviceRegisterThatAnswers404NeedsAServerUpdate() =
        runTest {
            remote.registerFailure = PushRemoteException(PushRemoteException.Reason.NotOffered, 404)
            assertEquals(PushRegistrationOutcome.ServerUpdateNeeded, registration().setLevel(profile, PushLevel.NeedsMe))
        }

    @Test
    fun otherServerRefusalsAreFailures() =
        runTest {
            remote.registerFailure = PushRemoteException(PushRemoteException.Reason.Rejected, 400)
            assertEquals(PushRegistrationOutcome.Failed, registration().setLevel(profile, PushLevel.NeedsMe))
        }

    @Test
    fun withoutARelayPushIsUnavailableAndNothingIsCalled() =
        runTest {
            val registration = registration(relay = null)
            assertEquals(PushRegistrationOutcome.Unavailable, registration.setLevel(profile, PushLevel.NeedsMe))
            assertTrue(registration.refreshAll(force = true).isEmpty())
            assertTrue(store.records.isEmpty())
            assertTrue(remote.registered.isEmpty())
        }

    @Test
    fun whileSwitchedOffNothingRegistersOrRefreshes() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            val calls = relay.calls.size
            val registered = remote.registered.size
            var tokenReads = 0
            val counting =
                PushRegistration(
                    store = store,
                    keyStore = keys,
                    relay = relay,
                    remotes = remotes,
                    tokens = {
                        tokenReads += 1
                        token
                    },
                    clock = clock,
                    deviceName = "Test phone",
                    enabled = { enabled },
                )

            enabled = false
            token = "token-2"
            clock.now += 2 * day
            assertFalse(counting.isEnabled)
            assertFalse(counting.isAvailable)
            assertEquals(PushRegistrationOutcome.Unavailable, counting.setLevel(profile, PushLevel.Everything))
            assertTrue(counting.refreshAll(force = true).isEmpty())
            assertNull(counting.refresh(profile, force = true))
            assertEquals(0, tokenReads)
            assertEquals(calls, relay.calls.size)
            assertEquals(registered, remote.registered.size)
            // What was registered before stays known, so its pushes can still be opened.
            assertEquals(PushLevel.NeedsMe, store.records[profile]?.desired)
            assertEquals(profile, counting.profileIdForRef(requireNotNull(store.records[profile]).ref))

            // Switched back on without a restart.
            enabled = true
            assertTrue(counting.isAvailable)
            assertEquals(mapOf(profile to PushRegistrationOutcome.Registered), counting.refreshAll())
        }

    @Test
    fun whileSwitchedOffARegisteredProfileCanStillBeUnregistered() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            val ref = requireNotNull(store.records[profile]).ref

            enabled = false
            registration.forget(profile)
            assertEquals(listOf(ref), remote.unregistered)
            assertNull(store.records[profile])
            assertNull(keys.sharedKey(ref))
        }

    @Test
    fun withoutATokenNothingIsMinted() =
        runTest {
            token = null
            assertEquals(PushRegistrationOutcome.NoToken, registration().setLevel(profile, PushLevel.NeedsMe))
            assertTrue(relay.calls.isEmpty())
        }

    @Test
    fun aRelayFailureIsAFailedAttempt() =
        runTest {
            relay.failure = RelayException(RelayException.Reason.RateLimited, 429)
            assertEquals(PushRegistrationOutcome.Failed, registration().setLevel(profile, PushLevel.NeedsMe))
            assertTrue(remote.registered.isEmpty())
            assertEquals(PushLevel.NeedsMe, store.records[profile]?.desired)
        }

    @Test
    fun turningOffUnregistersAndForgetsTheRefKeysAndCallback() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            val ref = requireNotNull(store.records[profile]).ref
            assertEquals(PushRegistrationOutcome.Unregistered, registration.setLevel(profile, PushLevel.Off))
            assertEquals(listOf(ref), remote.unregistered)
            assertNull(store.records[profile])
            assertNull(keys.sharedKey(ref))

            registration.setLevel(profile, PushLevel.NeedsMe)
            assertNotEquals(ref, requireNotNull(store.records[profile]).ref)
        }

    @Test
    fun forgettingARemovedProfileForgetsEverything() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.Everything)
            val ref = requireNotNull(store.records[profile]).ref
            profiles.clear()
            registration.forget(profile)
            assertNull(store.records[profile])
            assertNull(keys.sharedKey(ref))
        }

    @Test
    fun findsTheProfileOfARef() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            val ref = requireNotNull(store.records[profile]).ref
            assertEquals(profile, registration.profileIdForRef(ref))
            assertNull(registration.profileIdForRef(PushCrypto.newRef()))
        }

    // A choice made while the server is unreachable (#1176).

    @Test
    fun aChoiceMadeWhileUnreachableIsKeptAndRegisteredOnTheNextRefresh() =
        runTest {
            val registration = registration()
            remote.unreachable = true
            assertEquals(PushRegistrationOutcome.Failed, registration.setLevel(profile, PushLevel.Everything))
            val kept = requireNotNull(store.records[profile])
            assertEquals(PushLevel.Everything, kept.desired)
            assertNull(kept.accepted)
            assertEquals(PushRegistrationOutcome.Failed.name, kept.lastFailure)

            remote.unreachable = false
            assertEquals(mapOf(profile to PushRegistrationOutcome.Registered), registration.refreshAll())
            assertEquals(PushLevel.Everything, store.records[profile]?.accepted)
            val (_, sent) = remote.registered.single()
            assertEquals(PushLevel.Everything, sent.level)
        }

    // Unregisters that didn't get through (#1176).

    @Test
    fun aFailedUnregisterIsRetriedOnForegroundUntilItGoesThrough() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            val ref = requireNotNull(store.records[profile]).ref
            remote.unregisterFailure = java.io.IOException("unreachable")
            assertEquals(PushRegistrationOutcome.Unregistered, registration.setLevel(profile, PushLevel.Off))
            // Forgotten locally at once.
            assertNull(store.records[profile])
            assertNull(keys.sharedKey(ref))
            val entry = pending.read().entries.single()
            assertEquals(ref, entry.ref)

            // Still unreachable: the entry waits.
            registration.retryPendingDeletes()
            assertEquals(1, pending.read().entries.size)

            remote.unregisterFailure = null
            registration.retryPendingDeletes()
            assertEquals(listOf(ref), remote.unregistered)
            assertTrue(pending.read().entries.isEmpty())
            registration.retryPendingDeletes()
            assertEquals(listOf(ref), remote.unregistered)
        }

    @Test
    fun aConfirmedUnregisterIsNotListed() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            registration.setLevel(profile, PushLevel.Off)
            assertTrue(pending.read().entries.isEmpty())
        }

    @Test
    fun aRemovedProfileWaitsOutItsExpiry() =
        runTest {
            val registration = registration()
            registration.setLevel(profile, PushLevel.NeedsMe)
            val ref = requireNotNull(store.records[profile]).ref
            remote.unregisterFailure = java.io.IOException("unreachable")
            registration.forget(profile)
            remote.unregisterFailure = null
            profiles.clear()
            // Nobody to send it as.
            registration.retryPendingDeletes()
            assertTrue(remote.unregistered.isEmpty())
            assertEquals(listOf(ref), pending.read().entries.map { it.ref })
            // The callback expired: the server can't push for it any more, so the entry goes.
            clock.now += 31 * day
            registration.retryPendingDeletes()
            assertTrue(pending.read().entries.isEmpty())
        }

    // Data saved by older builds.

    @Test
    fun oldLastFailureNamesMapToServerUpdateNeeded() {
        for (name in listOf("PluginNeeded", "RelayNotAllowed", "NotOffered")) {
            assertEquals(PushRegistrationOutcome.ServerUpdateNeeded, PushRegistrationOutcome.fromSaved(name))
        }
        assertEquals(PushRegistrationOutcome.Failed, PushRegistrationOutcome.fromSaved("Failed"))
        assertNull(PushRegistrationOutcome.fromSaved(null))
        assertNull(PushRegistrationOutcome.fromSaved("SomethingNew"))
        val record = PushRegistrationRecord(profileId = profile, ref = "r", desiredLevel = "all", lastFailure = "PluginNeeded")
        assertEquals(PushRegistrationOutcome.ServerUpdateNeeded, record.lastFailureOutcome)
    }

    @Test
    fun aRecordSavedWithAPathStillDecodesAndUnregistersFromCore() =
        runTest {
            val ref = PushCrypto.newRef()
            val file = File(createTempDirectory().toFile(), "push.json")
            file.writeText(
                """[{"profileId":"$profile","ref":"$ref","desiredLevel":"attention","acceptedLevel":"attention",""" +
                    """"callbackURL":"$origin/v2/notify/old","lastFailure":"PluginNeeded","path":"plugin","pluginRemovalPending":true}]""",
            )
            val fileStore = FilePushRegistrationStore(file)
            val record = requireNotNull(fileStore.get(profile))
            assertEquals(ref, record.ref)
            assertEquals(PushLevel.NeedsMe, record.accepted)
            assertEquals(PushRegistrationOutcome.ServerUpdateNeeded, record.lastFailureOutcome)

            val registration =
                PushRegistration(
                    store = fileStore,
                    keyStore = keys,
                    relay = relay,
                    remotes = remotes,
                    tokens = { token },
                    clock = clock,
                    deviceName = "Test phone",
                )
            registration.setLevel(profile, PushLevel.Off)
            assertEquals(listOf(ref), remote.unregistered)
            assertNull(fileStore.get(profile))
            file.parentFile?.deleteRecursively()
        }
}
