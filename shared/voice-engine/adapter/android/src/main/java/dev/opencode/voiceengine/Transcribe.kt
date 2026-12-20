package dev.opencode.voiceengine

import android.os.Build

/**
 * The voice engine's own entry points into libvoiceengine.so (src/main/cpp/voiceengine_jni.cpp), next to Hex's
 * [dev.opencode.voiceengine.hex.Parakeet], whose `load` opens a session for any family the library keeps.
 */
internal object Transcribe {
    init {
        System.loadLibrary("voiceengine")
    }

    /** UTF-8 text of [count] samples of 16 kHz mono speech; [language] picks Whisper's language (null: detect). */
    external fun decode(
        handle: Long,
        pcm: FloatArray,
        count: Int,
        language: String?,
    ): ByteArray?

    /** A Silero VAD stream on the model at [path], or 0 when it didn't load. */
    external fun vadOpen(path: String): Long

    /** Samples per VAD frame (512 at 16 kHz), or 0. */
    external fun vadFrame(handle: Long): Int

    /** The speech probability of each frame these samples complete, or null when it failed. */
    external fun vadFeed(
        handle: Long,
        pcm: FloatArray,
        count: Int,
    ): FloatArray?

    external fun vadFree(handle: Long)
}

/**
 * Whether this phone can run the native engine: libvoiceengine.so is built for arm64-v8a only, so other ABIs (32-bit
 * phones, x86 emulators) report speech as not supported instead of crashing.
 */
object NativeSpeech {
    val isSupported: Boolean by lazy {
        "arm64-v8a" in Build.SUPPORTED_ABIS &&
            runCatching { System.loadLibrary("voiceengine") }.isSuccess
    }

    internal fun require() {
        if (!isSupported) throw UnsupportedOperationException("On-device speech needs a 64-bit ARM phone.")
    }
}
