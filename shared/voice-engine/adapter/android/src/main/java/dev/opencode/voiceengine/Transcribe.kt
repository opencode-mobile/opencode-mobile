package dev.opencode.voiceengine

/**
 * The voice engine's own entry points into libvoiceengine.so (src/main/cpp/voiceengine_jni.cpp), next to Hex's
 * [dev.opencode.voiceengine.hex.Parakeet].
 */
internal object Transcribe {
    init {
        NativeLibrary.require()
    }

    /**
     * A session on the model at [path] (any family the library keeps) running [threads] threads (1 to 8), or 0 when it
     * didn't load ([openOutOfMemory] says whether memory was why).
     */
    external fun open(
        path: String,
        threads: Int,
    ): Long

    /** Whether the last [open] that failed ran out of memory. */
    external fun openOutOfMemory(): Boolean

    external fun close(handle: Long)

    /**
     * Puts the engine's worker threads for a run of [threads] threads on [mask]'s CPUs (0: any), before each run. They
     * outlive engines and keep the CPUs they started on otherwise.
     */
    external fun pinWorkers(
        threads: Int,
        mask: Long,
    )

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
    val isSupported: Boolean by lazy { NativeLibrary.load() }

    internal fun require() {
        if (!isSupported) throw UnsupportedOperationException("On-device speech needs a 64-bit ARM phone.")
    }
}
