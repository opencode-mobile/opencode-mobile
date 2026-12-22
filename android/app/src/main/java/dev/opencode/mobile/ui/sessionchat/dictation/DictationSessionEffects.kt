package dev.opencode.mobile.ui.sessionchat.dictation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.ComposerDictationPhase
import dev.opencode.mobile.ui.components.ComposerDictationUiState
import dev.opencode.mobile.ui.components.OpenCodeDictationUnavailableReason
import kotlinx.coroutines.delay

/**
 * Keeps [session] in step with the dictation state: a new take starts it, Done finishes it,
 * and no take stops it. Callbacks carry the take's id, so a late one cannot touch a newer take.
 */
@Composable
internal fun DictationSessionEffects(
    session: ComposerDictationSession,
    dictation: ComposerDictationUiState?,
    languageTag: String?,
    sink: ComposerDictationTakeSink,
) {
    val takeId = dictation?.take?.id
    val transcribing = dictation?.phase == ComposerDictationPhase.Transcribing
    val currentSink by rememberUpdatedState(sink)
    val currentTag by rememberUpdatedState(languageTag)
    LaunchedEffect(session, takeId) {
        if (takeId == null) {
            session.stop()
            return@LaunchedEffect
        }
        session.start(
            object : ComposerDictationSession.Listener {
                override fun onPartial(
                    committed: String,
                    volatile: String,
                ) = currentSink.takePartial(takeId, committed, volatile)

                override fun onLevel(level: Float) = currentSink.takeLevel(takeId, level)

                override fun onFinished(text: String) = currentSink.takeFinished(takeId, text)

                override fun onUnavailable(
                    reason: OpenCodeDictationUnavailableReason,
                    message: UiText?,
                ) = currentSink.takeFailed(takeId, reason, message)
            },
            languageTag = currentTag,
        )
    }
    LaunchedEffect(session, takeId, transcribing) {
        if (takeId != null && transcribing) session.finish()
    }
}

/** Wall-clock seconds the card's clock shows: the take while it runs, frozen once Done is tapped. */
@Composable
internal fun rememberDictationElapsedSeconds(dictation: ComposerDictationUiState?): Long {
    val take = dictation?.take
    val nowMs = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = take != null && take.endedAtEpochMs == null
    LaunchedEffect(take?.id, running) {
        if (!running) return@LaunchedEffect
        while (true) {
            nowMs.longValue = System.currentTimeMillis()
            delay(DICTATION_CLOCK_TICK_MS)
        }
    }
    if (take == null) return 0L
    val end = take.endedAtEpochMs ?: nowMs.longValue
    return ((end - take.startedAtEpochMs).coerceAtLeast(0L)) / 1000L
}

private const val DICTATION_CLOCK_TICK_MS = 250L
