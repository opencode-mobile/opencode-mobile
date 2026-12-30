package dev.opencode.designsystem.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * What a person feels when they change a value: the table in "Press, hover and haptics" of the spec's README. Ask for one where the
 * person's change is handed on, never where the app's comes in.
 */
@Stable
internal class DSHaptics(
    private val system: HapticFeedback,
) {
    /** Something is now [on] or off. */
    fun turned(on: Boolean) = system.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    /** Another one of a set is chosen, or a value went on by a step. */
    fun ticked() = system.performHapticFeedback(HapticFeedbackType.SegmentTick)

    /** A value passes a step, of which many can follow each other. */
    fun passed() = system.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)

    fun rejected() = system.performHapticFeedback(HapticFeedbackType.Reject)
}

@Composable
internal fun rememberDSHaptics(): DSHaptics {
    val system = LocalHapticFeedback.current
    return remember(system) { DSHaptics(system) }
}

/** Rejects as [wrong] turns true, and not for what is wrong from the start. */
@Composable
internal fun RejectsWhen(wrong: Boolean) {
    val haptics = rememberDSHaptics()
    var before by remember { mutableStateOf(wrong) }
    LaunchedEffect(wrong) {
        if (wrong && !before) haptics.rejected()
        before = wrong
    }
}
