package dev.opencode.mobile.di

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.messaging.FirebaseMessaging
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.opencode.mobile.domain.push.PushPlatform
import dev.opencode.mobile.domain.push.UnavailablePushPlatform
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Release half of the push seam (#1171), following the feedback seam (#721): FCM and App Check
 * when the build has a Firebase configuration, unavailable when it doesn't (a public clone).
 */
@Module
@InstallIn(SingletonComponent::class)
object PushPlatformModule {
    @Provides
    @Singleton
    fun providePushPlatform(
        @ApplicationContext context: Context,
    ): PushPlatform = if (FirebaseApp.getApps(context).isNotEmpty()) FirebasePushPlatform() else UnavailablePushPlatform
}

private class FirebasePushPlatform : PushPlatform {
    override val isAvailable: Boolean = true

    override suspend fun token(): String? {
        val task = FirebaseMessaging.getInstance().token
        return task.resultOrNull()?.ifBlank { null }
    }

    /** App Check's provider factory is installed at launch by `OpenCodeReleaseObservability`. */
    override suspend fun appCheckToken(): String? =
        FirebaseAppCheck
            .getInstance()
            .getAppCheckToken(false)
            .resultOrNull()
            ?.token
}

/** The task's result, or null when it fails; never throws. */
private suspend fun <T> Task<T>.resultOrNull(): T? =
    suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            continuation.resume(if (task.isSuccessful) task.result else null)
        }
    }
