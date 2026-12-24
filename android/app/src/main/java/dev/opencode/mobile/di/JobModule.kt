package dev.opencode.mobile.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.opencode.mobile.data.remote.JobApi
import dev.opencode.mobile.domain.job.DefaultSessionJobRepository
import dev.opencode.mobile.domain.job.SessionJobRepository
import dev.opencode.mobile.network.OpencodeHttpClient
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class JobModule {
    @Binds
    @Singleton
    abstract fun bindSessionJobRepository(impl: DefaultSessionJobRepository): SessionJobRepository

    companion object {
        @Provides
        @Singleton
        fun provideJobApi(
            httpClient: OpencodeHttpClient,
            json: Json,
        ): JobApi = JobApi(httpClient, json)
    }
}
