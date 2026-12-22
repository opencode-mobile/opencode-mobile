package dev.opencode.mobile.ui.components

import dev.opencode.mobile.domain.text.UiText

/** Why dictation cannot listen; each reason has its own copy and recovery action on the card. */
enum class OpenCodeDictationUnavailableReason {
    PermissionDenied,
    ModelNotInstalled,

    /** Android is fetching the speech model; [OpenCodeDictationCard] shows its progress. */
    ModelDownloading,

    /** Android accepted the download but runs it later, for example on Wi-Fi. */
    ModelDownloadQueued,
    ModelDownloadFailed,
    RecognizerError,
    ;

    /** A card about the on-device speech model; download updates may replace it. */
    val isModelReason: Boolean
        get() =
            this == ModelNotInstalled ||
                this == ModelDownloading ||
                this == ModelDownloadQueued ||
                this == ModelDownloadFailed
}

/** One finished take: text the user can review, re-record or delete before inserting. */
data class DictationRecording(
    val id: Long,
    val text: String,
    val durationSeconds: Double,
)

/** One stretch of listening. [replacesId] is the recording a re-record replaces in place. */
data class DictationTake(
    val id: Long,
    val replacesId: Long? = null,
    /** Live text so far. A batch engine sends none, so both can stay empty until the end. */
    val committed: String = "",
    val volatile: String = "",
    /** Microphone level, 0..1. */
    val level: Float = 0f,
    val startedAtEpochMs: Long,
    /** When Done was tapped; the clock stops there while the take is transcribed. */
    val endedAtEpochMs: Long? = null,
) {
    val hasText: Boolean get() = (committed + volatile).isNotBlank()
}

sealed interface ComposerDictationPhase {
    data object Recording : ComposerDictationPhase

    /** Done was tapped: the session is turning the take into its final text. */
    data object Transcribing : ComposerDictationPhase

    data object Review : ComposerDictationPhase

    data class Unavailable(
        val reason: OpenCodeDictationUnavailableReason,
    ) : ComposerDictationPhase
}

/**
 * A dictation: an ordered list of recordings, plus the take being recorded. An unavailable
 * dictation keeps its recordings, so closing the error returns to the review.
 */
data class ComposerDictationUiState(
    val phase: ComposerDictationPhase,
    val recordings: List<DictationRecording> = emptyList(),
    /** Review only. */
    val selectedId: Long? = null,
    /** While Recording or Transcribing. */
    val take: DictationTake? = null,
    val languageLabel: String = "",
    val errorMessage: UiText? = null,
    /** Model download progress, 0..1, while the model is downloading; null when unknown. */
    val downloadProgress: Float? = null,
    /**
     * Try-out mode from Speech models: "Trying <model> · <language>". Nothing is inserted; the
     * review's primary button goes back to the models instead.
     */
    val tryOutLabel: String? = null,
) {
    val unavailableReason: OpenCodeDictationUnavailableReason?
        get() = (phase as? ComposerDictationPhase.Unavailable)?.reason

    val isTakeActive: Boolean
        get() = phase == ComposerDictationPhase.Recording || phase == ComposerDictationPhase.Transcribing
}

enum class DictationNoticeKind {
    Cleared,
    Deleted,
    Discarded,
    OriginalKept,
    NoSpeech,
}

/** A short-lived message about the last dictation change; the host dismisses it after a few seconds. */
data class DictationNotice(
    val kind: DictationNoticeKind,
    val detail: UiText? = null,
    val canUndo: Boolean = false,
    val id: Long,
)
