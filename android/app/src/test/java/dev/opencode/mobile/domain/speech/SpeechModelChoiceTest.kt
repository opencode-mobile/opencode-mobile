package dev.opencode.mobile.domain.speech

import dev.opencode.mobile.domain.speech.SpeechModelCatalogue.BUILT_IN
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue.PARAKEET_110M
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue.PARAKEET_ULTRA
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue.PARAKEET_V2
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue.WHISPER_LARGE_TURBO
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue.WHISPER_SMALL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechModelChoiceTest {
    private fun choice(
        spoken: String = "en",
        installed: List<String> = emptyList(),
        builtIn: Boolean = true,
        found: List<SpeechModel> = emptyList(),
    ): SpeechModelChoice {
        val models =
            SpeechModelCatalogue.models(SpeechModelFixtures.engineEntries(), builtIn).let { list ->
                val at = list.indexOfFirst { it.builtIn }.takeIf { it >= 0 } ?: list.size
                list.take(at) + found + list.drop(at)
            }
        val phases =
            (
                installed +
                    listOfNotNull(
                        BUILT_IN.takeIf { builtIn },
                    )
            ).associateWith { SpeechModelPhase.Installed as SpeechModelPhase }
        return SpeechModelChoice(models = models, spoken = spoken, phases = phases).settled()
    }

    @Test
    fun theCatalogueIsInPickerOrderWithBuiltInLast() {
        assertEquals(
            listOf(PARAKEET_110M, PARAKEET_V2, PARAKEET_ULTRA, WHISPER_SMALL, WHISPER_LARGE_TURBO, BUILT_IN),
            choice().models.map { it.id },
        )
    }

    @Test
    fun englishSuggestsTheFirstModel() {
        val c = choice(spoken = "en")

        assertEquals(PARAKEET_110M, c.suggested()?.id)
        assertEquals(PARAKEET_110M, c.chosen)
        assertNull(c.active)
        assertFalse(c.picked)
    }

    @Test
    fun aEuropeanLanguageSuggestsParakeetUltra() {
        assertEquals(PARAKEET_ULTRA, choice(spoken = "de").chosen)
    }

    @Test
    fun anyOtherLanguageSuggestsWhisperSmall() {
        assertEquals(WHISPER_SMALL, choice(spoken = "ja").chosen)
    }

    @Test
    fun aModelOnThePhoneThatKnowsTheLanguageWinsOverTheSuggestion() {
        val c = choice(spoken = "de", installed = listOf(WHISPER_SMALL))

        assertEquals(WHISPER_SMALL, c.chosen)
        assertEquals(WHISPER_SMALL, c.active)
        assertTrue(c.ready)
    }

    @Test
    fun builtInIsNeverChosenAutomatically() {
        val c = choice(spoken = "en", builtIn = true)

        assertEquals(PARAKEET_110M, c.chosen)
        assertNull(c.active)
    }

    @Test
    fun pickingBuiltInMakesDictationReadyAtOnce() {
        val c = choice().pick(BUILT_IN)

        assertEquals(BUILT_IN, c.chosen)
        assertEquals(BUILT_IN, c.active)
        assertTrue(c.picked)
    }

    @Test
    fun downloadingThenInstallingMakesTheModelActive() {
        val started = choice().startDownload()
        assertTrue(started.busy)
        assertTrue(started.picked)

        val done = started.withPhase(PARAKEET_110M, SpeechModelPhase.Installed)
        assertFalse(done.busy)
        assertEquals(PARAKEET_110M, done.active)
    }

    @Test
    fun aSecondDownloadDoesNotStartWhileOneRuns() {
        val started = choice().startDownload().withPhase(PARAKEET_110M, SpeechModelPhase.Downloading(10, 100))

        assertEquals(started, started.startDownload())
    }

    @Test
    fun cancelForgetsTheProgress() {
        val c = choice().startDownload().cancel()

        assertEquals(SpeechModelPhase.None, c.phaseOf(PARAKEET_110M))
        assertFalse(c.busy)
    }

    @Test
    fun aFailedDownloadCanStartAgain() {
        val failed = choice().startDownload().withPhase(PARAKEET_110M, SpeechModelPhase.Failed(SpeechModelProblem.Connection))

        assertTrue(failed.startDownload().phaseOf(PARAKEET_110M) is SpeechModelPhase.Downloading)
    }

    @Test
    fun waitingForWifiIsBusyAndTryAgainIsNotConsent() {
        val waiting = choice().startDownload().withPhase(PARAKEET_110M, SpeechModelPhase.WaitingForWifi(0, 100))

        assertTrue(waiting.busy)
        assertEquals(waiting, waiting.startDownload())
    }

    @Test
    fun choosingAnotherModelWhileOneDownloadsDropsTheUnfinishedOneAndKeepsTheActive() {
        val c =
            choice(installed = listOf(PARAKEET_110M))
                .pick(PARAKEET_V2)
                .startDownload()
                .pick(WHISPER_SMALL)

        assertEquals(WHISPER_SMALL, c.chosen)
        assertEquals(SpeechModelPhase.None, c.phaseOf(PARAKEET_V2))
        // "Whisper Small · using Parakeet 110M until ready"
        assertEquals(PARAKEET_110M, c.active)
    }

    @Test
    fun changingLanguageKeepsAPickedModelThatStillFits() {
        val c = choice(installed = listOf(WHISPER_SMALL)).pick(WHISPER_SMALL).speak("fr")

        assertEquals(WHISPER_SMALL, c.chosen)
        assertEquals(WHISPER_SMALL, c.active)
    }

    @Test
    fun changingToALanguageTheModelDoesNotKnowMovesOnWithoutDeletingAnything() {
        val c = choice(installed = listOf(PARAKEET_110M)).speak("ja")

        assertEquals(WHISPER_SMALL, c.chosen)
        assertNull(c.active)
        assertTrue(c.installed(PARAKEET_110M))
    }

    @Test
    fun removingTheModelInUseSwitchesToAnotherThatFits() {
        val c = choice(installed = listOf(PARAKEET_110M, WHISPER_SMALL)).pick(PARAKEET_110M)
        assertEquals(WHISPER_SMALL, c.nextAfterRemoving(PARAKEET_110M)?.id)

        val removed = c.removed(PARAKEET_110M)

        assertEquals(WHISPER_SMALL, removed.active)
        assertFalse(removed.installed(PARAKEET_110M))
    }

    @Test
    fun removingTheOnlyModelStopsDictation() {
        val c = choice(installed = listOf(PARAKEET_110M))
        assertNull(c.nextAfterRemoving(PARAKEET_110M))

        val removed = c.removed(PARAKEET_110M)

        assertNull(removed.active)
        assertEquals(PARAKEET_110M, removed.chosen)
        assertFalse(removed.picked)
    }

    @Test
    fun aFoundModelThatIsLeftUnfinishedLeavesThePicker() {
        val found = SpeechModelFixtures.found("custom-abc")
        val c = choice(found = emptyList()).adding(found).pick(found.id)
        assertEquals(found.id, c.chosen)

        val next = c.pick(PARAKEET_V2)

        assertNull(next.model(found.id))
        assertEquals(listOf(found), c.droppedCustomModels(next))
    }

    @Test
    fun aFoundModelGoesBeforeBuiltIn() {
        val found = SpeechModelFixtures.found("custom-abc")
        val ids = choice().adding(found).models.map { it.id }

        assertEquals(listOf(WHISPER_LARGE_TURBO, found.id, BUILT_IN), ids.takeLast(3))
    }

    @Test
    fun removingAFoundModelForgetsIt() {
        val found = SpeechModelFixtures.found("custom-abc")
        val c = choice(found = listOf(found), installed = listOf(found.id))

        assertNull(c.removed(found.id).model(found.id))
    }

    @Test
    fun withoutBuiltInThereIsNoBuiltInRow() {
        assertTrue(choice(builtIn = false).models.none { it.builtIn })
    }

    @Test
    fun aLanguageOnlyARemovedFoundModelKnewLeavesNoModelToSuggest() {
        // Only a found model's card can bring a language no catalogue model knows.
        val found = SpeechModelFixtures.found("custom-ga", languages = setOf("ga"))
        val c = choice(found = listOf(found), installed = listOf(found.id)).speak("ga")
        assertEquals(found.id, c.active)

        val removed = c.removed(found.id)

        assertNull(removed.suggested())
        assertNull(removed.chosen)
        assertNull(removed.active)
    }
}
