package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What a person did on one sample screen, by name. It lives outside the components, so it survives a new style, even where
 * that style builds a component from different parts. [reset] puts the screen back in its first state.
 */
@Stable
internal class SampleState {
    private val values = mutableMapOf<String, MutableState<*>>()

    /** Goes up with every reset. The screen is keyed by it, so what its components remember by themselves goes too. */
    var round by mutableIntStateOf(0)
        private set

    /** What covers the screen in windows of their own, the newest last. */
    val covers = mutableStateListOf<Any>()

    /** The value called [name], which is [first] until something changes it. Names are unique on a screen. */
    fun <T> value(
        name: String,
        first: () -> T,
    ): MutableState<T> {
        @Suppress("UNCHECKED_CAST")
        return values.getOrPut(name) { mutableStateOf(first()) } as MutableState<T>
    }

    fun reset() {
        values.clear()
        covers.clear()
        round++
    }
}

internal val LocalSampleState = staticCompositionLocalOf<SampleState> { error("Only on a sample screen") }

/** State of a sample screen: use it where another screen would use `remember { mutableStateOf(first) }`. */
@Composable
internal fun <T> sample(
    name: String,
    first: () -> T,
): MutableState<T> = LocalSampleState.current.value(name, first)

/** Tells the playground that [overlay] covers the screen, so its own controls stay within reach over it. */
@Composable
internal fun Covers(overlay: Any?) {
    val state = LocalSampleState.current
    // A screen can have several of these. One that is closed says nothing about the others.
    DisposableEffect(state, overlay) {
        overlay?.let(state.covers::add)
        onDispose { overlay?.let(state.covers::remove) }
    }
}
