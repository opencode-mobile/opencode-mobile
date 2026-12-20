package dev.opencode.voiceengine

import android.os.Build
import android.util.Log

/**
 * Loads libvoiceengine: the fastest of its CPU variants (src/main/cpp/CMakeLists.txt) that this phone's CPU runs.
 * Every variant has the same JNI entry points, so exactly one is loaded per process; everything that calls into the
 * library goes through [load] first.
 */
internal object NativeLibrary {
    /** A build of the library for CPUs with [hwcap] and [hwcap2] bits set (getauxval(AT_HWCAP) and AT_HWCAP2). */
    internal class Variant(
        val name: String,
        val library: String,
        val hwcap: Long = 0,
        val hwcap2: Long = 0,
    ) {
        fun runsOn(
            caps: Long,
            caps2: Long,
        ) = caps and hwcap == hwcap && caps2 and hwcap2 == hwcap2
    }

    // Linux's arm64 uapi/asm/hwcap.h.
    private const val HWCAP_CRC32 = 1L shl 7
    private const val HWCAP_ATOMICS = 1L shl 8
    private const val HWCAP_FPHP = 1L shl 9
    private const val HWCAP_ASIMDHP = 1L shl 10
    private const val HWCAP_ASIMDRDM = 1L shl 12
    private const val HWCAP_ASIMDDP = 1L shl 20

    // ARMv8.2 with dot product and half precision. -march=armv8.2-a also lets the compiler use what ARMv8.1 makes
    // mandatory: CRC32, the atomics and the rounding multiply.
    private const val DOTPROD =
        HWCAP_CRC32 or HWCAP_ATOMICS or HWCAP_FPHP or HWCAP_ASIMDHP or HWCAP_ASIMDRDM or HWCAP_ASIMDDP

    /**
     * Fastest first; the last runs on every arm64 CPU. The variants VOICEENGINE_VARIANTS in CMakeLists.txt builds
     * into the app, with the same names. (No i8mm variant ships: ggml's i8mm build ran slower than dotprod; see there.)
     */
    val variants =
        listOf(
            Variant("dotprod", "voiceengine_dotprod", DOTPROD),
            Variant("armv8", "voiceengine"),
        )

    /** The fastest variant for a CPU with these features. */
    fun pick(
        caps: Long,
        caps2: Long,
    ): Variant = variants.first { it.runsOn(caps, caps2) }

    /** Set before the first [load] to load this variant whatever the CPU reports (tests and benchmarks). */
    @Volatile var forced: String? = null

    /** The variant loaded, or null before [load] or when none loaded. */
    @Volatile var loaded: Variant? = null
        private set

    private val result: Result<Variant> by lazy {
        runCatching {
            check("arm64-v8a" in Build.SUPPORTED_ABIS) { "libvoiceengine is built for arm64-v8a only" }
            val candidates =
                forced?.let { name -> listOf(variants.first { it.name == name }) }
                    ?: runCatching {
                        cpuFeatures()?.let { caps -> variants.filter { it.runsOn(caps[0], caps[1]) } }
                    }.getOrNull()
                    ?: listOf(variants.last())
            var failure: Throwable? = null
            // The fastest that loads: a library missing from a trimmed APK leaves the next one, down to the baseline.
            val variant =
                candidates.firstOrNull { candidate ->
                    runCatching { System.loadLibrary(candidate.library) }
                        .onFailure {
                            Log.w(TAG, "${candidate.library} didn't load", it)
                            failure = it
                        }.isSuccess
                } ?: throw failure ?: UnsatisfiedLinkError("no libvoiceengine variant")
            loaded = variant
            Log.i(TAG, "loaded ${variant.library}")
            variant
        }
    }

    /** Loads the library once; false when it can't be loaded here (another ABI, or a missing library). */
    fun load(): Boolean = result.isSuccess

    /** As [load], but throws why it couldn't. */
    fun require(): Variant = result.getOrThrow()

    /** getauxval(AT_HWCAP) and getauxval(AT_HWCAP2), from libvoiceengine_cpu.so; null if they couldn't be read. */
    fun cpuFeatures(): LongArray? {
        System.loadLibrary("voiceengine_cpu")
        return hwcaps()?.takeIf { it.size == 2 }
    }

    // Private, so its JNI name isn't mangled the way an internal function's is.
    private external fun hwcaps(): LongArray?

    private const val TAG = "VoiceEngine"
}
