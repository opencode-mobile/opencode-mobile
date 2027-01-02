package dev.opencode.mobile.ui.components

import dev.opencode.mobile.ui.components.OpenCodeSessionConnectionStatus.AuthFailed
import dev.opencode.mobile.ui.components.OpenCodeSessionConnectionStatus.Connecting
import dev.opencode.mobile.ui.components.OpenCodeSessionConnectionStatus.Live
import dev.opencode.mobile.ui.components.OpenCodeSessionConnectionStatus.Offline
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OpenCodeQuietConnectionStatusTest {
    /** Reports statuses the way the composable does: a new one cancels the last. */
    private class Harness(
        private val scope: TestScope,
        initial: OpenCodeSessionConnectionStatus,
    ) {
        private val state = OpenCodeQuietConnectionStatusState(initial, scope.testTimeSource)
        private var job: Job? = null

        init {
            report(initial)
        }

        fun report(status: OpenCodeSessionConnectionStatus) {
            job?.cancel()
            job = scope.launch { state.show(status) }
            scope.runCurrent()
        }

        fun elapse(millis: Long) {
            scope.advanceTimeBy(millis)
            scope.runCurrent()
        }

        fun assertShows(
            dot: OpenCodeSessionConnectionStatus,
            text: OpenCodeSessionConnectionStatus?,
        ) {
            val displayed = state.displayed
            assertEquals(dot, displayed.dot)
            assertEquals(text, displayed.text.takeIf { displayed.showsText })
        }
    }

    @Test
    fun quickReconnectOnlyChangesTheDot() =
        runTest {
            val harness = Harness(this, Live)
            harness.report(Connecting)
            harness.assertShows(dot = Connecting, text = null)
            harness.elapse(1_999)
            harness.assertShows(dot = Connecting, text = null)

            harness.report(Live)
            harness.assertShows(dot = Live, text = null)
            harness.elapse(5_000)
            harness.assertShows(dot = Live, text = null)
        }

    @Test
    fun slowReconnectShowsTextAfterTwoSeconds() =
        runTest {
            val harness = Harness(this, Live)
            harness.report(Connecting)
            harness.elapse(2_000)
            harness.assertShows(dot = Connecting, text = Connecting)

            harness.elapse(800)
            harness.report(Live)
            harness.assertShows(dot = Live, text = null)
        }

    @Test
    fun textStaysForItsMinimumWithTheDotStillConnecting() =
        runTest {
            val harness = Harness(this, Live)
            harness.report(Connecting)
            harness.elapse(2_100)
            harness.report(Live)
            harness.elapse(699)
            harness.assertShows(dot = Connecting, text = Connecting)
            harness.elapse(1)
            harness.assertShows(dot = Live, text = null)
        }

    @Test
    fun firstConnectionWaitsLikeAReconnect() =
        runTest {
            val harness = Harness(this, Connecting)
            harness.assertShows(dot = Connecting, text = null)
            harness.elapse(2_000)
            harness.assertShows(dot = Connecting, text = Connecting)
        }

    @Test
    fun problemsShowTextWithoutTheConnectingWait() =
        runTest {
            listOf(Offline, AuthFailed).forEach { problem ->
                val harness = Harness(this, Live)
                harness.report(problem)
                harness.elapse(300)
                harness.assertShows(dot = problem, text = problem)
            }
        }

    @Test
    fun offlineForAMomentOnReturnToTheForegroundShowsNothing() =
        runTest {
            val harness = Harness(this, Live)
            harness.report(Offline)
            harness.elapse(50)
            harness.assertShows(dot = Live, text = null)
            harness.report(Connecting)
            harness.elapse(1_000)
            harness.assertShows(dot = Connecting, text = null)
            harness.report(Live)
            harness.assertShows(dot = Live, text = null)
        }

    @Test
    fun textStaysUpFromOfflineToConnecting() =
        runTest {
            val harness = Harness(this, Live)
            harness.report(Offline)
            harness.elapse(5_000)
            harness.report(Connecting)
            harness.assertShows(dot = Connecting, text = Connecting)
        }
}
