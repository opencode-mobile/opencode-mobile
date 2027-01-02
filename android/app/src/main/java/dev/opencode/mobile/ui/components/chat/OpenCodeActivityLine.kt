package dev.opencode.mobile.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.sessionchat.SessionChatChildSessionElapsed

/** Whether an [OpenCodeActivityLine] names the step running now or says what the run did. */
sealed interface OpenCodeActivityLineState {
    /** Shimmering text with live elapsed time from [startedAtMs]. */
    data class Running(
        val startedAtMs: Long?,
    ) : OpenCodeActivityLineState

    /** Still text; [failedCount] above 0 adds a muted `1 failed` that never truncates. */
    data class Finished(
        val failedCount: Int,
    ) : OpenCodeActivityLineState
}

/** What a tap on an [OpenCodeActivityLine] opens, for the accessibility text. */
enum class OpenCodeActivityLineDestination { Activity, ChildSession }

private val LineSpacing = 6.dp
private val LineTapHeight = 48.dp

/** Pulls `· 1 failed` in to a word space, so it reads as the summary's last part. */
private val LineSeparatorInset = (-2).dp

/** The gap between blocks of a message, so the tap target reaches the neighbours, not into them. */
private val LineVerticalBleed = 8.dp

/** How far the keyboard focus ring extends past the text on each side. */
private val LineFocusBleed = 8.dp

private const val LINE_PRESSED_ALPHA = 0.5f
private const val LINE_PRESS_FADE_OUT_MS = 150

/**
 * Activity Line (#1403): a run of an agent's steps as one muted, tappable line of text with a
 * chevron, for the Minimal timeline. Long text truncates; the elapsed time, `1 failed` and the
 * chevron stay. The row is a full tap target but takes up less height in the layout
 * ([OpenCodeActivityLineStack]), so it reads as text between messages.
 */
@Composable
fun OpenCodeActivityLine(
    text: String,
    state: OpenCodeActivityLineState,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    destination: OpenCodeActivityLineDestination = OpenCodeActivityLineDestination.Activity,
) {
    val running = state as? OpenCodeActivityLineState.Running
    val failedCount = (state as? OpenCodeActivityLineState.Finished)?.failedCount ?: 0
    val now by rememberActivityClock(ticking = running?.startedAtMs != null)
    val elapsed = running?.let { SessionChatChildSessionElapsed.format(it.startedAtMs, now) }
    val failed =
        if (failedCount > 0) {
            pluralStringResource(R.plurals.component_activity_line_failed_count, failedCount, failedCount)
        } else {
            null
        }
    val label = listOfNotNull(text, elapsed, failed).joinToString(", ")
    val opensActivity = destination == OpenCodeActivityLineDestination.Activity
    val description = if (opensActivity) stringResource(R.string.component_activity_card_opens_activity, label) else label
    val shape = RoundedCornerShape(OpenCodeRadius.small)
    // A press dims the text, as a link does. A ripple would show the tap target, which is taller
    // than the line and touches the messages around it.
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed) LINE_PRESSED_ALPHA else 1f,
        animationSpec = if (pressed) snap() else tween(LINE_PRESS_FADE_OUT_MS),
        label = "activity-line-press",
    )
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .bleedHorizontally(LineFocusBleed)
                .clip(shape)
                .openCodeFocusRing(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClickLabel = if (opensActivity) null else stringResource(R.string.component_activity_card_opens_child_session_hint),
                    role = Role.Button,
                    onClick = onTap,
                ).semantics(mergeDescendants = true) { contentDescription = description }
                .heightIn(min = LineTapHeight)
                .padding(horizontal = LineFocusBleed)
                .graphicsLayer { this.alpha = alpha },
        horizontalArrangement = Arrangement.spacedBy(LineSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineLabel(text = text, running = running != null)
        if (elapsed != null) {
            Text(
                text = elapsed,
                style = activityMonoCaption(),
                color = openCodeColor("text-base"),
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        if (failed != null) {
            Text(
                text = "\u00B7 $failed",
                style = MaterialTheme.typography.bodyMedium,
                color = openCodeColor("text-base"),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(x = LineSeparatorInset).clearAndSetSemantics {},
            )
        }
        ActivityChevron(placement = ActivityChevronPlacement.Line)
    }
}

/** The text takes what the trailing parts leave, and no more than it needs. */
@Composable
private fun RowScope.LineLabel(
    text: String,
    running: Boolean,
) {
    // Tool text quotes server content (`Running ./gradlew test`), so it takes its own direction.
    val style = MaterialTheme.typography.bodyMedium.ownDirectionLabel()
    val modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics {}
    if (running && rememberActivityAnimationsOn()) {
        val phase by rememberRunningPhase()
        Text(
            text = text,
            style = style.copy(brush = runningShimmerBrush(phase, "text-strong")),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    } else {
        Text(text = text, style = style, color = openCodeColor("text-base"), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
    }
}

/**
 * The lines of one run, one under the other. Each keeps its full tap target; the space above and
 * below overlaps the gap to the neighbouring messages instead of adding to it.
 */
@Composable
fun OpenCodeActivityLineStack(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth().bleedVertically(LineVerticalBleed), content = content)
}

/** Lets the content draw and take taps [amount] past the top and bottom of the space it takes up. */
private fun Modifier.bleedVertically(amount: Dp): Modifier =
    layout { measurable, constraints ->
        val bleed = amount.roundToPx()
        val placeable = measurable.measure(constraints.copy(minHeight = 0))
        layout(width = placeable.width, height = (placeable.height - bleed * 2).coerceAtLeast(0)) {
            placeable.place(x = 0, y = -bleed)
        }
    }

@Preview(showBackground = true, name = "Activity Line Light")
@Composable
private fun OpenCodeActivityLinePreviewLight() {
    OpenCodeTheme(darkTheme = false) { ActivityLinePreviewColumn() }
}

@Preview(showBackground = true, name = "Activity Line Dark")
@Composable
private fun OpenCodeActivityLinePreviewDark() {
    OpenCodeTheme(darkTheme = true) { ActivityLinePreviewColumn() }
}

@Composable
private fun ActivityLinePreviewColumn() {
    val now = System.currentTimeMillis()
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OpenCodeActivityLineStack {
            OpenCodeActivityLine(text = "Running ./gradlew test", state = OpenCodeActivityLineState.Running(now - 4_000), onTap = {})
            OpenCodeActivityLine(
                text = "Explore: checking other callers",
                state = OpenCodeActivityLineState.Running(now - 9_000),
                destination = OpenCodeActivityLineDestination.ChildSession,
                onTap = {},
            )
        }
        OpenCodeActivityLineStack {
            OpenCodeActivityLine(
                text = "Edited 2 files \u00B7 Ran 2 commands \u00B7 Used 1 agent \u00B7 Thought 3 times",
                state = OpenCodeActivityLineState.Finished(failedCount = 1),
                onTap = {},
            )
        }
    }
}
