package dev.opencode.mobile

import android.app.Application
import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import dev.opencode.mobile.domain.app.NewFeatures
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogBuffer
import dev.opencode.mobile.domain.diagnostic.MainThreadHangWatchdog
import dev.opencode.mobile.domain.featureflags.FeatureFlags
import dev.opencode.mobile.domain.message.TranscriptMemoryPressureObserver
import dev.opencode.mobile.domain.preferences.AnalyticsConsentPreferences
import dev.opencode.mobile.domain.preferences.AppLockPreferences
import dev.opencode.mobile.domain.preferences.AppOnboardingPreferences
import dev.opencode.mobile.domain.preferences.AppearancePreferences
import dev.opencode.mobile.domain.preferences.DeveloperToolsPreferences
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.PerformanceOverlayPreferences
import dev.opencode.mobile.domain.preferences.SessionChatDisplayPreferences
import dev.opencode.mobile.domain.preferences.SupportPromptPreferences
import dev.opencode.mobile.domain.push.PushCoordinator
import dev.opencode.mobile.domain.textmate.TextMateProcessPressureObserver
import dev.opencode.mobile.platform.ComposeFoundationWorkarounds
import dev.opencode.mobile.platform.FrameworkSdkLevel
import dev.opencode.mobile.platform.LegacyAppLanguage
import dev.opencode.mobile.theme.OpenCodeLibrary
import dev.opencode.mobile.theme.ThemeManager
import dev.opencode.mobile.ui.components.SplitPanePreferences

@HiltAndroidApp
class OpenCodeMobileApplication : Application() {
    override fun attachBaseContext(base: Context) {
        FrameworkSdkLevel.alignToFramework()
        // API 24–32: the in-app language (#1162) for app-context text; from API 33 the framework applies it.
        super.attachBaseContext(LegacyAppLanguage.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        ComposeFoundationWorkarounds.apply()
        OpenCodeLibrary.prepare(this)
        ThemeManager.initialize(this)
        HomeDisplayPreferences.initialize(this)
        SupportPromptPreferences.initialize(this)
        AppearancePreferences.initialize(this)
        AnalyticsConsentPreferences.initialize(this)
        AppLockPreferences.initialize(this)
        AppOnboardingPreferences.initialize(this)
        PerformanceOverlayPreferences.initialize(this)
        DeveloperToolsPreferences.initialize(this)
        SessionChatDisplayPreferences.initialize(this)
        SplitPanePreferences.initialize(this)
        FeatureFlags.initialize(this)
        NewFeatures.initialize(this)
        OpenCodeReleaseObservability.initialize(this)
        EntryPointAccessors
            .fromApplication(this, TextMatePressureEntryPoint::class.java)
            .textMateProcessPressureObserver()
            .start()
        EntryPointAccessors
            .fromApplication(this, TranscriptPressureEntryPoint::class.java)
            .transcriptMemoryPressureObserver()
            .start()
        val hangWatchdogEntry =
            EntryPointAccessors.fromApplication(this, HangWatchdogEntryPoint::class.java)
        hangWatchdogEntry.diagnosticLogBuffer()
        hangWatchdogEntry.mainThreadHangWatchdog().start()
        EntryPointAccessors.fromApplication(this, PushEntryPoint::class.java).pushCoordinator().start()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PushEntryPoint {
    fun pushCoordinator(): PushCoordinator
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TextMatePressureEntryPoint {
    fun textMateProcessPressureObserver(): TextMateProcessPressureObserver
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TranscriptPressureEntryPoint {
    fun transcriptMemoryPressureObserver(): TranscriptMemoryPressureObserver
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface HangWatchdogEntryPoint {
    fun diagnosticLogBuffer(): DiagnosticLogBuffer

    fun mainThreadHangWatchdog(): MainThreadHangWatchdog
}
