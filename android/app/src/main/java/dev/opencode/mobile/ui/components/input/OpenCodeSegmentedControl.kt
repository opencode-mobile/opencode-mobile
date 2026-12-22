package dev.opencode.mobile.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor

private val SegmentedControlHeight = 36.dp
private val SegmentedControlInset = 3.dp
private val SegmentedControlCornerRadius = 10.dp
private val SegmentedControlTrackShape = RoundedCornerShape(SegmentedControlCornerRadius)
private val SegmentedControlThumbShape = RoundedCornerShape(SegmentedControlCornerRadius - SegmentedControlInset)
private val SegmentedControlThumbElevation = 1.dp
private const val SEGMENTED_CONTROL_DISABLED_ALPHA = 0.5f
private const val SEGMENTED_CONTROL_MOVE_MILLIS = 180

/** One choice in an [OpenCodeSegmentedControl]; [testTag] tags its segment for UI tests. */
data class OpenCodeSegmentedControlOption<ID>(
    val id: ID,
    val title: String,
    val testTag: String? = null,
    val count: Int? = null,
    val unseen: Boolean = false,
)

/**
 * A short, exclusive choice drawn as equal-width segments in one track, such as the Appearance
 * mode or a server's notification level. The selected segment is raised and slides to a new
 * choice. Each segment is a selectable button; tapping the selected one does nothing.
 */
@Composable
fun <ID> OpenCodeSegmentedControl(
    options: List<OpenCodeSegmentedControlOption<ID>>,
    selection: ID,
    onSelect: (ID) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    val selectedIndex = options.indexOfFirst { it.id == selection }
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .height(SegmentedControlHeight)
                .alpha(if (enabled) 1f else SEGMENTED_CONTROL_DISABLED_ALPHA)
                .clip(SegmentedControlTrackShape)
                .background(openCodeColor("text-strong").copy(alpha = 0.08f))
                .padding(SegmentedControlInset),
    ) {
        val segmentWidth = maxWidth / options.size
        if (selectedIndex >= 0) {
            SegmentedControlThumb(
                offset = segmentWidth * selectedIndex,
                width = segmentWidth,
            )
        }
        Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
            options.forEachIndexed { index, option ->
                SegmentedControlSegment(
                    option = option,
                    selected = index == selectedIndex,
                    enabled = enabled,
                    onSelect = onSelect,
                    modifier = Modifier.width(segmentWidth),
                )
            }
        }
    }
}

@Composable
private fun SegmentedControlThumb(
    offset: Dp,
    width: Dp,
) {
    // Starts at the first target, so the thumb only slides when the selection changes.
    val animatedOffset by animateDpAsState(
        targetValue = offset,
        animationSpec = tween(SEGMENTED_CONTROL_MOVE_MILLIS, easing = FastOutSlowInEasing),
        label = "segmentedControlThumb",
    )
    Box(
        modifier =
            Modifier
                .offset { IntOffset(animatedOffset.roundToPx(), 0) }
                .width(width)
                .fillMaxHeight()
                .shadow(
                    elevation = SegmentedControlThumbElevation,
                    shape = SegmentedControlThumbShape,
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.08f),
                ).background(openCodeColor("background-base"), SegmentedControlThumbShape),
    )
}

@Composable
private fun <ID> SegmentedControlSegment(
    option: OpenCodeSegmentedControlOption<ID>,
    selected: Boolean,
    enabled: Boolean,
    onSelect: (ID) -> Unit,
    modifier: Modifier,
) {
    val unseen = if (option.unseen) stringResource(R.string.component_filter_tabs_unseen) else null
    val label =
        if (option.count != null || option.unseen) {
            val description = listOfNotNull(option.title, option.count?.toString(), unseen).joinToString(", ")
            Modifier.clearAndSetSemantics { contentDescription = description }
        } else {
            Modifier
        }
    Row(
        modifier =
            modifier
                .fillMaxHeight()
                .clip(SegmentedControlThumbShape)
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = { if (!selected) onSelect(option.id) },
                ).openCodeFocusRing(SegmentedControlThumbShape, enabled)
                .then(option.testTag?.let { Modifier.testTag(it) } ?: Modifier)
                .then(label)
                .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.labelLarge
        BasicText(
            text = option.title,
            modifier = Modifier.weight(1f, fill = false),
            style =
                style.copy(
                    color = if (selected) openCodeColor("text-strong") else openCodeColor("text-base"),
                    textAlign = TextAlign.Center,
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Shrink a long label to 80% before it truncates, as on iOS.
            autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.8f, maxFontSize = style.fontSize),
        )
        option.count?.let {
            BasicText(
                text = it.toString(),
                style = style.copy(color = openCodeColor("text-weak"), fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
        if (option.unseen) {
            Box(Modifier.size(6.dp).background(openCodeColor("interactive"), CircleShape))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeSegmentedControlPreview() {
    OpenCodeTheme(darkTheme = true) {
        Box(Modifier.background(openCodeColor("background-base")).padding(16.dp)) {
            OpenCodeSegmentedControl(
                options =
                    listOf(
                        OpenCodeSegmentedControlOption("off", "Off"),
                        OpenCodeSegmentedControlOption("needs", "Needs me"),
                        OpenCodeSegmentedControlOption("all", "Everything"),
                    ),
                selection = "all",
                onSelect = {},
            )
        }
    }
}
