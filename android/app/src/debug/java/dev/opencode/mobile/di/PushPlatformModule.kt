package dev.opencode.mobile.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.opencode.mobile.domain.push.PushPlatform
import dev.opencode.mobile.domain.push.UnavailablePushPlatform

/**
 * Debug half of the push seam (#1171). Debug and benchmark builds stay Firebase-free, so they have
 * no FCM token and push is unavailable. The release source set has the FCM one.
 */
@Module
@InstallIn(SingletonComponent::class)
object PushPlatformModule {
    @Provides
    fun providePushPlatform(): PushPlatform = UnavailablePushPlatform
}
