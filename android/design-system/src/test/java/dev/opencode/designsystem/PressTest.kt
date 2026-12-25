package dev.opencode.designsystem

import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.Offset
import dev.opencode.designsystem.draw.followPresses
import dev.opencode.designsystem.draw.shortestPress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a press shows, in milliseconds, with a hold of 100. */
@OptIn(ExperimentalCoroutinesApi::class)
class PressTest {
    private val press = PressInteraction.Press(Offset.Zero)

    private suspend fun TestScope.shown(interactions: Flow<Interaction>): List<Pair<Long, Boolean>> =
        buildList { interactions.followPresses(hold = { 100 }, now = { currentTime }) { add(currentTime to it) } }

    @Test
    fun aTapThatEndsAtOnceStillShows() =
        runTest {
            val seen =
                shown(
                    flow {
                        emit(press)
                        emit(PressInteraction.Release(press))
                    },
                )
            assertEquals(listOf(0L to true, 100L to false), seen)
        }

    @Test
    fun aLongPressEndsWithItsRelease() =
        runTest {
            val seen =
                shown(
                    flow {
                        emit(press)
                        delay(500)
                        emit(PressInteraction.Release(press))
                    },
                )
            assertEquals(listOf(0L to true, 500L to false), seen)
        }

    @Test
    fun aPressThatBecomesAScrollEndsAtOnce() =
        runTest {
            val seen =
                shown(
                    flow {
                        emit(press)
                        delay(20)
                        emit(PressInteraction.Cancel(press))
                    },
                )
            assertEquals(listOf(0L to true, 20L to false), seen)
        }

    @Test
    fun aSecondTapKeepsThePressShowing() =
        runTest {
            val again = PressInteraction.Press(Offset.Zero)
            val seen =
                shown(
                    flow {
                        emit(press)
                        emit(PressInteraction.Release(press))
                        delay(60)
                        emit(again)
                        emit(PressInteraction.Release(again))
                    },
                )
            assertEquals(listOf(0L to true, 60L to true, 160L to false), seen)
        }

    @Test
    fun aPressIsAtFullStrengthForTheSharedRulesTime() {
        val quick = 150L
        assertTrue(shortestPress(quick) - quick >= 200)
    }
}
