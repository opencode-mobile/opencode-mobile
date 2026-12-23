package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.components.OpenCodeFloatingPill
import dev.opencode.mobile.ui.components.OpenCodeFloatingPillLayout
import dev.opencode.mobile.ui.components.OpenCodeFloatingPillState
import dev.opencode.mobile.ui.components.OpenCodeTurnStatusAttentionMark
import dev.opencode.mobile.ui.components.OpenCodeTurnStatusPill
import dev.opencode.mobile.ui.components.OpenCodeTurnStatusPillPhase
import dev.opencode.mobile.ui.icons.OpenCodeIcons

internal val floatingPillGalleryLayouts =
    listOf(
        "Icon + label" to OpenCodeFloatingPillLayout.IconLabel(OpenCodeIcons.CallSplit, "+128 −14"),
        "Icon only" to OpenCodeFloatingPillLayout.IconOnly(OpenCodeIcons.ArrowDownward, "Scroll to end"),
        "Live counter" to OpenCodeFloatingPillLayout.Counter("1 subagent · 2 shells"),
        "Live counter, waiting item" to OpenCodeFloatingPillLayout.Counter("general needs input · 2 running", waiting = true),
        "Label + close" to OpenCodeFloatingPillLayout.Closable("Request failed"),
        "Icon + label + close" to OpenCodeFloatingPillLayout.Closable("Try dictation", OpenCodeIcons.Mic),
        "Label only" to OpenCodeFloatingPillLayout.Label("+3"),
        "Progress ring" to OpenCodeFloatingPillLayout.Progress("Speech model 42%", 0.42f),
    )

@Composable
fun FloatingPillGalleryScreen(modifier: Modifier = Modifier) {
    var log by remember { mutableStateOf("Tap a pill") }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(
            text =
                "Every layout in every state, then compact. Needs attention adds an amber ring; a waiting counter swaps its " +
                    "working dots for a pulsing dot; done shows a check.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        floatingPillGalleryLayouts.forEach { (title, layout) ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                OpenCodeFloatingPillState.entries.forEach { state ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(state.spokenName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(104.dp),
                        )
                        OpenCodeFloatingPill(
                            layout = layout,
                            state = state,
                            onClick = { log = "Tapped ${layout.label}, ${state.name}" },
                            onClose = { log = "Dismissed ${layout.label}" },
                        )
                    }
                }
            }
        }
        var turnDone by remember { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "Turn status", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "One pill: the working dots fade into the check, full and round.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val turnPhase = if (turnDone) OpenCodeTurnStatusPillPhase.Done else OpenCodeTurnStatusPillPhase.Working("Working")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OpenCodeTurnStatusPill(phase = turnPhase)
                OpenCodeTurnStatusPill(phase = turnPhase, compact = true)
            }
            OpenCodeChoiceBadge(label = "Done", selected = turnDone, onClick = { turnDone = !turnDone })
            OpenCodeTurnStatusPill(phase = OpenCodeTurnStatusPillPhase.Working("Compacting…"))
            OpenCodeTurnStatusPill(phase = OpenCodeTurnStatusPillPhase.Working("Sending 40%"))
            OpenCodeTurnStatusPill(
                phase = OpenCodeTurnStatusPillPhase.Attention("Waiting for you", OpenCodeTurnStatusAttentionMark.PulsingDot),
            )
            OpenCodeTurnStatusPill(
                phase = OpenCodeTurnStatusPillPhase.Attention("general needs input", OpenCodeTurnStatusAttentionMark.PulsingDot),
                onClick = { log = "Tapped general needs input" },
            )
            OpenCodeTurnStatusPill(
                phase = OpenCodeTurnStatusPillPhase.Attention("Review permission", OpenCodeTurnStatusAttentionMark.Reopen),
                onClick = { log = "Tapped Review permission" },
            )
            OpenCodeTurnStatusPill(
                phase = OpenCodeTurnStatusPillPhase.Attention("Answer question", OpenCodeTurnStatusAttentionMark.Reopen),
                onClick = { log = "Tapped Answer question" },
            )
            OpenCodeTurnStatusPill(
                phase = OpenCodeTurnStatusPillPhase.Failed("Request failed"),
                onClick = { log = "Tapped Request failed" },
                onClose = { log = "Dismissed Request failed" },
            )
        }
        var folded by remember { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "Fold to compact", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "One pill folds its width to the round mark and back; the label and ✕ fold away, nothing cross-fades.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OpenCodeChoiceBadge(label = "Compact", selected = folded, onClick = { folded = !folded })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OpenCodeFloatingPill(
                    layout = OpenCodeFloatingPillLayout.Closable("Request failed"),
                    state = OpenCodeFloatingPillState.Error,
                    compact = folded,
                    badgeCount = if (folded) 3 else 0,
                    onClick = { log = "Tapped Request failed" },
                    onClose = { log = "Dismissed Request failed" },
                )
                OpenCodeFloatingPill(
                    layout = OpenCodeFloatingPillLayout.Counter("Syncing"),
                    state = OpenCodeFloatingPillState.Live,
                    compact = folded,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "Compact (keyboard up)", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Each layout above, left to right, shrunk to its mark. Layouts without one show a dot in the state's colour.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OpenCodeFloatingPillState.entries.forEach { state ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(state.spokenName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(96.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        floatingPillGalleryLayouts.forEach { (_, layout) ->
                            OpenCodeFloatingPill(
                                layout = layout,
                                state = state,
                                compact = true,
                                onClick = { log = "Tapped compact ${layout.label}, ${state.name}" },
                            )
                        }
                    }
                }
            }
        }
        Text(text = log, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
