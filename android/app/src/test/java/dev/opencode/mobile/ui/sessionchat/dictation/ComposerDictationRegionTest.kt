package dev.opencode.mobile.ui.sessionchat.dictation

import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.text.resolve
import dev.opencode.mobile.ui.components.ComposerDictationPhase
import dev.opencode.mobile.ui.components.DictationNoticeKind
import dev.opencode.mobile.ui.components.DictationReviewWarning
import dev.opencode.mobile.ui.components.OpenCodeDictationUnavailableReason
import dev.opencode.mobile.ui.text.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerDictationRegionTest {
    private var now = 1_000L
    private val committed = mutableListOf<String>()
    private val sent = mutableListOf<String>()
    private var changes = 0
    private var blocked = false
    private val region =
        ComposerDictationRegion(
            nowMs = { now },
            logArea = DiagnosticLogArea.Chat,
            onChange = { changes += 1 },
            onCommit = { committed += it },
            onSend = { sent += it },
            canSend = { !blocked },
            canStart = { !blocked },
        )

    private val dictation get() = region.state.value.dictation
    private val notice get() = region.state.value.notice
    private val takeId get() = requireNotNull(dictation?.take).id
    private val texts get() = dictation?.recordings?.map { it.text }

    /** One full take: start, speak for [seconds], Done, then the session's final [text]. */
    private fun record(
        text: String,
        seconds: Long = 3,
    ) {
        region.startTake("English")
        now += seconds * 1000
        region.done()
        region.takeFinished(takeId, text)
    }

    @Test
    fun sendWaitsForFinalWordsEvenWithNoPreviewAndSendsOnlyOnce() {
        for (preview in listOf("", "Run the tests")) {
            region.startTake("English")
            val id = takeId
            region.takePartial(id, preview, "")
            region.send()
            region.send()
            assertEquals(ComposerDictationPhase.Transcribing, dictation?.phase)
            assertTrue(sent.isEmpty())
            region.takeFinished(id, "Run the tests on both platforms.")
            region.takeFinished(id, "duplicate")
            assertEquals(listOf("Run the tests on both platforms."), sent)
            assertTrue(committed.isEmpty())
            assertNull(dictation)
            sent.clear()
        }
    }

    @Test
    fun previewIsKeptWhenWordsAreOnlyAdded() {
        assertTrue(dictationPreviewIsKept("", "Run the tests"))
        assertTrue(dictationPreviewIsKept("run the tests", "Run the tests."))
        assertTrue(dictationPreviewIsKept("Run the tests", "Run the tests, on both platforms."))
        assertTrue(dictationPreviewIsKept("テストを", "テストを実行して"))
        assertFalse(dictationPreviewIsKept("Test iOS", "Test Android"))
        assertFalse(dictationPreviewIsKept("You can", "You cannot"))
        assertFalse(dictationPreviewIsKept("You can", "You can't"))
        assertFalse(dictationPreviewIsKept("Run the tests", "Run the"))
    }

    @Test
    fun aHostWithoutSendIgnoresSendAndShowsNoWarning() {
        val plain = ComposerDictationRegion(nowMs = { now }, logArea = DiagnosticLogArea.Chat, onChange = {}, onCommit = {})
        plain.startTake("English")
        val id = requireNotNull(plain.state.value.dictation?.take).id
        plain.takePartial(id, "Run the", "")
        plain.send()
        assertEquals(ComposerDictationPhase.Recording, plain.state.value.dictation?.phase)
        plain.done()
        plain.takeFailed(id, OpenCodeDictationUnavailableReason.RecognizerError, null)
        assertEquals(listOf("Run the"), plain.state.value.dictation?.recordings?.map { it.text })
        assertNull(plain.state.value.dictation?.warning)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun reviewInsteadKeepsFinalTextAndSendIncludesAllRecordings() {
        record("First")
        region.startTake("English")
        val id = takeId
        region.send()
        assertTrue(requireNotNull(dictation).sendAll)
        region.reviewInstead()
        assertEquals(ComposerDictationPhase.Transcribing, dictation?.phase)
        region.takeFinished(id, "Second")
        assertTrue(sent.isEmpty())
        region.select(requireNotNull(dictation).recordings.first().id)
        region.send()
        assertEquals(listOf("First Second"), sent)
    }

    @Test
    fun correctionsAndFailuresRequireReview() {
        region.startTake("English")
        region.takePartial(takeId, "Test ", "iOS")
        region.send()
        region.takePartial(takeId, "Test Android", "")
        region.takeFinished(takeId, "Test Android")
        assertEquals(DictationReviewWarning.Changed, dictation?.warning)
        region.startTake("English")
        val second = takeId
        region.send()
        region.takePartial(second, "and", " iOS")
        region.takeFailed(second, OpenCodeDictationUnavailableReason.RecognizerError, null)
        region.takeFinished(second, "late")
        assertEquals(DictationReviewWarning.Incomplete, dictation?.warning)
        assertEquals(listOf("Test Android", "and iOS"), texts)
        assertTrue(sent.isEmpty())
        // Editing the review keeps the warning: only a new take clears it.
        region.select(requireNotNull(dictation).recordings.first().id)
        region.deleteSelected()
        assertEquals(listOf("and iOS"), texts)
        assertEquals(DictationReviewWarning.Incomplete, dictation?.warning)
    }

    @Test
    fun emptyOrInterruptedTakeCannotSendPriorRecordings() {
        record("First")
        region.startTake("English")
        region.send()
        region.takeFinished(takeId, " ")
        region.startTake("English")
        val id = takeId
        region.send()
        region.cancelForBackground()
        region.takeFinished(id, "late")
        assertTrue(sent.isEmpty())
        assertEquals(listOf("First"), texts)
    }

    @Test
    fun sendWithReplacementRechecksReadinessBeforeDispatch() {
        record("First")
        record("Second")
        region.select(requireNotNull(dictation).recordings.first().id)
        region.startTake("English")
        region.send()
        blocked = true
        region.takeFinished(takeId, "Updated")
        assertEquals(listOf("Updated", "Second"), texts)
        assertTrue(sent.isEmpty())
        blocked = false
        region.send()
        assertEquals(listOf("Updated Second"), sent)
    }

    @Test
    fun aTakeRecordsThenTranscribesThenJoinsTheReview() {
        region.startTake("English")
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
        assertEquals(1_000L, dictation?.take?.startedAtEpochMs)
        val id = takeId
        region.takePartial(id, "Run the", " tests")
        region.takeLevel(id, 1.7f)
        assertEquals("Run the", dictation?.take?.committed)
        assertEquals(1f, dictation?.take?.level)

        now += 4_500
        region.done()
        assertEquals(ComposerDictationPhase.Transcribing, dictation?.phase)
        assertEquals(0f, dictation?.take?.level)
        // The clock stopped at Done; transcribing time does not count.
        now += 2_000
        region.takeFinished(id, "  Run the tests. ")

        val review = requireNotNull(dictation)
        assertEquals(ComposerDictationPhase.Review, review.phase)
        assertNull(review.take)
        assertEquals(listOf("Run the tests."), texts)
        assertEquals(4.5, review.recordings.single().durationSeconds, 0.0)
        assertEquals(id, review.recordings.single().id)
        assertTrue(changes > 0)
    }

    @Test
    fun liveTextIsOptional_aBatchEngineSendsOnlyLevelAndTheFinalText() {
        region.startTake("English")
        region.takeLevel(takeId, 0.4f)
        assertFalse(requireNotNull(dictation?.take).hasText)
        region.done()
        region.takeFinished(takeId, "Push the branch.")
        assertEquals(listOf("Push the branch."), texts)
    }

    @Test
    fun theSessionCanEndATakeOnItsOwnWithItsText() {
        region.startTake("English")
        region.takeFinished(takeId, "Heard before the recognizer stopped.")
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("Heard before the recognizer stopped."), texts)
    }

    @Test
    fun staleCallbacksFromAnEarlierTakeAreIgnored() {
        region.startTake("English")
        val first = takeId
        region.cancelRecording()
        region.startTake("English")
        region.takePartial(first, "old", "")
        region.takeFinished(first, "old")
        assertEquals("", dictation?.take?.committed)
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
    }

    @Test
    fun cancellingTheOnlyTakeClosesDictation() {
        region.startTake("English")
        region.cancelRecording()
        assertNull(dictation)
        assertNull(notice)
    }

    @Test
    fun cancellingRecordMoreReturnsToTheReview() {
        record("One.")
        region.startTake("English")
        region.cancelRecording()
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("One."), texts)
    }

    @Test
    fun reRecordReplacesOnlyTheSelectedRecordingInPlace() {
        record("One.")
        record("Two.")
        record("Three.")
        val second = requireNotNull(dictation).recordings[1].id
        region.select(second)
        region.startTake("English")
        assertEquals(second, dictation?.take?.replacesId)
        assertNull(dictation?.selectedId)
        region.done()
        region.takeFinished(takeId, "Second again.")
        assertEquals(listOf("One.", "Second again.", "Three."), texts)
    }

    @Test
    fun cancellingAReRecordKeepsAndReselectsTheOriginal() {
        record("One.")
        record("Two.")
        val first = requireNotNull(dictation).recordings[0].id
        region.select(first)
        region.startTake("English")
        region.cancelRecording()
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(first, dictation?.selectedId)
        assertEquals(listOf("One.", "Two."), texts)
        assertEquals(DictationNoticeKind.OriginalKept, notice?.kind)
        assertFalse(requireNotNull(notice).canUndo)
    }

    @Test
    fun anEmptyTakeAddsNothingAndSaysNoSpeech() {
        region.startTake("English")
        region.done()
        region.takeFinished(takeId, "   ")
        assertNull(dictation)
        assertEquals(DictationNoticeKind.NoSpeech, notice?.kind)
        assertNull(notice?.detail)

        record("One.")
        region.select(requireNotNull(dictation).recordings[0].id)
        region.startTake("English")
        region.done()
        region.takeFinished(takeId, "")
        assertEquals(listOf("One."), texts)
        assertEquals(DictationNoticeKind.NoSpeech, notice?.kind)
        assertEquals("Original recording kept", notice?.detail?.resolve(EnglishStrings))
    }

    @Test
    fun tapsToggleTheSelectionOnlyInReview() {
        record("One.")
        val id = requireNotNull(dictation).recordings[0].id
        region.select(id)
        assertEquals(id, dictation?.selectedId)
        region.select(id)
        assertNull(dictation?.selectedId)
        region.select(id)
        region.clearSelection()
        assertNull(dictation?.selectedId)

        region.startTake("English")
        region.select(id)
        assertNull(dictation?.selectedId)
    }

    @Test
    fun deleteRemovesTheSelectedRecordingAndUndoPutsItBackAtItsIndex() {
        record("One.")
        record("Two.")
        record("Three.")
        region.select(requireNotNull(dictation).recordings[1].id)
        region.deleteSelected()
        assertEquals(listOf("One.", "Three."), texts)
        assertNull(dictation?.selectedId)
        assertEquals(DictationNoticeKind.Deleted, notice?.kind)
        assertEquals("Two.", notice?.detail?.resolve(EnglishStrings))
        assertTrue(requireNotNull(notice).canUndo)

        region.undo()
        assertEquals(listOf("One.", "Two.", "Three."), texts)
        assertNull(notice)
    }

    @Test
    fun deletingTheLastRecordingClosesDictationAndUndoReopensTheReview() {
        record("Only.")
        region.select(requireNotNull(dictation).recordings[0].id)
        region.deleteSelected()
        assertNull(dictation)
        region.undo()
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("Only."), texts)
    }

    @Test
    fun clearEmptiesTheReviewAndStartsANewTake_undoPutsTheOldOnesFirst() {
        record("One.")
        record("Two.")
        region.clear()
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
        assertEquals(emptyList<String>(), texts)
        assertNull(dictation?.take?.replacesId)
        assertEquals(DictationNoticeKind.Cleared, notice?.kind)
        assertEquals("2 recordings", notice?.detail?.resolve(EnglishStrings))

        region.done()
        region.takeFinished(takeId, "Three.")
        region.undo()
        assertEquals(listOf("One.", "Two.", "Three."), texts)
    }

    @Test
    fun clearIsIgnoredWhileARecordingIsSelectedOrRecording() {
        record("One.")
        region.select(requireNotNull(dictation).recordings[0].id)
        region.clear()
        assertEquals(listOf("One."), texts)
        region.clearSelection()
        region.startTake("English")
        region.clear()
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
        assertEquals(listOf("One."), texts)
    }

    @Test
    fun cancellingTheTakeClearStartedBringsTheClearedRecordingsBack() {
        record("One.")
        record("Two.")
        region.clear()

        region.cancelRecording()

        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("One.", "Two."), texts)
        assertNull(notice)
        // Nothing left to undo: they are back already.
        region.undo()
        assertEquals(listOf("One.", "Two."), texts)
    }

    @Test
    fun anEmptyTakeAfterClearBringsTheClearedRecordingsBackWithNoSpeech() {
        record("One.")
        record("Two.")
        region.clear()
        region.done()

        region.takeFinished(takeId, "")

        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("One.", "Two."), texts)
        assertEquals(DictationNoticeKind.NoSpeech, notice?.kind)
        assertEquals(false, notice?.canUndo)
    }

    @Test
    fun theClearedRecordingsComeBackEvenAfterTheClearNoticeTimedOut() {
        record("One.")
        region.clear()
        region.dismissNotice()
        region.done()

        region.takeFinished(takeId, "  ")

        assertEquals(listOf("One."), texts)
    }

    @Test
    fun aTakeAfterClearThatFailsHavingHeardNothingBringsThemBack() {
        record("One.")
        region.clear()

        region.takeFailed(takeId, OpenCodeDictationUnavailableReason.RecognizerError, null)

        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("One."), texts)
    }

    @Test
    fun aTakeAfterClearThatFailsHavingHeardWordsKeepsThemAndTheUndo() {
        record("One.")
        region.clear()
        region.takePartial(takeId, "Two.", "")

        region.takeFailed(takeId, OpenCodeDictationUnavailableReason.RecognizerError, null)
        assertEquals(listOf("Two."), texts)
        assertEquals(DictationNoticeKind.Cleared, notice?.kind)

        region.undo()
        assertEquals(listOf("One.", "Two."), texts)
    }

    @Test
    fun undoOfClearDuringTheTakePutsThemBackOnceEvenIfTheTakeEndsEmpty() {
        record("One.")
        region.clear()
        region.undo()
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
        assertEquals(listOf("One."), texts)

        region.done()
        region.takeFinished(takeId, "")

        assertEquals(listOf("One."), texts)
    }

    @Test
    fun undoOfClearDuringTheTakeKeepsWhatTheTakeHeard() {
        record("One.")
        region.clear()
        region.undo()

        region.done()
        region.takeFinished(takeId, "Two.")

        assertEquals(listOf("One.", "Two."), texts)
    }

    @Test
    fun discardClosesDictationAndUndoRestoresTheReview() {
        record("One.")
        record("Two.")
        region.discard()
        assertNull(dictation)
        assertEquals(DictationNoticeKind.Discarded, notice?.kind)
        assertEquals("2 recordings", notice?.detail?.resolve(EnglishStrings))
        region.undo()
        assertEquals(listOf("One.", "Two."), texts)
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
    }

    @Test
    fun aNewTakeDropsTheNoticeAndItsUndo() {
        record("One.")
        region.discard()
        region.startTake("English")
        assertNull(notice)
        region.undo()
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
        assertEquals(emptyList<String>(), texts)
    }

    @Test
    fun dismissNoticeForgetsTheUndo() {
        record("One.")
        region.discard()
        region.dismissNotice()
        assertNull(notice)
        region.undo()
        assertNull(dictation)
    }

    @Test
    fun insertJoinsEveryRecordingWithSingleSpacesAndCloses() {
        record("One.")
        record("Two.")
        region.select(requireNotNull(dictation).recordings[0].id)
        region.insert()
        assertEquals(listOf("One. Two."), committed)
        assertNull(dictation)
        assertNull(notice)
    }

    @Test
    fun insertDoesNothingOutsideReview() {
        region.startTake("English")
        region.takePartial(takeId, "Something", "")
        region.insert()
        assertTrue(committed.isEmpty())
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
    }

    @Test
    fun aFailureWithNothingHeardAndNoRecordingsShowsTheReason() {
        region.startTake("English")
        region.takeFailed(takeId, OpenCodeDictationUnavailableReason.RecognizerError, UiText.verbatim("Busy"))
        val failed = requireNotNull(dictation)
        assertEquals(ComposerDictationPhase.Unavailable(OpenCodeDictationUnavailableReason.RecognizerError), failed.phase)
        assertNull(failed.take)
        region.cancel()
        assertNull(dictation)
    }

    @Test
    fun aFailureMidTakeKeepsWhatWasHeardAsARecording() {
        record("One.")
        region.startTake("English")
        region.takePartial(takeId, "Two", " so far")
        now += 2_000
        region.takeFailed(takeId, OpenCodeDictationUnavailableReason.RecognizerError, null)
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("One.", "Two so far"), texts)
        assertEquals(2.0, requireNotNull(dictation).recordings[1].durationSeconds, 0.0)
    }

    @Test
    fun aFailedReRecordWithNothingHeardKeepsAndReselectsTheOriginal() {
        record("One.")
        val first = requireNotNull(dictation).recordings[0].id
        region.select(first)
        region.startTake("English")
        region.takeFailed(takeId, OpenCodeDictationUnavailableReason.RecognizerError, null)
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("One."), texts)
        assertEquals(first, dictation?.selectedId)
    }

    @Test
    fun anUnavailableCardOverAReviewReturnsToItOnCancel() {
        record("One.")
        region.showUnavailable(OpenCodeDictationUnavailableReason.PermissionDenied)
        assertEquals(listOf("One."), texts)
        region.cancel()
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        region.startTake("English")
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
        assertEquals(listOf("One."), texts)
    }

    @Test
    fun anUnavailableCardWithoutRecordingsClosesOnCancel() {
        region.showUnavailable(OpenCodeDictationUnavailableReason.ModelNotInstalled, languageLabel = "English")
        assertEquals("English", dictation?.languageLabel)
        region.cancel()
        assertNull(dictation)
    }

    @Test
    fun modelDownloadUpdatesOnlyAModelCard() {
        region.modelDownload(OpenCodeDictationUnavailableReason.ModelDownloading, 0.3f)
        assertNull(dictation)

        region.showUnavailable(OpenCodeDictationUnavailableReason.ModelNotInstalled, languageLabel = "English")
        region.modelDownload(OpenCodeDictationUnavailableReason.ModelDownloading, 0.3f)
        assertEquals(OpenCodeDictationUnavailableReason.ModelDownloading, dictation?.unavailableReason)
        assertEquals(0.3f, dictation?.downloadProgress)
        assertEquals("English", dictation?.languageLabel)

        region.startTake("English")
        region.modelDownload(OpenCodeDictationUnavailableReason.ModelDownloadFailed)
        assertEquals(ComposerDictationPhase.Recording, dictation?.phase)
    }

    @Test
    fun backgroundCancelsOnlyTheActiveTake() {
        record("One.")
        region.cancelForBackground()
        assertEquals(listOf("One."), texts)
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)

        region.select(requireNotNull(dictation).recordings[0].id)
        region.startTake("English")
        region.done()
        region.cancelForBackground()
        assertEquals(ComposerDictationPhase.Review, dictation?.phase)
        assertEquals(listOf("One."), texts)
        assertEquals(requireNotNull(dictation).recordings[0].id, dictation?.selectedId)

        region.discardAll(reason = "lockout")
        region.startTake("English")
        region.cancelForBackground()
        assertNull(dictation)
    }

    @Test
    fun aLockoutOrDismissDiscardsEverythingWithoutUndo() {
        record("One.")
        region.discardAll(reason = "lockout")
        assertNull(dictation)
        assertNull(notice)
        region.undo()
        assertNull(dictation)
    }

    @Test
    fun aBlockedOwnerStartsNoTake() {
        blocked = true
        region.startTake("English")
        assertNull(dictation)
    }

    @Test
    fun spliceAddsASpaceOnlyWhenTheDraftBeforeTheCursorNeedsOne() {
        assertEquals("Hello big there" to 9, spliceDictationText("Hello there", 5, "big"))
        assertEquals("Hello big there" to 9, spliceDictationText("Hello  there", 6, "big"))
        assertEquals("big" to 3, spliceDictationText("", 0, "big"))
        assertEquals("bigHello" to 3, spliceDictationText("Hello", 0, "big"))
        assertEquals("Hello big" to 9, spliceDictationText("Hello", 99, "big"))
    }
}
