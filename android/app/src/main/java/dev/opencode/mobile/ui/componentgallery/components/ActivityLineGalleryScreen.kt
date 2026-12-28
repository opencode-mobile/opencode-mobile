package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeActivityLine
import dev.opencode.mobile.ui.components.OpenCodeActivityLineDestination
import dev.opencode.mobile.ui.components.OpenCodeActivityLineStack
import dev.opencode.mobile.ui.components.OpenCodeActivityLineState

/** States of the Activity Line, shared with the component captures. */
enum class ActivityLineSample(
    val title: String,
) {
    Running("Running"),
    RunningWithAgent("Running, with agent"),
    Finished("Finished"),
    FinishedFailed("Finished, failed"),
    LongFailed("Long, failed"),
    Thought("Thought"),
    BetweenMessages("Between messages"),
}

@Composable
fun ActivityLineGalleryScreen(modifier: Modifier = Modifier) {
    val nowMs = remember { System.currentTimeMillis() }
    var lastTap by remember { mutableStateOf<String?>(null) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        ActivityLineSample.entries.forEach { sample ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = sample.title, style = MaterialTheme.typography.labelLarge, color = openCodeColor("text-strong"))
                ActivityLineSampleView(sample, nowMs) { lastTap = it }
            }
        }
        Text(
            text = lastTap ?: "Tap a line to open the activity sheet; tap an agent's line to open its child session.",
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weaker"),
        )
    }
}

@Composable
fun ActivityLineSampleView(
    sample: ActivityLineSample,
    nowMs: Long,
    onTap: (String) -> Unit = {},
) {
    val openActivity = { onTap("Line tapped: opens the activity sheet") }

    @Composable
    fun line(
        text: String,
        state: OpenCodeActivityLineState,
    ) = OpenCodeActivityLineStack { OpenCodeActivityLine(text = text, state = state, onTap = openActivity) }

    when (sample) {
        ActivityLineSample.Running -> line("Running ./gradlew test", OpenCodeActivityLineState.Running(nowMs - 4_000))
        ActivityLineSample.RunningWithAgent ->
            OpenCodeActivityLineStack {
                OpenCodeActivityLine(
                    text = "Editing InvoiceTotals.kt",
                    state = OpenCodeActivityLineState.Running(nowMs - 2_000),
                    onTap = openActivity,
                )
                OpenCodeActivityLine(
                    text = "Explore: Searching roundTotal",
                    state = OpenCodeActivityLineState.Running(nowMs - 9_000),
                    destination = OpenCodeActivityLineDestination.ChildSession,
                    onTap = { onTap("Agent line tapped: opens its child session") },
                )
            }
        ActivityLineSample.Finished -> line("Edited 2 files \u00B7 Ran 2 commands", OpenCodeActivityLineState.Finished(0))
        ActivityLineSample.FinishedFailed -> line("Edited 2 files \u00B7 Ran 2 commands", OpenCodeActivityLineState.Finished(1))
        ActivityLineSample.LongFailed ->
            line(
                "Edited 2 files \u00B7 Ran 2 commands \u00B7 Used Explore \u00B7 Read orders.json \u00B7 Searched roundTotal",
                OpenCodeActivityLineState.Finished(1),
            )
        ActivityLineSample.Thought -> line("Thought", OpenCodeActivityLineState.Finished(0))
        ActivityLineSample.BetweenMessages ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Message("Found it. Each line is rounded before tax is added, so the cents drift.")
                line("Edited 2 files \u00B7 Ran 2 commands", OpenCodeActivityLineState.Finished(0))
                Message("Totals are now rounded once, after tax. All 148 tests pass.")
            }
    }
}

@Composable
private fun Message(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = openCodeColor("text-strong"))
}
