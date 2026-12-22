package dev.opencode.mobile.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.opencode.mobile.domain.language.AppLanguageSettings
import dev.opencode.mobile.platform.AndroidAppLanguageSettings

@Module
@InstallIn(SingletonComponent::class)
abstract class LanguageModule {
    @Binds
    abstract fun bindAppLanguageSettings(impl: AndroidAppLanguageSettings): AppLanguageSettings
}
