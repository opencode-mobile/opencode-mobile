package dev.opencode.mobile.di

import android.content.Context
import android.os.Build
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.opencode.mobile.BuildConfig
import dev.opencode.mobile.domain.featureflags.FeatureFlag
import dev.opencode.mobile.domain.featureflags.FeatureFlags
import dev.opencode.mobile.domain.push.FilePushLedgerStore
import dev.opencode.mobile.domain.push.FilePushPendingDeleteStore
import dev.opencode.mobile.domain.push.FilePushRegistrationStore
import dev.opencode.mobile.domain.push.HttpRelayClient
import dev.opencode.mobile.domain.push.ProfilePushRemotes
import dev.opencode.mobile.domain.push.PushClock
import dev.opencode.mobile.domain.push.PushCoordinator
import dev.opencode.mobile.domain.push.PushKeyStore
import dev.opencode.mobile.domain.push.PushPlatform
import dev.opencode.mobile.domain.push.PushProfileCleanup
import dev.opencode.mobile.domain.push.PushRegistration
import dev.opencode.mobile.domain.push.PushRegistrationStore
import dev.opencode.mobile.domain.push.PushRelayOrigin
import dev.opencode.mobile.domain.push.PushRemoteProvider
import dev.opencode.mobile.ui.settings.AndroidNotificationPermission
import dev.opencode.mobile.ui.settings.DefaultServerNotificationsBackend
import dev.opencode.mobile.ui.settings.NotificationPermission
import dev.opencode.mobile.ui.settings.ServerNotificationsBackend
import java.io.File
import javax.inject.Singleton

/**
 * Push notifications (#1171). The relay origin comes from `BuildConfig.PUSH_RELAY_URL`, injected by
 * release CI; with none, or in a build whose [PushPlatform] is unavailable, push is unavailable and
 * nothing calls FCM or the relay. The same holds while [FeatureFlag.PushNotifications] is off.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class PushModule {
    @Binds
    abstract fun bindPushProfileCleanup(impl: PushCoordinator): PushProfileCleanup

    @Binds
    abstract fun bindPushRemoteProvider(impl: ProfilePushRemotes): PushRemoteProvider

    @Binds
    abstract fun bindServerNotificationsBackend(impl: DefaultServerNotificationsBackend): ServerNotificationsBackend

    @Binds
    abstract fun bindNotificationPermission(impl: AndroidNotificationPermission): NotificationPermission

    companion object {
        @Provides
        fun providePushClock(): PushClock = PushClock { System.currentTimeMillis() }

        @Provides
        @Singleton
        fun providePushKeyStore(
            @ApplicationContext context: Context,
        ): PushKeyStore = PushKeyStore.keystore(context)

        @Provides
        @Singleton
        fun providePushRegistrationStore(
            @ApplicationContext context: Context,
        ): PushRegistrationStore = FilePushRegistrationStore(File(context.noBackupFilesDir, "push/registrations.json"))

        @Provides
        @Singleton
        fun providePushLedgerStore(
            @ApplicationContext context: Context,
        ): FilePushLedgerStore = FilePushLedgerStore(File(context.noBackupFilesDir, "push/ledger.json"))

        @Provides
        @Singleton
        fun providePushRegistration(
            @ApplicationContext context: Context,
            store: PushRegistrationStore,
            keyStore: PushKeyStore,
            remotes: PushRemoteProvider,
            platform: PushPlatform,
            clock: PushClock,
        ): PushRegistration {
            val origin = PushRelayOrigin.parse(BuildConfig.PUSH_RELAY_URL)
            val relay =
                if (platform.isAvailable && origin != null) {
                    HttpRelayClient(relayOrigin = origin, appCheckToken = platform::appCheckToken)
                } else {
                    null
                }
            return PushRegistration(
                store = store,
                keyStore = keyStore,
                relay = relay,
                remotes = remotes,
                tokens = { platform.token() },
                clock = clock,
                deviceName = Build.MODEL.orEmpty().ifBlank { "Android" },
                // The one place push reads its feature flag; read on every call, so a change applies at once.
                enabled = { FeatureFlags.isEnabled(FeatureFlag.PushNotifications) },
                pendingDeletes = FilePushPendingDeleteStore(File(context.noBackupFilesDir, "push/pending-deletes.json")),
            )
        }
    }
}
