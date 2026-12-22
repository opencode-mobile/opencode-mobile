package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ui.components.OpenCodeStepRail
import dev.opencode.mobile.ui.components.OpenCodeStepRailItem
import dev.opencode.mobile.ui.components.OpenCodeStepRailSamples
import dev.opencode.mobile.ui.components.OpenCodeStepRailStatus
import kotlinx.coroutines.delay

@Composable
fun StepRailGalleryScreen(modifier: Modifier = Modifier) {
    val nowMs = remember { System.currentTimeMillis() }
    var unfolded by rememberSaveable { mutableStateOf(false) }
    val foldedSteps =
        if (unfolded) {
            List(6) { index ->
                OpenCodeStepRailItem.Step(
                    id = "earlier-$index",
                    title = if (index == 2) "Ran npm run lint" else "File$index.kt",
                    detail = if (index == 2) "Exited with code 2" else null,
                    status = if (index == 2) OpenCodeStepRailStatus.Failed else OpenCodeStepRailStatus.Completed,
                )
            } + OpenCodeStepRailSamples.foldedWithFailure.drop(1)
        } else {
            OpenCodeStepRailSamples.foldedWithFailure
        }

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(StepRailGalleryLiveTurn.TICK_MS)
            tick++
        }
    }
    val liveTurn = StepRailGalleryLiveTurn.rows(tick, nowMs)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        GallerySample("Live turn (loops: steps arrive, branch, rejoin and fold)") {
            OpenCodeStepRail(
                steps = liveTurn.first,
                isLive = true,
                thinking = liveTurn.second,
                onStepTap = {},
                onFoldTap = {},
                onChildSessionTap = {},
            )
        }
        GallerySample("Live, one running step") {
            OpenCodeStepRail(
                steps = OpenCodeStepRailSamples.liveOneRunning(nowMs),
                isLive = true,
                thinking = false,
                onStepTap = {},
                onFoldTap = {},
                onChildSessionTap = {},
            )
        }
        GallerySample("Live, parallel steps and a child session") {
            OpenCodeStepRail(
                steps = OpenCodeStepRailSamples.liveParallelWithChild(nowMs),
                isLive = true,
                thinking = false,
                onStepTap = {},
                onFoldTap = {},
                onChildSessionTap = {},
            )
        }
        GallerySample("Folded with a failure, thinking (tap the fold row)") {
            OpenCodeStepRail(
                steps = foldedSteps,
                isLive = true,
                thinking = true,
                onStepTap = {},
                onFoldTap = { unfolded = !unfolded },
                onChildSessionTap = {},
            )
        }
        GallerySample("Finished") {
            OpenCodeStepRail(
                steps = OpenCodeStepRailSamples.finished,
                isLive = false,
                thinking = false,
                onStepTap = {},
                onFoldTap = {},
                onChildSessionTap = {},
            )
        }
    }
}

/**
 * A scripted turn that loops: steps start and settle one after another, two
 * run in parallel (the second branches, then rejoins the rail when the first
 * settles), and settled steps fold once there are more than four.
 */
internal object StepRailGalleryLiveTurn {
    const val TICK_MS = 1_000L

    private class ScriptStep(
        val id: String,
        val title: String,
        val detail: String?,
        val start: Int,
        val end: Int,
    )

    private val script =
        listOf(
            ScriptStep("s0", "Thought · 1.2s", null, 0, 1),
            ScriptStep("s1", "SessionChatScreen.kt", null, 1, 3),
            ScriptStep("s2", "Searching stepRail", "14 matches", 3, 5),
            ScriptStep("s3", "Editing OpenCodeStepRail.kt", null, 5, 8),
            ScriptStep("s4", "Running ./gradlew assembleDebug", null, 6, 10),
            ScriptStep("s5", "build.gradle.kts", null, 10, 11),
            ScriptStep("s6", "Running ./gradlew testDebugUnitTest", "12 passed", 12, 15),
            ScriptStep("s7", "Thought · 0.8s", null, 15, 16),
        )

    /** The turn ends a tick after its last step settles; the rail then rests until the loop restarts. */
    private const val TURN_END_TICK = 16
    private const val LOOP_TICKS = 19
    private const val FOLD_THRESHOLD = 4
    private const val FOLD_KEEP = 3

    fun rows(
        tick: Int,
        startMs: Long,
    ): Pair<List<OpenCodeStepRailItem>, Boolean> {
        val t = tick % LOOP_TICKS
        val loopStartMs = startMs + (tick - t) * TICK_MS
        val present = script.filter { it.start <= t }
        val running = present.map { t < it.end }
        val settled = present.filterIndexed { index, _ -> !running[index] }
        val foldCount = if (settled.size > FOLD_THRESHOLD) settled.size - FOLD_KEEP else 0
        val foldedIds = settled.take(foldCount).mapTo(HashSet()) { it.id }
        val steps =
            buildList {
                if (foldCount > 0) add(OpenCodeStepRailItem.Fold(count = foldCount))
                present.forEachIndexed { index, step ->
                    if (step.id in foldedIds) return@forEachIndexed
                    val isRunning = running[index]
                    add(
                        OpenCodeStepRailItem.Step(
                            id = step.id,
                            title = step.title,
                            detail = if (isRunning) null else step.detail,
                            status = if (isRunning) OpenCodeStepRailStatus.Running else OpenCodeStepRailStatus.Completed,
                            startedAtMs = loopStartMs + step.start * TICK_MS,
                            isBranch = isRunning && running.getOrNull(index - 1) == true,
                        ),
                    )
                }
            }
        return steps to (t <= TURN_END_TICK && running.none { it })
    }
}

@Composable
private fun GallerySample(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
    }
}
