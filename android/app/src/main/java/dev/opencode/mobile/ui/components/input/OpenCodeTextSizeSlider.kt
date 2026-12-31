package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.inputs.DSSlider
import dev.opencode.designsystem.components.inputs.DSSliderKind
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import kotlin.math.roundToInt

private val TextSizeCardShape = RoundedCornerShape(OpenCodeRadius.medium)
private val TextSizeCardPaddingHorizontal = 16.dp
private val TextSizeCardPaddingTop = 12.dp
private val TextSizeCardPaddingBottom = 4.dp
private val TextSizeSliderSpacing = 12.dp

/** As high as a finger needs on Android; the library's own is 44. */
private val StepSliderHeight = 48.dp

/** What a screen reader frames, as with Material's slider: as high as the thumb, and wider than the slider at each side. */
private val SpokenHeight = 22.dp
private val SpokenPastEdge = 10.dp

/**
 * A card that picks one of [stepNames] as a text size (#1044): a title, the current step's
 * name on the right, and a stepped slider between a small and a large "A", with a tick at each
 * step and [defaultIndex] marked.
 */
@Composable
fun OpenCodeTextSizeSlider(
    title: String,
    stepNames: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    defaultIndex: Int = stepNames.size / 2,
    /** What the slider sizes, for screen readers, such as "Home list text size". */
    accessibilityLabel: String = title,
    enabled: Boolean = true,
) {
    require(stepNames.size >= 2) { "Text Size Slider needs at least two steps" }
    val index = selectedIndex.coerceIn(0, stepNames.lastIndex)
    val textStrong = openCodeColor("text-strong")
    val textWeak = openCodeColor("text-weak")

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(openCodeColor("surface-base"), TextSizeCardShape)
                .border(1.dp, openCodeColor("border-weaker-base"), TextSizeCardShape)
                .padding(
                    start = TextSizeCardPaddingHorizontal,
                    end = TextSizeCardPaddingHorizontal,
                    top = TextSizeCardPaddingTop,
                    bottom = TextSizeCardPaddingBottom,
                ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = textStrong,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stepNames[index],
                style = MaterialTheme.typography.bodyMedium,
                color = textWeak,
            )
        }
        OpenCodeStepSlider(
            stepNames = stepNames,
            selectedIndex = index,
            onSelectedIndexChange = onSelectedIndexChange,
            defaultIndex = defaultIndex,
            accessibilityLabel = accessibilityLabel,
            enabled = enabled,
        )
    }
}

/**
 * The stepped slider of a text size (#1044): a small and a large "A" around a track with a tick
 * at each of [stepNames] and [defaultIndex] marked. [OpenCodeTextSizeSlider] puts it in a card
 * under its title; a feature can lay it out its own way, as the View options sheets do (#1250).
 * Screen readers hear [accessibilityLabel] and the selected step's name. The Design System library draws the slider.
 */
@Composable
fun OpenCodeStepSlider(
    stepNames: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    defaultIndex: Int = stepNames.size / 2,
    enabled: Boolean = true,
) {
    require(stepNames.size >= 2) { "Step Slider needs at least two steps" }
    val lastIndex = stepNames.lastIndex
    val index = selectedIndex.coerceIn(0, lastIndex)
    val textBase = openCodeColor("text-base")
    // Keyed so a translation can use a letter of its own script.
    val sampleLetter = stringResource(R.string.component_text_size_slider_sample_letter)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TextSizeSliderSpacing),
    ) {
        Text(
            text = sampleLetter,
            style = MaterialTheme.typography.labelSmall,
            color = textBase,
            modifier = Modifier.clearAndSetSemantics {},
        )
        // The app's slider shows no focus ring.
        OpenCodeLibraryPress(ring = { _, _ -> Modifier }) {
            DSSlider(
                value = index.toFloat(),
                onValueChange = { value ->
                    val next = value.roundToInt().coerceIn(0, lastIndex)
                    if (next != index) onSelectedIndexChange(next)
                },
                accessibilityLabel = accessibilityLabel,
                modifier =
                    Modifier
                        .weight(1f)
                        .height(StepSliderHeight)
                        .spokenAsMaterials()
                        .moreSliderKeys(enabled, index, lastIndex, onSelectedIndexChange),
                range = 0f..lastIndex.toFloat(),
                kind = DSSliderKind.stepped,
                steps = stepNames.size,
                enabled = enabled,
                stepLabels = stepNames,
                defaultStep = defaultIndex,
                systemTouch = true,
            )
        }
        Text(
            text = sampleLetter,
            style = MaterialTheme.typography.titleLarge,
            color = textBase,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * Gives a screen reader the frame of Material's slider and changes nothing else: the slider is measured, drawn and touched as without
 * it. The outermost modifier that merges semantics is the one whose bounds are spoken.
 */
private fun Modifier.spokenAsMaterials(): Modifier =
    layout { measurable, constraints ->
        val past = SpokenPastEdge.roundToPx()
        val spoken = SpokenHeight.roundToPx()
        val whole = StepSliderHeight.roundToPx()
        val frame = measurable.measure(constraints.offset(horizontal = past * 2).copy(minHeight = spoken, maxHeight = spoken))
        layout(frame.width - past * 2, whole) { frame.place(-past, spokenTop(whole, spoken)) }
    }.semantics(mergeDescendants = true) {}
        .layout { measurable, constraints ->
            val past = SpokenPastEdge.roundToPx()
            val spoken = SpokenHeight.roundToPx()
            val whole = StepSliderHeight.roundToPx()
            val slider = measurable.measure(constraints.offset(horizontal = -past * 2).copy(minHeight = whole, maxHeight = whole))
            layout(slider.width + past * 2, spoken) { slider.place(past, -spokenTop(whole, spoken)) }
        }

private fun spokenTop(
    whole: Int,
    spoken: Int,
): Int = ((whole - spoken) / 2f).roundToInt()

/** The page keys and those of the number pad, which the library's slider leaves out: it has the arrows, Home and End. */
@Composable
private fun Modifier.moreSliderKeys(
    enabled: Boolean,
    index: Int,
    lastIndex: Int,
    onSelect: (Int) -> Unit,
): Modifier {
    val toTheRight = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val page = (lastIndex / 10).coerceIn(1, 10)
    return onKeyEvent { event ->
        if (!enabled) return@onKeyEvent false
        val target =
            when (event.key) {
                Key.NumPadDirectionRight -> index + toTheRight
                Key.NumPadDirectionLeft -> index - toTheRight
                Key.PageUp, Key.NumPadPageUp -> index + page
                Key.PageDown, Key.NumPadPageDown -> index - page
                Key.NumPadMoveHome -> 0
                Key.NumPadMoveEnd -> lastIndex
                else -> return@onKeyEvent false
            }.coerceIn(0, lastIndex)
        if (event.type == KeyEventType.KeyDown && target != index) onSelect(target)
        true
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeTextSizeSliderPreview() {
    OpenCodeTheme(darkTheme = false) {
        var index by remember { mutableIntStateOf(2) }
        OpenCodeTextSizeSlider(
            title = "Size",
            stepNames = listOf("Extra small", "Small", "Default", "Large", "Extra large"),
            selectedIndex = index,
            onSelectedIndexChange = { index = it },
            modifier = Modifier.padding(16.dp),
        )
    }
}
