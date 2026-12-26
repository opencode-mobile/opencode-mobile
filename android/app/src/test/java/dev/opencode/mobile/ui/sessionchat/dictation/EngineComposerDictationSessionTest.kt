package dev.opencode.mobile.ui.sessionchat.dictation

import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.OpenCodeDictationUnavailableReason
import dev.opencode.voiceengine.DownloadProgress
import dev.opencode.voiceengine.EngineOptions
import dev.opencode.voiceengine.NoSpeechException
import dev.opencode.voiceengine.PauseDetector
import dev.opencode.voiceengine.SpeechModel
import dev.opencode.voiceengine.SpeechSpan
import dev.opencode.voiceengine.VoiceEngine
import dev.opencode.voiceengine.VoiceEngineApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class EngineComposerDictationSessionTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    @After
    fun tearDown() = scope.cancel()

    /** Runs the take's worker on the test dispatcher, so time stays virtual. */
    private inner class TestWorker : ExecutorCoroutineDispatcher() {
        var closed = false
        override val executor: Executor = Executor { it.run() }

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) = dispatcher.dispatch(context, block)

        override fun close() {
            closed = true
        }
    }

    /** One second of "audio" per take sample count; each transcription returns the next text. */
    private class FakeEngine(
        private val texts: ArrayDeque<String>,
    ) : VoiceEngineApi {
        var recorded = FloatArray(0)
        var recording = false
        var cancelled = 0
        val transcribed = mutableListOf<Int>()

        /** When set, a transcription waits for it and ignores cancellation, as the native call does. */
        var busy: kotlinx.coroutines.CompletableDeferred<Unit>? = null

        override val models: List<SpeechModel> = emptyList()
        override val activeModel: StateFlow<SpeechModel> get() = error("unused")
        override val modelState: StateFlow<VoiceEngine.ModelState> = MutableStateFlow(VoiceEngine.ModelState.Ready)
        override val options = EngineOptions()
        override val level: Float = 0.4f

        override fun isInstalled(model: SpeechModel) = true

        override fun bytesOnPhone(model: SpeechModel) = 0L

        override suspend fun download(
            model: SpeechModel,
            progress: (DownloadProgress) -> Unit,
        ) = Unit

        override fun allowMobileData(model: SpeechModel) = Unit

        override suspend fun use(
            model: SpeechModel,
            options: EngineOptions,
        ) = Unit

        override suspend fun prepare() = Unit

        override suspend fun delete(model: SpeechModel) = Unit

        override suspend fun addCustomModel(
            url: String,
            sha256: String,
            family: String,
            bytes: Long?,
            title: String?,
            languages: List<String>,
        ): SpeechModel = error("unused")

        override suspend fun removeCustomModel(id: String) = Unit

        override suspend fun removeAll() = Unit

        override fun startRecording() {
            recording = true
        }

        override fun samples(from: Int): FloatArray =
            if (from >=
                recorded.size
            ) {
                FloatArray(0)
            } else {
                recorded.copyOfRange(from, recorded.size)
            }

        override fun endTake(): FloatArray? = recorded.takeIf { recording }.also { recording = false }

        override fun cancelRecording() {
            recording = false
            cancelled++
        }

        override suspend fun transcribe(pcm: FloatArray): String {
            transcribed += pcm.size
            busy?.let { gate -> kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { gate.await() } }
            return texts.removeFirstOrNull() ?: throw NoSpeechException()
        }

        override fun pauseDetector(): PauseDetector? = null

        override fun close() = Unit
    }

    private class Listener : ComposerDictationSession.Listener {
        val partials = mutableListOf<String>()
        val levels = mutableListOf<Float>()
        var finished: String? = null
        var unavailable: OpenCodeDictationUnavailableReason? = null

        override fun onPartial(
            committed: String,
            volatile: String,
        ) {
            partials += committed
        }

        override fun onLevel(level: Float) {
            levels += level
        }

        override fun onFinished(text: String) {
            finished = text
        }

        override fun onUnavailable(
            reason: OpenCodeDictationUnavailableReason,
            message: UiText?,
        ) {
            unavailable = reason
        }
    }

    private val worker = TestWorker()
    private var loads = true

    private fun session(
        engine: VoiceEngineApi?,
        pauses: DictationPauses? = null,
    ) = EngineComposerDictationSession(
        scope = scope,
        engineOf = { engine },
        prepare = { loads },
        pausesOf = { pauses },
        worker = { worker },
    )

    @Test
    fun withoutPausesTheWholeTakeBecomesTextAtDone() =
        runTest(dispatcher) {
            val engine = FakeEngine(ArrayDeque(listOf("run the tests")))
            val listener = Listener()
            val session = session(engine)
            session.start(listener)
            advanceTimeBy(500)
            engine.recorded = FloatArray(32_000)
            assertTrue(listener.levels.isNotEmpty())

            session.finish()
            advanceUntilIdle()

            assertEquals("run the tests", listener.finished)
            assertEquals(listOf(32_000), engine.transcribed)
            assertTrue(worker.closed)
        }

    @Test
    fun eachPauseTurnsItsPartIntoTextWhileRecordingGoesOn() =
        runTest(dispatcher) {
            val engine = FakeEngine(ArrayDeque(listOf("first part", "second part")))
            val spans = ArrayDeque(listOf(listOf(SpeechSpan(0, 16_000, 24_000))))
            val pauses =
                object : DictationPauses {
                    var closed = false

                    override fun accept(samples: FloatArray): List<SpeechSpan> =
                        if (samples.isEmpty()) emptyList() else spans.removeFirstOrNull().orEmpty()

                    override fun close() {
                        closed = true
                    }
                }
            val listener = Listener()
            val session = session(engine, pauses)
            session.start(listener)
            advanceTimeBy(100)
            engine.recorded = FloatArray(24_000)
            advanceTimeBy(300)
            assertEquals(listOf("first part"), listener.partials)

            engine.recorded = FloatArray(40_000)
            session.finish()
            advanceUntilIdle()

            assertEquals("first part second part", listener.finished)
            assertEquals(listOf(24_000, 16_000), engine.transcribed)
            assertTrue(pauses.closed)
        }

    @Test
    fun aTakeWithNoSpeechFinishesEmpty() =
        runTest(dispatcher) {
            val engine = FakeEngine(ArrayDeque())
            val listener = Listener()
            val session = session(engine)
            session.start(listener)
            advanceTimeBy(300)
            engine.recorded = FloatArray(16_000)

            session.finish()
            advanceUntilIdle()

            assertEquals(null, listener.unavailable)
            assertEquals("", listener.finished)
        }

    @Test
    fun withoutAnEngineTheTakeShowsTheRecogniserError() =
        runTest(dispatcher) {
            val listener = Listener()
            session(engine = null).start(listener)
            advanceUntilIdle()

            assertEquals(OpenCodeDictationUnavailableReason.RecognizerError, listener.unavailable)
        }

    @Test
    fun recordingStartsBeforeTheModelLoads() =
        runTest(dispatcher) {
            val engine = FakeEngine(ArrayDeque(listOf("words")))
            val loaded = kotlinx.coroutines.CompletableDeferred<Boolean>()
            val listener = Listener()
            val session =
                EngineComposerDictationSession(scope, { engine }, { loaded.await() }, pausesOf = { null }, worker = { worker })
            session.start(listener)
            advanceTimeBy(100)
            assertTrue(engine.recording)

            engine.recorded = FloatArray(16_000)
            session.finish()
            advanceUntilIdle()
            assertFalse(engine.recording)
            assertEquals(null, listener.finished)
            loaded.complete(true)
            advanceUntilIdle()

            assertEquals("words", listener.finished)
        }

    @Test
    fun aModelThatDoesNotLoadDropsTheTakeWithTheRecogniserError() =
        runTest(dispatcher) {
            loads = false
            val engine = FakeEngine(ArrayDeque(listOf("never")))
            val listener = Listener()
            val session = session(engine)
            session.start(listener)
            advanceTimeBy(100)
            engine.recorded = FloatArray(16_000)

            session.finish()
            advanceUntilIdle()

            assertEquals(OpenCodeDictationUnavailableReason.RecognizerError, listener.unavailable)
            assertEquals(null, listener.finished)
            assertTrue(engine.cancelled > 0)
            assertTrue(engine.transcribed.isEmpty())
        }

    @Test
    fun stopDropsTheTakeWithoutText() =
        runTest(dispatcher) {
            val engine = FakeEngine(ArrayDeque(listOf("never")))
            val listener = Listener()
            val session = session(engine)
            session.start(listener)
            advanceTimeBy(200)

            session.stop()
            advanceUntilIdle()

            assertEquals(null, listener.finished)
            assertTrue(engine.cancelled > 0)
            assertTrue(engine.transcribed.isEmpty())
        }

    @Test
    fun aStoppedTakeStillTranscribingLeavesTheNextTakesRecordingAlone() =
        runTest(dispatcher) {
            val engine = FakeEngine(ArrayDeque(listOf("late words")))
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
            engine.busy = gate
            val pauses =
                object : DictationPauses {
                    var spans = ArrayDeque(listOf(listOf(SpeechSpan(0, 16_000, 24_000))))

                    override fun accept(samples: FloatArray): List<SpeechSpan> =
                        if (samples.isEmpty()) emptyList() else spans.removeFirstOrNull().orEmpty()

                    override fun close() = Unit
                }
            val session = session(engine, pauses)
            session.start(Listener())
            advanceTimeBy(100)
            engine.recorded = FloatArray(24_000)
            advanceTimeBy(300)
            assertEquals(listOf(24_000), engine.transcribed)

            // Cancel during the pause's transcription, then the mic again before it returns.
            session.stop()
            val next = Listener()
            session.start(next)
            advanceTimeBy(100)
            assertTrue(engine.recording)

            gate.complete(Unit)
            advanceTimeBy(500)

            val stillRecording = engine.recording
            val cancels = engine.cancelled
            session.stop()
            advanceUntilIdle()

            assertTrue("the next take still records", stillRecording)
            assertEquals(1, cancels)
            assertEquals(null, next.unavailable)
        }
}
