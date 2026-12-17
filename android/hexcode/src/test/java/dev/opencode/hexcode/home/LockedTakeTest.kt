package dev.opencode.hexcode.home

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * app-plan.md, Dictation › Locked takes and States per chunk: a take's pauses are found from its start, a locked take is
 * transcribed in parts while it records, and it stays one chunk. A take held long is transcribed in parts too; a shorter
 * held take stays whole.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LockedTakeTest {
    private val dispatcher = StandardTestDispatcher()

    /**
     * Dictation whose pauses the test makes: [cut] sends a part whose samples carry its number, and its text is
     * "Part N."; a take turned into text whole has samples of 0 and reads "The whole take.".
     */
    private class Cutting : Dictation {
        override val level = 0f
        override val speech = MutableStateFlow<SpeechStatus>(SpeechStatus.Ready)

        override fun reload() = Unit

        var pausesReady = true
        var recording = false
        var parts: SendChannel<TakePart>? = null
        var splits = 0

        /** Sent when the take ends: the audio after the last cut, when there was speech in it. */
        var rest: Int? = null

        /** Closes the parts with an error at the end, as a pause detector that broke would. */
        var breakAtEnd = false
        val transcribed = mutableListOf<Int>()
        val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()
        var failOn: Int? = null

        /** How long the whole take is, in seconds. */
        var takeSeconds = 10

        /** The engine's time for each second of audio, in ms: the wait grows with what it's given. */
        var costMsPerSecond = 0L

        override fun start(onFailed: (Throwable) -> Unit) {
            recording = true
        }

        override fun split(parts: SendChannel<TakePart>): Boolean {
            if (!pausesReady) return false
            splits += 1
            this.parts = parts
            return true
        }

        /** Part [number] is cut: it starts [from] seconds into the take and is [seconds] long. */
        fun cut(
            number: Int,
            from: Int = 0,
            seconds: Int = 1,
        ) {
            parts!!.trySend(part(number, last = false, from, seconds))
        }

        private fun part(
            number: Int,
            last: Boolean,
            from: Int = 0,
            seconds: Int = 1,
        ) = TakePart(number, from * 16_000, FloatArray(seconds * 16_000) { number.toFloat() }, last, 0, 0)

        /** How long the audio after the last cut is, in seconds. */
        var restSeconds = 1

        override suspend fun end(): FloatArray? {
            if (!recording) return null
            recording = false
            parts?.let { channel ->
                rest?.let { channel.trySend(part(it, last = true, seconds = restSeconds)) }
                if (breakAtEnd) channel.close(IllegalStateException("The detector broke.")) else channel.close()
            }
            parts = null
            return FloatArray(16_000 * takeSeconds)
        }

        override fun drop() {
            recording = false
            parts = null
        }

        override suspend fun transcribe(samples: FloatArray): String {
            val number = samples.first().toInt()
            gates[number]?.await()
            if (costMsPerSecond > 0) delay(samples.size * costMsPerSecond / 16_000)
            transcribed += number
            if (failOn == number) error("The engine crashed.")
            return if (number == 0) "The whole take." else "Part $number."
        }
    }

    private val store = MemoryTakeStore()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun HomeViewModel.lock() {
        press()
        release(TalkRelease.Tap)
    }

    private val HomeViewModel.draft get() = uiState.value.draft

    @Test
    fun theTextGrowsWhileTheTakeIsStillListening() =
        runTest(dispatcher) {
            val dictation = Cutting()
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            assertEquals(1, dictation.splits)
            dictation.cut(1)
            advanceUntilIdle()
            assertEquals("Part 1.", vm.draft.live?.soFar)
            assertEquals(ChunkState.Listening, vm.draft.live?.state)
            dictation.cut(2)
            advanceUntilIdle()
            assertEquals("Part 1. Part 2.", vm.draft.live?.soFar)
            // Still one take, recording, and nothing to send yet.
            assertTrue(vm.draft.chunks.isEmpty())
            assertFalse(vm.uiState.value.canSend)
        }

    @Test
    fun afterReleaseOnlyTheLastPartIsTranscribedThenTheChunkHasItsText() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { rest = 3 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            dictation.cut(2)
            advanceUntilIdle()
            dictation.gates[3] = CompletableDeferred()
            vm.tapLocked()
            advanceUntilIdle()
            // The last part is on its way: the chunk is Transcribing, showing what it has so far, and Send waits.
            val waiting = vm.draft.chunks.single()
            assertEquals(ChunkState.Transcribing, waiting.state)
            assertEquals("Part 1. Part 2.", waiting.soFar)
            assertFalse(vm.uiState.value.canSend)
            dictation.gates.getValue(3).complete(Unit)
            advanceUntilIdle()
            val done = vm.draft.chunks.single()
            assertEquals(ChunkState.Text("Part 1. Part 2. Part 3."), done.state)
            assertEquals("", done.soFar)
            // Each part once, in order; the whole take never.
            assertEquals(listOf(1, 2, 3), dictation.transcribed)
            assertTrue(vm.uiState.value.canSend)
        }

    @Test
    fun partsAreTranscribedOneAtATimeInOrder() =
        runTest(dispatcher) {
            val dictation = Cutting()
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.gates[1] = CompletableDeferred()
            dictation.cut(1)
            dictation.cut(2)
            dictation.cut(3)
            advanceUntilIdle()
            // Part 1 holds the engine: the others wait behind it.
            assertTrue(dictation.transcribed.isEmpty())
            assertEquals("", vm.draft.live?.soFar)
            dictation.gates.getValue(1).complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(1, 2, 3), dictation.transcribed)
            assertEquals("Part 1. Part 2. Part 3.", vm.draft.live?.soFar)
        }

    @Test
    fun releaseWithNoSpeechSinceTheLastCutNeedsNoMoreTranscribing() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { rest = null }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            advanceUntilIdle()
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("Part 1.", vm.draft.text)
            assertEquals(listOf(1), dictation.transcribed)
        }

    @Test
    fun aLockedTakeWithNoCutIsTranscribedWhole() =
        runTest(dispatcher) {
            val dictation = Cutting()
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("The whole take.", vm.draft.text)
            assertEquals(listOf(0), dictation.transcribed)
        }

    @Test
    fun pausesAreFoundFromTheStartOfEveryTake() =
        runTest(dispatcher) {
            val dictation = Cutting()
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            assertEquals(1, dictation.splits)
            // Cut while held: not transcribed yet.
            dictation.cut(1)
            dictation.cut(2)
            advanceUntilIdle()
            assertTrue(dictation.transcribed.isEmpty())
            // Locked a few seconds in, the take keeps those cuts and transcribes them now.
            vm.release(TalkRelease.Lock)
            advanceUntilIdle()
            assertEquals(listOf(1, 2), dictation.transcribed)
            assertEquals("Part 1. Part 2.", vm.draft.live?.soFar)
            dictation.rest = 3
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("Part 1. Part 2. Part 3.", vm.draft.text)
        }

    @Test
    fun aShortTakeReleasedWhileHeldIsTranscribedWholeAndItsCutsAreLetGo() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { rest = 3 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.cut(1)
            dictation.cut(2)
            vm.release(TalkRelease.End)
            advanceUntilIdle()
            assertEquals("The whole take.", vm.draft.text)
            assertEquals(listOf(0), dictation.transcribed)
        }

    @Test
    fun aTakeHeldLongIsTranscribedInPartsWhileItRecords() =
        runTest(dispatcher) {
            val dictation = Cutting()
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            // Cuts in the first seconds change nothing: the take may still be a short one.
            dictation.cut(1, from = 0, seconds = 5)
            dictation.cut(2, from = 5, seconds = 6)
            advanceUntilIdle()
            assertTrue(dictation.transcribed.isEmpty())
            // A part that ends 12 s or more in: the take is a long one, and its parts so far are transcribed now.
            dictation.cut(3, from = 11, seconds = 4)
            advanceUntilIdle()
            assertEquals(listOf(1, 2, 3), dictation.transcribed)
            dictation.cut(4, from = 15, seconds = 5)
            advanceUntilIdle()
            assertEquals(listOf(1, 2, 3, 4), dictation.transcribed)
            // Held, it looks as a held take always did: no text shows yet.
            assertEquals(TalkMode.Holding, vm.uiState.value.talk)
            assertEquals("", vm.draft.live?.soFar)
            // After release only the audio since the last cut is left, and the chunk shows what it has meanwhile.
            dictation.rest = 5
            dictation.gates[5] = CompletableDeferred()
            vm.release(TalkRelease.End)
            advanceUntilIdle()
            val waiting = vm.draft.chunks.single()
            assertEquals(ChunkState.Transcribing, waiting.state)
            assertEquals("Part 1. Part 2. Part 3. Part 4.", waiting.soFar)
            dictation.gates.getValue(5).complete(Unit)
            advanceUntilIdle()
            // The whole take never goes to the engine.
            assertEquals("Part 1. Part 2. Part 3. Part 4. Part 5.", vm.draft.text)
            assertEquals(listOf(1, 2, 3, 4, 5), dictation.transcribed)
        }

    @Test
    fun aHeldTakeCutOnlyInItsFirst12sStaysWhole() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { rest = 3 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.cut(1, from = 0, seconds = 5)
            dictation.cut(2, from = 5, seconds = 6)
            advanceUntilIdle()
            vm.release(TalkRelease.End)
            advanceUntilIdle()
            assertEquals("The whole take.", vm.draft.text)
            assertEquals(listOf(0), dictation.transcribed)
        }

    /**
     * The wait after release, with an engine that takes 100 ms for each second of audio (a mid-range phone): a 63 s
     * take held all the way, cut every 12 s, then 3 s after the last cut.
     */
    private suspend fun TestScope.waitAfterReleaseMs(pausesReady: Boolean): Long {
        val dictation =
            Cutting().apply {
                this.pausesReady = pausesReady
                costMsPerSecond = 100
                takeSeconds = 63
                rest = 6
                restSeconds = 3
            }
        val vm = HomeViewModel(dictation, takes = store)
        vm.press()
        for (number in 1..5) {
            advanceTimeBy(12_000)
            if (pausesReady) dictation.cut(number, from = (number - 1) * 12, seconds = 12)
        }
        advanceTimeBy(3_000)
        val released = currentTime
        val texted =
            async {
                vm.uiState.first { state ->
                    state.draft.chunks
                        .singleOrNull()
                        ?.state is ChunkState.Text
                }
                currentTime
            }
        vm.release(TalkRelease.End)
        return texted.await() - released
    }

    @Test
    fun aLongHeldTakesTextComesAsSoonAsItsLastPartIsDone() =
        runTest(dispatcher) {
            // Whole, as before (and still without the pause detector): the wait is for all 63 s.
            assertEquals(6_300L, waitAfterReleaseMs(pausesReady = false))
            // In parts: the first five were done while the take recorded, so the wait is for the last 3 s only.
            assertEquals(300L, waitAfterReleaseMs(pausesReady = true))
        }

    @Test
    fun lockingATakeAlreadyHeldLongShowsItsTextAtOnceAndTranscribesNothingTwice() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { rest = 3 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.cut(1, from = 0, seconds = 13)
            advanceUntilIdle()
            assertEquals(listOf(1), dictation.transcribed)
            assertEquals("", vm.draft.live?.soFar)
            // The lock shows the text it already has, before anything else runs.
            vm.release(TalkRelease.Lock)
            assertEquals("Part 1.", vm.draft.live?.soFar)
            dictation.cut(2, from = 13, seconds = 4)
            advanceUntilIdle()
            assertEquals("Part 1. Part 2.", vm.draft.live?.soFar)
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("Part 1. Part 2. Part 3.", vm.draft.text)
            assertEquals(listOf(1, 2, 3), dictation.transcribed)
        }

    @Test
    fun aPartOfAHeldTakeStillBeingTranscribedAtTheLockShowsOnceDone() =
        runTest(dispatcher) {
            val dictation = Cutting()
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.gates[1] = CompletableDeferred()
            dictation.cut(1, from = 0, seconds = 13)
            advanceUntilIdle()
            vm.release(TalkRelease.Lock)
            assertEquals("", vm.draft.live?.soFar)
            dictation.gates.getValue(1).complete(Unit)
            advanceUntilIdle()
            assertEquals("Part 1.", vm.draft.live?.soFar)
            assertEquals(listOf(1), dictation.transcribed)
        }

    @Test
    fun aTakeHeldLongBeforeTheModelIsReadyWaitsWhole() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { speech.value = SpeechStatus.Loading() }
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.cut(1, from = 0, seconds = 13)
            advanceUntilIdle()
            assertTrue(dictation.transcribed.isEmpty())
            dictation.rest = 2
            vm.release(TalkRelease.End)
            advanceUntilIdle()
            assertEquals(
                ChunkState.Waiting,
                vm.draft.chunks
                    .single()
                    .state,
            )
            dictation.speech.value = SpeechStatus.Ready
            advanceUntilIdle()
            assertEquals("The whole take.", vm.draft.text)
            assertEquals(listOf(0), dictation.transcribed)
        }

    @Test
    fun aLongHoldLockedOnceTheModelIsReadyKeepsItsParts() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { speech.value = SpeechStatus.Loading() }
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            // Past 12 s before the model is ready: the take isn't long yet, but its parts are kept.
            dictation.cut(1, from = 0, seconds = 13)
            advanceUntilIdle()
            assertTrue(dictation.transcribed.isEmpty())
            dictation.speech.value = SpeechStatus.Ready
            advanceUntilIdle()
            vm.release(TalkRelease.Lock)
            advanceUntilIdle()
            assertEquals("Part 1.", vm.draft.live?.soFar)
            dictation.rest = 2
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("Part 1. Part 2.", vm.draft.text)
            assertEquals(listOf(1, 2), dictation.transcribed)
        }

    @Test
    fun aLongHoldGoesInPartsAtItsNextCutOnceTheModelIsReady() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { speech.value = SpeechStatus.Loading() }
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.cut(1, from = 0, seconds = 13)
            advanceUntilIdle()
            dictation.speech.value = SpeechStatus.Ready
            dictation.cut(2, from = 13, seconds = 4)
            advanceUntilIdle()
            assertEquals(listOf(1, 2), dictation.transcribed)
            dictation.rest = 3
            vm.release(TalkRelease.End)
            advanceUntilIdle()
            assertEquals("Part 1. Part 2. Part 3.", vm.draft.text)
            assertEquals(listOf(1, 2, 3), dictation.transcribed)
        }

    @Test
    fun aDetectorThatBreaksOnATakeHeldLongLeavesItToBeTranscribedWhole() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { breakAtEnd = true }
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.cut(1, from = 0, seconds = 13)
            advanceUntilIdle()
            vm.release(TalkRelease.End)
            advanceUntilIdle()
            assertEquals("The whole take.", vm.draft.text)
        }

    @Test
    fun aFailedPartOfATakeHeldLongIsTheOnlyOneTriedAgain() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { failOn = 2 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.cut(1, from = 0, seconds = 13)
            dictation.cut(2, from = 13, seconds = 4)
            advanceUntilIdle()
            dictation.rest = 3
            vm.release(TalkRelease.End)
            advanceUntilIdle()
            assertEquals(
                ChunkState.Failed(retry = true),
                vm.draft.chunks
                    .single()
                    .state,
            )
            dictation.failOn = null
            dictation.transcribed.clear()
            vm.retryTakes()
            advanceUntilIdle()
            assertEquals(listOf(2), dictation.transcribed)
            assertEquals("Part 1. Part 2. Part 3.", vm.draft.text)
        }

    @Test
    fun droppingATakeHeldLongDiscardsItsText() =
        runTest(dispatcher) {
            val dictation = Cutting()
            val vm = HomeViewModel(dictation, takes = store)
            vm.press()
            dictation.cut(1, from = 0, seconds = 13)
            advanceUntilIdle()
            vm.release(TalkRelease.Drop)
            advanceUntilIdle()
            assertTrue(vm.draft.isEmpty)
            assertEquals(listOf(1), dictation.transcribed)
        }

    @Test
    fun droppingDuringAPartStopsItAndDiscardsTheText() =
        runTest(dispatcher) {
            val dictation = Cutting()
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            advanceUntilIdle()
            dictation.gates[2] = CompletableDeferred()
            dictation.cut(2)
            dictation.cut(3)
            advanceUntilIdle()
            vm.dropTakeNow()
            // The engine would have finished part 2 now; its text, and part 3, go with the take.
            dictation.gates.getValue(2).complete(Unit)
            advanceUntilIdle()
            assertTrue(vm.draft.isEmpty)
            assertEquals(HomeNotice.TakeDropped, vm.uiState.value.notice)
            assertEquals(listOf(1), dictation.transcribed)
            // The next take starts clean.
            dictation.rest = 1
            vm.lock()
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("Part 1.", vm.draft.text)
        }

    @Test
    fun withoutThePauseDetectorALockedTakeIsTranscribedWholeAfterRelease() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { pausesReady = false }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            assertNull(dictation.parts)
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("The whole take.", vm.draft.text)
            assertEquals(listOf(0), dictation.transcribed)
        }

    @Test
    fun aTakeLockedBeforeTheModelIsReadyWaitsWhole() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { speech.value = SpeechStatus.Loading() }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            dictation.rest = 2
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals(
                ChunkState.Waiting,
                vm.draft.chunks
                    .single()
                    .state,
            )
            dictation.speech.value = SpeechStatus.Ready
            advanceUntilIdle()
            assertEquals("The whole take.", vm.draft.text)
            assertEquals(listOf(0), dictation.transcribed)
        }

    @Test
    fun aFailedPartDoesNotStopTheOthersAndTryAgainRedoesOnlyIt() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { failOn = 2 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            dictation.cut(2)
            dictation.cut(3)
            advanceUntilIdle()
            // Part 3 has its text, but it only shows once part 2 has its own.
            assertEquals(listOf(1, 2, 3), dictation.transcribed)
            assertEquals("Part 1.", vm.draft.live?.soFar)
            dictation.rest = 4
            vm.tapLocked()
            advanceUntilIdle()
            val chunk = vm.draft.chunks.single()
            assertEquals(ChunkState.Failed(retry = true), chunk.state)
            assertEquals("", chunk.soFar)
            assertTrue(vm.draft.canRetry)
            dictation.failOn = null
            dictation.transcribed.clear()
            vm.retryTakes()
            advanceUntilIdle()
            assertEquals(listOf(2), dictation.transcribed)
            assertEquals("Part 1. Part 2. Part 3. Part 4.", vm.draft.text)
        }

    @Test
    fun aPartThatFailsAgainKeepsTheTakeFailed() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { failOn = 1 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            dictation.rest = 2
            vm.tapLocked()
            advanceUntilIdle()
            vm.retryTakes()
            advanceUntilIdle()
            assertEquals(
                ChunkState.Failed(retry = true),
                vm.draft.chunks
                    .single()
                    .state,
            )
            dictation.failOn = null
            vm.retryTakes()
            advanceUntilIdle()
            assertEquals("Part 1. Part 2.", vm.draft.text)
        }

    @Test
    fun aDetectorThatBreaksLeavesTheTakeToBeTranscribedWhole() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { breakAtEnd = true }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            advanceUntilIdle()
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("The whole take.", vm.draft.text)
        }

    @Test
    fun reRecordingIsOneLockedTakeThatReplacesTheWholeChunk() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { rest = 2 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("Part 1. Part 2.", vm.draft.text)
            vm.selectChunk(0)
            dictation.rest = 3
            vm.rerecord()
            assertEquals(2, dictation.splits)
            vm.tapLocked()
            advanceUntilIdle()
            assertEquals("Part 3.", vm.draft.text)
            assertEquals(1, vm.draft.chunks.size)
        }

    @Test
    fun deletingALockedTakeDeletesAllOfIt() =
        runTest(dispatcher) {
            val dictation = Cutting().apply { rest = 2 }
            val vm = HomeViewModel(dictation, takes = store)
            vm.lock()
            dictation.cut(1)
            vm.tapLocked()
            advanceUntilIdle()
            vm.selectChunk(0)
            vm.deleteChunk()
            assertTrue(vm.draft.chunks.isEmpty())
            assertNotNull(vm.draft.deleted)
        }

    @Test
    fun theDraftCountsTheTextSoFarAsItGrows() {
        val draft = Draft().startTake().let { it.withSoFar(it.live!!.id, "Rename the login screen.") }
        assertEquals("Rename the login screen.".length, draft.characters)
    }
}
