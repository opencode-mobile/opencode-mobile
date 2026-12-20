package dev.opencode.hexcode.home

import dev.opencode.hexcode.designsystem.components.HexDialMode
import dev.opencode.voiceengine.EngineOptions
import dev.opencode.voiceengine.ModelFile
import dev.opencode.voiceengine.SpeechModel
import dev.opencode.voiceengine.SpeechModels
import dev.opencode.voiceengine.VoiceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/** app-plan.md, Speech line and dial: the dial, the sheet's top, its phases and what it says about the model. */
class SpeechReadyTest {
    private val dropped = SpeechStatus.Loading(SpeechDownload(done = 160, total = 640, retryIn = 4))

    @Test
    fun theDialFollowsTheModel() {
        assertEquals(SpeechDialLook(HexDialMode.Downloading, 0.25f), SpeechDialLook.of(SpeechStatus.Loading(SpeechDownload(160, 640))))
        // Grey while the connection is down, and while the download hasn't started (no arc at all).
        assertEquals(SpeechDialLook(HexDialMode.Stalled, 0.25f), SpeechDialLook.of(dropped))
        assertEquals(SpeechDialLook(HexDialMode.Stalled, 0f), SpeechDialLook.of(SpeechStatus.Loading(stage = SpeechStage.NotOnPhone)))
        assertEquals(HexDialMode.Loading, SpeechDialLook.of(SpeechStatus.Loading()).mode)
        assertEquals(HexDialMode.WarmingUp, SpeechDialLook.of(SpeechStatus.Loading(stage = SpeechStage.WarmUp)).mode)
        assertEquals(SpeechDialLook(HexDialMode.Ready, 1f), SpeechDialLook.of(SpeechStatus.Ready))
        // Failed shows where the download stopped, or the full ring when it failed to load.
        assertEquals(SpeechDialLook(HexDialMode.Failed, 0.5f), SpeechDialLook.of(SpeechStatus.Failed, SpeechDownload(320, 640)))
        assertEquals(SpeechDialLook(HexDialMode.Failed, 1f), SpeechDialLook.of(SpeechStatus.Failed))
    }

    @Test
    fun theDraftLabelsDialAgreesWithItsWords() {
        val loading = DraftLabel.SpeechLoading
        // A take still waits while the model has just become ready: "loading" keeps the loading dial, not the green one.
        assertEquals(HexDialMode.Loading, SpeechDialLook.of(loading, SpeechStatus.Ready, null).mode)
        assertEquals(HexDialMode.Loading, SpeechDialLook.of(loading, SpeechStatus.Failed, null).mode)
        assertEquals(HexDialMode.WarmingUp, SpeechDialLook.of(loading, SpeechStatus.Loading(stage = SpeechStage.WarmUp), null).mode)
        assertEquals(SpeechDialLook(HexDialMode.Stalled, 0.25f), SpeechDialLook.of(DraftLabel.SpeechRetrying(4), dropped, null))
        // Failed fills to where the download stopped.
        val stopped = SpeechDownload(160, 640)
        assertEquals(SpeechDialLook(HexDialMode.Failed, 0.25f), SpeechDialLook.of(DraftLabel.SpeechFailed, SpeechStatus.Failed, stopped))
        assertEquals(SpeechDialLook(HexDialMode.Failed, 1f), SpeechDialLook.of(DraftLabel.SpeechFailed, SpeechStatus.Failed, null))
    }

    @Test
    fun theSpeedFollowsTheRegion() {
        assertEquals("8.4", megabytesPerSecond(8_400_000, Locale.US))
        assertEquals("8,4", megabytesPerSecond(8_400_000, Locale.GERMANY))
    }

    @Test
    fun thePhases() {
        val a = SpeechPhase.Ahead
        val n = SpeechPhase.Now
        val d = SpeechPhase.Done
        assertEquals(listOf(a, a, a, a), SpeechPhase.of(SpeechStatus.Loading(stage = SpeechStage.NotOnPhone), stopped = false))
        assertEquals(listOf(n, a, a, a), SpeechPhase.of(SpeechStatus.Loading(SpeechDownload(1, 2)), stopped = false))
        assertEquals(listOf(SpeechPhase.NowDropped, a, a, a), SpeechPhase.of(dropped, stopped = false))
        assertEquals(listOf(d, n, a, a), SpeechPhase.of(SpeechStatus.Loading(), stopped = false))
        assertEquals(listOf(d, d, n, a), SpeechPhase.of(SpeechStatus.Loading(stage = SpeechStage.WarmUp), stopped = false))
        assertEquals(listOf(d, d, d, d), SpeechPhase.of(SpeechStatus.Ready, stopped = false))
        // Red where it failed: in the download when it stopped short, else in the load.
        assertEquals(listOf(SpeechPhase.Failed, a, a, a), SpeechPhase.of(SpeechStatus.Failed, stopped = true))
        assertEquals(listOf(d, SpeechPhase.Failed, a, a), SpeechPhase.of(SpeechStatus.Failed, stopped = false))
    }

    @Test
    fun theHero() {
        assertEquals(SpeechHero.ConnectionDropped, SpeechHero.of(dropped))
        assertEquals(SpeechHero.Downloading, SpeechHero.of(SpeechStatus.Loading(SpeechDownload(1, 2))))
        assertEquals(SpeechHero.WarmingUp, SpeechHero.of(SpeechStatus.Loading(stage = SpeechStage.WarmUp)))
        assertEquals(SpeechHero.NotOnPhone, SpeechHero.of(SpeechStatus.Loading(stage = SpeechStage.NotOnPhone)))
    }

    @Test
    fun theModelComesFromTheModelList() {
        val model =
            SpeechModel(
                id = "parakeet-v2-q8",
                title = "Parakeet V2 · Q8",
                engine = "transcribe.cpp",
                kind = "Q8_0",
                params = 0,
                license = "",
                source = "",
                note = "",
                librispeechWer = null,
                fleursWer = null,
                files = listOf(ModelFile("a", "", 400_000_000, ""), ModelFile("b", "", 261_190_513, "")),
                family = "parakeet",
            )
        val failed = VoiceEngine.ModelState.Failed("gone", done = 120_000_000, total = model.bytes + SpeechModels.PAUSES.bytes)
        val info = SpeechModelInfo.of(model, EngineOptions(), VoiceEngine.PausesState.NotOnPhone, failed)
        assertEquals("Parakeet V2", info.name)
        assertEquals("Q8", info.variant)
        assertEquals(661_190_513L, info.bytes)
        assertEquals("ggml, CPU · Parakeet", info.runtimeDetail)
        assertEquals("Silero VAD v6.2", info.pausesName)
        // The pause detector comes with the first download.
        assertEquals(model.bytes + SpeechModels.PAUSES.bytes, info.toDownload)
        assertEquals(SpeechDownload(120_000_000, failed.total), info.stopped)
        // A model that failed to load didn't stop short.
        val loadFailed = VoiceEngine.ModelState.Failed("no memory", done = model.bytes, total = model.bytes)
        assertNull(SpeechModelInfo.of(model, EngineOptions(), VoiceEngine.PausesState.Downloaded, loadFailed).stopped)
    }

    private fun parakeet(
        id: String,
        title: String,
        bytes: Long,
    ) = SpeechModel(
        id = id,
        title = title,
        engine = "transcribe.cpp",
        kind = "Q8_0",
        params = 0,
        license = "",
        source = "",
        note = "",
        librispeechWer = null,
        fleursWer = null,
        files = listOf(ModelFile("a", "", bytes, "")),
        family = "parakeet",
    )

    @Test
    fun theSheetOffersTheDefaultThenTheMoreAccurateModel() {
        val v2 = parakeet(SpeechModels.MORE_ACCURATE, "Parakeet V2 · Q8", 729_574_912)
        val small = parakeet(SpeechModels.DICTATION_DEFAULT, "Parakeet 110M · Q8", 135_000_000)
        val other = parakeet("whisper-base-q8", "Whisper Base · Q8", 1)
        val choices = SpeechModelChoice.of(listOf(v2, other, small), active = small.id) { it == v2 }
        assertEquals(listOf("Parakeet 110M", "Parakeet V2"), choices.map { it.name })
        assertEquals(listOf(true, false), choices.map { it.isDefault })
        assertEquals(listOf(true, false), choices.map { it.inUse })
        assertEquals(listOf(false, true), choices.map { it.onPhone })
        assertEquals(729_574_912L, choices[1].bytes)
    }

    @Test
    fun switchingWaitsForADownloadOrLoad() {
        assertEquals(true, SpeechModelChoice.canSwitch(SpeechStatus.Ready))
        assertEquals(true, SpeechModelChoice.canSwitch(SpeechStatus.Failed))
        assertEquals(true, SpeechModelChoice.canSwitch(SpeechStatus.Loading(stage = SpeechStage.NotOnPhone)))
        assertEquals(false, SpeechModelChoice.canSwitch(SpeechStatus.Loading(SpeechDownload(1, 2))))
        assertEquals(false, SpeechModelChoice.canSwitch(SpeechStatus.Loading(stage = SpeechStage.WarmUp)))
    }
}
