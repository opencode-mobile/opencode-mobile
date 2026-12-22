package dev.opencode.mobile.domain.speech

/** How a speech model's subtitle says which languages it hears. */
sealed interface SpeechModelCoverage {
    /** One to three languages, named by the platform's locale data. */
    data class Named(
        val codes: List<String>,
    ) : SpeechModelCoverage

    /** The 25 European languages of Parakeet's v3 family. */
    data object European : SpeechModelCoverage

    /** Whisper and the built-in recogniser: about 100 languages. */
    data object Many : SpeechModelCoverage

    /** A found model that lists four or more languages. */
    data class Count(
        val count: Int,
    ) : SpeechModelCoverage
}

/** The short note a catalogue model carries in place of its coverage. */
enum class SpeechModelNote { Fastest, MoreAccurateSlower, WeakerOutsideMajor, AccurateButSlow, BuiltIn }

/**
 * A speech model dictation can use: one from the app's catalogue, one found on Hugging Face, or
 * the phone's built-in recogniser. Names are shown verbatim.
 */
data class SpeechModel(
    val id: String,
    val name: String,
    /** The download's size; 0 for built-in dictation. */
    val bytes: Long,
    /** Short language codes it hears; null hears whatever the phone's recogniser does. */
    val languages: Set<String>?,
    val coverage: SpeechModelCoverage,
    val note: SpeechModelNote? = null,
    val builtIn: Boolean = false,
    /** Found on Hugging Face rather than listed with the app; removing it forgets it. */
    val custom: Boolean = false,
    /** From a publisher other than the trusted one. */
    val untested: Boolean = false,
    /** Whisper takes the spoken language as a hint; Parakeet ignores it. */
    val takesLanguageHint: Boolean = false,
) {
    fun knows(code: String): Boolean = languages == null || code in languages
}

/** Why a model download or setup failed, in words the app chooses. */
enum class SpeechModelProblem { Connection, Storage, Damaged, Missing, Setup }

/** Where one model is on this phone. */
sealed interface SpeechModelPhase {
    data object None : SpeechModelPhase

    /** [done] of [total] bytes on the phone; [retryIn] counts down to the next attempt while the connection is down. */
    data class Downloading(
        val done: Long,
        val total: Long,
        val retryIn: Int? = null,
    ) : SpeechModelPhase {
        val fraction: Float get() = if (total > 0) (done.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
    }

    /** Held on a network that charges for data until Wi-Fi or an explicit Use mobile data. */
    data class WaitingForWifi(
        val done: Long,
        val total: Long,
    ) : SpeechModelPhase

    data class Failed(
        val problem: SpeechModelProblem,
    ) : SpeechModelPhase

    data object Installed : SpeechModelPhase
}

/** A download in progress or held: only one model is ever in this phase. */
val SpeechModelPhase.isBusy: Boolean
    get() = this is SpeechModelPhase.Downloading || this is SpeechModelPhase.WaitingForWifi
