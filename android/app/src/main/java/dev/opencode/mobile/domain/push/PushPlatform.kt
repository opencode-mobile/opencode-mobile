package dev.opencode.mobile.domain.push

/**
 * The push channel of this build (#1171). Release builds with a Firebase configuration use FCM
 * and App Check; debug, benchmark and Firebase-free release builds use [UnavailablePushPlatform],
 * so they never call FCM or the relay.
 */
interface PushPlatform {
    val isAvailable: Boolean

    /** The FCM registration token, or null when there is none yet. */
    suspend fun token(): String?

    /** An App Check token for the relay, or null when App Check can't mint one. */
    suspend fun appCheckToken(): String?
}

object UnavailablePushPlatform : PushPlatform {
    override val isAvailable: Boolean = false

    override suspend fun token(): String? = null

    override suspend fun appCheckToken(): String? = null
}

/** Called before a Connection Profile's stored credentials are deleted. */
interface PushProfileCleanup {
    /** [profileId] is being removed; its server can still be reached. */
    suspend fun profileRemoving(profileId: String)

    /** Every profile is being removed. */
    suspend fun allProfilesRemoving()

    object None : PushProfileCleanup {
        override suspend fun profileRemoving(profileId: String) = Unit

        override suspend fun allProfilesRemoving() = Unit
    }
}
