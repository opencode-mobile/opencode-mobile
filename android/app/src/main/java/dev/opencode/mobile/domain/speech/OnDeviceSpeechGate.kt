package dev.opencode.mobile.domain.speech

import android.os.Build
import androidx.annotation.RequiresApi
import dev.opencode.voiceengine.NativeSpeech

/**
 * Whether this phone can run downloadable speech models: Android 8 (API 26) or newer on a 64-bit
 * ARM CPU, with the voice engine's native library loading. The engine module is built for API 26
 * and arm64 only, so nothing of it is touched before the first two checks pass.
 */
object OnDeviceSpeechGate {
    private const val ENGINE_MIN_SDK = 26
    private const val ENGINE_ABI = "arm64-v8a"

    /** Loads the native library the first time it passes the cheap checks: call it off the main thread. */
    val isAvailable: Boolean by lazy {
        Build.VERSION.SDK_INT >= ENGINE_MIN_SDK && ENGINE_ABI in Build.SUPPORTED_ABIS && NativeCheck.loads()
    }

    @RequiresApi(ENGINE_MIN_SDK)
    private object NativeCheck {
        fun loads(): Boolean = runCatching { NativeSpeech.isSupported }.getOrDefault(false)
    }
}
