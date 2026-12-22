package dev.opencode.mobile.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.opencode.mobile.domain.speech.AndroidBuiltInDictationProbe
import dev.opencode.mobile.domain.speech.AndroidSpeechEngineProvider
import dev.opencode.mobile.domain.speech.AndroidUnmeteredNetworkWatcher
import dev.opencode.mobile.domain.speech.HuggingFaceSpeechModelSearchClient
import dev.opencode.mobile.domain.speech.SharedSpeechModelPreferences
import dev.opencode.mobile.domain.speech.SpeechModelPreferences
import dev.opencode.mobile.domain.speech.SpeechModelSearchClient
import dev.opencode.mobile.domain.speech.SpeechModelsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.Locale
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SpeechModelsModule {
    @Binds
    abstract fun bindSpeechModelPreferences(impl: SharedSpeechModelPreferences): SpeechModelPreferences

    @Binds
    abstract fun bindSpeechModelSearchClient(impl: HuggingFaceSpeechModelSearchClient): SpeechModelSearchClient

    companion object {
        /** App-wide: a download carries on while its screen is closed, for as long as the process lives. */
        @Provides
        @Singleton
        fun provideSpeechModelsStore(
            @ApplicationContext context: Context,
            preferences: SpeechModelPreferences,
        ): SpeechModelsStore =
            SpeechModelsStore(
                engines = AndroidSpeechEngineProvider(context),
                preferences = preferences,
                builtInProbe = AndroidBuiltInDictationProbe(context),
                network = AndroidUnmeteredNetworkWatcher(context),
                deviceLanguage = { Locale.getDefault().language },
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
                io = Dispatchers.IO,
            )
    }
}
