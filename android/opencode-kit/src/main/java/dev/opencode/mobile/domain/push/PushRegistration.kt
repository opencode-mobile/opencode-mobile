package dev.opencode.mobile.domain.push

import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * One Connection Profile's push registration. [ref] is the random device id the server knows this
 * phone by, and the key the push keys are stored under. [desiredLevel] is the user's choice;
 * [acceptedLevel] is what the server last accepted (null until it has).
 */
@Serializable
data class PushRegistrationRecord(
    val profileId: String,
    val ref: String,
    val desiredLevel: String,
    val acceptedLevel: String? = null,
    val callbackURL: String? = null,
    val callbackExpiresAtMillis: Long? = null,
    /** The FCM token, platform and public key the callback was minted for. */
    val callbackToken: String? = null,
    val callbackPlatform: String? = null,
    val callbackPublicKey: String? = null,
    val registeredAtMillis: Long? = null,
    /** Why the last attempt failed, as a [PushRegistrationOutcome] name; null after a success. */
    val lastFailure: String? = null,
) {
    val desired: PushLevel get() = PushLevel.fromWire(desiredLevel) ?: PushLevel.Off
    val accepted: PushLevel? get() = PushLevel.fromWire(acceptedLevel)
}

/** Saved registrations, one per Connection Profile. */
interface PushRegistrationStore {
    suspend fun all(): List<PushRegistrationRecord>

    suspend fun get(profileId: String): PushRegistrationRecord? = all().firstOrNull { it.profileId == profileId }

    suspend fun put(record: PushRegistrationRecord)

    suspend fun remove(profileId: String)
}

/** The push channel's registration token (FCM); null when the build or device can't push. */
fun interface PushTokenSource {
    suspend fun token(): String?
}

fun interface PushClock {
    fun nowMillis(): Long
}

/** Opens a profile's server push API for one call, closing whatever it opened afterwards. */
interface PushRemoteProvider {
    /** Null when the profile no longer exists. */
    suspend fun <T> withRemote(
        profileId: String,
        block: suspend (PushRemote) -> T,
    ): T?
}

enum class PushRegistrationOutcome {
    Registered,
    Unregistered,

    /** Push isn't part of this build (debug, or no relay configured). */
    Unavailable,

    /** The profile's server speaks v1. */
    Unsupported,

    /** The server answered 404 to `GET /api/experimental/push`. */
    NotOffered,

    /** The server refused the relay's callback URL (its allowlist). */
    RelayNotAllowed,

    /** No push token from FCM yet. */
    NoToken,

    /** The profile is gone. */
    ProfileMissing,

    /** The network, the relay or the server failed; a later retry may work. */
    Failed,
}

/**
 * Turns push on and off per Connection Profile, and keeps registrations fresh.
 *
 * - Turning on mints or reuses a relay callback, registers with the server and saves the shared key.
 *   A saved callback is reused while more than [CALLBACK_REUSE_MARGIN_MS] remain and the token,
 *   platform and public key are unchanged.
 * - A choice the server refused stays as the desired level, so a later [refresh] can succeed.
 * - [refresh] re-registers when the token changed, and at most once per [REFRESH_INTERVAL_MS] otherwise.
 * - Turning off, or [forget] for a removed profile, unregisters and forgets the ref, keys and callback.
 *
 * [relay] is null when this build has no relay, which makes push unavailable. While [enabled]
 * answers false nothing registers or refreshes; unregistering and saved records still work.
 */
class PushRegistration(
    private val store: PushRegistrationStore,
    private val keyStore: PushKeyStore,
    relay: RelayClient?,
    private val remotes: PushRemoteProvider,
    private val tokens: PushTokenSource,
    private val clock: PushClock,
    private val deviceName: String,
    private val platform: String = PLATFORM_ANDROID,
    private val enabled: () -> Boolean = { true },
) {
    private val mutex = Mutex()
    private val configuredRelay = relay

    /** The relay while push is switched on; every path that registers or refreshes goes through it. */
    private val relay: RelayClient? get() = configuredRelay?.takeIf { enabled() }

    /** Whether push is switched on at all; false hides the setting. */
    val isEnabled: Boolean get() = enabled()

    val isAvailable: Boolean get() = relay != null

    suspend fun record(profileId: String): PushRegistrationRecord? = store.get(profileId)

    suspend fun records(): List<PushRegistrationRecord> = store.all()

    /** The profile id whose registration uses [ref], for an arriving push. */
    suspend fun profileIdForRef(ref: String): String? = store.all().firstOrNull { it.ref == ref }?.profileId

    /** Whether [profileId]'s server offers push; null when the profile is gone or the server can't be asked. */
    suspend fun availability(profileId: String): PushAvailability? =
        try {
            remotes.withRemote(profileId) { it.availability() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    suspend fun setLevel(
        profileId: String,
        level: PushLevel,
    ): PushRegistrationOutcome =
        mutex.withLock {
            if (level == PushLevel.Off) return@withLock unregisterLocked(profileId)
            if (relay == null) return@withLock PushRegistrationOutcome.Unavailable
            val existing = store.get(profileId)
            val record =
                existing?.copy(desiredLevel = level.wireValue)
                    ?: PushRegistrationRecord(profileId = profileId, ref = PushCrypto.newRef(), desiredLevel = level.wireValue)
            store.put(record)
            registerLocked(record)
        }

    /**
     * Re-registers every profile that wants push and is due: its token changed, its callback is
     * close to expiring, it has never been accepted, or a day has passed. [force] skips the daily limit.
     */
    suspend fun refreshAll(force: Boolean = false): Map<String, PushRegistrationOutcome> =
        mutex.withLock {
            if (relay == null) return@withLock emptyMap()
            val wanting = store.all().filter { it.desired != PushLevel.Off }
            if (wanting.isEmpty()) return@withLock emptyMap()
            val token = tokenOrNull()
            wanting
                .filter { force || isDue(it, token) }
                .associate { it.profileId to registerLocked(it, token) }
        }

    suspend fun refresh(
        profileId: String,
        force: Boolean = false,
    ): PushRegistrationOutcome? =
        mutex.withLock {
            if (relay == null) return@withLock null
            val record = store.get(profileId)?.takeIf { it.desired != PushLevel.Off } ?: return@withLock null
            val token = tokenOrNull()
            if (!force && !isDue(record, token)) return@withLock null
            registerLocked(record, token)
        }

    /**
     * For a removed profile: unregister when possible, then forget everything local. [remotes] reaches
     * the server when the profile's stored credentials are already gone.
     */
    suspend fun forget(
        profileId: String,
        remotes: PushRemoteProvider = this.remotes,
    ) {
        mutex.withLock { unregisterLocked(profileId, remotes) }
    }

    private fun isDue(
        record: PushRegistrationRecord,
        token: String?,
    ): Boolean {
        val now = clock.nowMillis()
        val registeredAt = record.registeredAtMillis ?: return true
        if (record.accepted != record.desired) return true
        if (token != null && token != record.callbackToken) return true
        val expires = record.callbackExpiresAtMillis ?: return true
        if (expires - now <= CALLBACK_REUSE_MARGIN_MS) return true
        return now - registeredAt >= REFRESH_INTERVAL_MS || now < registeredAt
    }

    private suspend fun registerLocked(
        record: PushRegistrationRecord,
        knownToken: String? = null,
    ): PushRegistrationOutcome {
        val outcome =
            try {
                attemptRegister(record, knownToken ?: tokenOrNull())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: RelayException) {
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push relay failed reason=${error.reason} status=${error.status}")
                PushRegistrationOutcome.Failed
            } catch (error: PushRemoteException) {
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push register failed reason=${error.reason} status=${error.status}")
                when (error.reason) {
                    PushRemoteException.Reason.RelayNotAllowed -> PushRegistrationOutcome.RelayNotAllowed
                    PushRemoteException.Reason.NotOffered -> PushRegistrationOutcome.NotOffered
                    PushRemoteException.Reason.Unsupported -> PushRegistrationOutcome.Unsupported
                    else -> PushRegistrationOutcome.Failed
                }
            } catch (error: Exception) {
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push register failed ${error::class.java.simpleName}")
                PushRegistrationOutcome.Failed
            }
        if (outcome != PushRegistrationOutcome.Registered) {
            store.get(record.profileId)?.let { store.put(it.copy(lastFailure = outcome.name)) }
        }
        DiagnosticLog.info(DiagnosticLogArea.Push, "push register profile=${record.profileId} outcome=$outcome")
        return outcome
    }

    private suspend fun attemptRegister(
        record: PushRegistrationRecord,
        token: String?,
    ): PushRegistrationOutcome {
        val relay = relay ?: return PushRegistrationOutcome.Unavailable
        return remotes.withRemote(record.profileId) { remote ->
            when (remote.availability()) {
                PushAvailability.Unsupported -> return@withRemote PushRegistrationOutcome.Unsupported
                PushAvailability.NotOffered -> return@withRemote PushRegistrationOutcome.NotOffered
                PushAvailability.Offered -> Unit
            }
            if (token == null) return@withRemote PushRegistrationOutcome.NoToken
            val publicKey = keyStore.publicKey(record.ref)
            val now = clock.nowMillis()
            val reusable =
                record.callbackURL != null &&
                    record.callbackExpiresAtMillis != null &&
                    record.callbackExpiresAtMillis - now > CALLBACK_REUSE_MARGIN_MS &&
                    record.callbackToken == token &&
                    record.callbackPlatform == platform &&
                    record.callbackPublicKey == publicKey
            val callback =
                if (reusable) {
                    RelayCallback(requireNotNull(record.callbackURL), requireNotNull(record.callbackExpiresAtMillis))
                } else {
                    relay.register(token = token, platform = platform, ref = record.ref)
                }
            val minted =
                record.copy(
                    callbackURL = callback.callbackURL,
                    callbackExpiresAtMillis = callback.expiresAtMillis,
                    callbackToken = token,
                    callbackPlatform = platform,
                    callbackPublicKey = publicKey,
                )
            // A minted callback is kept even if the server refuses it, so a retry doesn't mint again.
            if (!reusable) store.put(minted.copy(lastFailure = record.lastFailure))
            val desired = (store.get(record.profileId) ?: record).desired
            val serverKey =
                remote.register(
                    deviceID = record.ref,
                    registration =
                        PushDeviceRegistration(
                            callbackURL = callback.callbackURL,
                            expiresAtMillis = callback.expiresAtMillis,
                            publicKey = publicKey,
                            platform = platform,
                            name = deviceName,
                            level = desired,
                        ),
                )
            keyStore.saveSharedKey(record.ref, serverKey)
            store.put(
                minted.copy(
                    desiredLevel = desired.wireValue,
                    acceptedLevel = desired.wireValue,
                    registeredAtMillis = clock.nowMillis(),
                    lastFailure = null,
                ),
            )
            PushRegistrationOutcome.Registered
        } ?: PushRegistrationOutcome.ProfileMissing
    }

    private suspend fun unregisterLocked(
        profileId: String,
        remotes: PushRemoteProvider = this.remotes,
    ): PushRegistrationOutcome {
        val record = store.get(profileId) ?: return PushRegistrationOutcome.Unregistered
        if (record.acceptedLevel != null || record.callbackURL != null) {
            try {
                remotes.withRemote(profileId) { it.unregister(record.ref) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Forgotten anyway: without the key, any later push for this ref is dropped unread.
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push unregister failed ${error::class.java.simpleName}")
            }
        }
        runCatching { keyStore.remove(record.ref) }
            .onFailure { DiagnosticLog.warning(DiagnosticLogArea.Push, "push key removal failed") }
        store.remove(profileId)
        DiagnosticLog.info(DiagnosticLogArea.Push, "push unregistered profile=$profileId")
        return PushRegistrationOutcome.Unregistered
    }

    private suspend fun tokenOrNull(): String? =
        try {
            tokens.token()?.takeIf { it.isNotBlank() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    companion object {
        const val PLATFORM_ANDROID = "android"
        const val CALLBACK_REUSE_MARGIN_MS = 3L * 24 * 60 * 60 * 1000
        const val REFRESH_INTERVAL_MS = 24L * 60 * 60 * 1000
    }
}
