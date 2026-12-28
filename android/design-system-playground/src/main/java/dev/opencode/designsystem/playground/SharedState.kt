package dev.opencode.designsystem.playground

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow

/**
 * One state for a page that is drawn twice. What the page keeps with `rememberSaveable { mutableStateOf(…) }` in one copy follows what
 * is done in the other, once the finger is up ([held]). What is kept with a saver of its own, such as how far something is
 * scrolled, only gives a copy that comes later its start.
 */
@Stable
internal class SharedState {
    private val sides = List(2) { Side() }

    /** Changes when a copy gets or loses something to keep. */
    private var version by mutableIntStateOf(0)
    private var pairs = emptyList<Pair>()
    private var paired = -1

    /** True while a finger is down, so that a drag moves only what it is on. */
    var held by mutableStateOf(false)

    fun registry(side: Int): SaveableStateRegistry = sides[side]

    /** Gives what has changed in one copy to the other. */
    fun settle() {
        if (!held) pairs().forEach { it.settle() }
    }

    @Composable
    fun Follow() =
        LaunchedEffect(this) {
            snapshotFlow { listOf(version, held) + pairs().flatMap { it.values() } }.collect { settle() }
        }

    private fun pairs(): List<Pair> {
        val now = version
        if (paired == now) return pairs
        val known = pairs.associateBy { it.first to it.second }
        val (first, second) = sides
        pairs =
            first.kept.flatMap { (key, states) ->
                states.zip(second.kept[key].orEmpty()).mapNotNull { (one, other) ->
                    val a = one.live() ?: return@mapNotNull null
                    val b = other.live() ?: return@mapNotNull null
                    known[a to b] ?: Pair(a, b)
                }
            }
        paired = now
        return pairs
    }

    /** The state object itself. One with a saver gives a new object with every question. */
    @Suppress("UNCHECKED_CAST")
    private fun (() -> Any?).live(): MutableState<Any?>? = (this() as? MutableState<Any?>)?.takeIf { it === this() }

    private class Pair(
        val first: MutableState<Any?>,
        val second: MutableState<Any?>,
    ) {
        private var agreed = first.value

        fun values() = listOf(first.value, second.value)

        fun settle() {
            val changed = if (first.value != agreed) first.value else second.value
            if (first.value != changed) first.value = changed
            if (second.value != changed) second.value = changed
            agreed = changed
        }
    }

    private inner class Side : SaveableStateRegistry {
        /** In the order of the page, for each key. */
        val kept = mutableMapOf<String, MutableList<() -> Any?>>()

        /** How many states of a key have asked for their start and are not kept yet. */
        private val asked = mutableMapOf<String, Int>()

        override fun consumeRestored(key: String): Any? {
            val before = asked[key] ?: 0
            asked[key] = before + 1
            val other = sides.first { it !== this }
            return other.kept[key]
                ?.getOrNull(kept[key].orEmpty().size + before)
                ?.invoke()
                ?.copied()
        }

        override fun registerProvider(
            key: String,
            valueProvider: () -> Any?,
        ): SaveableStateRegistry.Entry {
            asked[key]?.let { if (it > 1) asked[key] = it - 1 else asked.remove(key) }
            kept.getOrPut(key) { mutableListOf() } += valueProvider
            version++
            return object : SaveableStateRegistry.Entry {
                override fun unregister() {
                    kept[key]?.removeAll { it === valueProvider }
                    version++
                }
            }
        }

        override fun canBeSaved(value: Any): Boolean = true

        override fun performSave(): Map<String, List<Any?>> = kept.mapValues { (_, states) -> states.map { it() } }
    }
}

/** A state object of the same kind with the same value, or the plain value. */
private fun Any.copied(): Any =
    when (this) {
        is MutableIntState -> mutableIntStateOf(intValue)
        is MutableFloatState -> mutableFloatStateOf(floatValue)
        is MutableState<*> -> mutableStateOf(value)
        else -> this
    }

/** A state whose value only a [saver] can keep. It is kept in the saved form, which the two copies of a page can share. */
@Composable
internal fun <T : Any, S : Any> rememberKept(
    saver: Saver<T, S>,
    first: () -> T,
): MutableState<T> {
    val kept = rememberSaveable { mutableStateOf(with(saver) { SaverScope { true }.save(first()) }) }
    return remember(kept, saver) {
        object : MutableState<T> {
            override var value: T
                get() = checkNotNull(kept.value?.let(saver::restore))
                set(value) {
                    kept.value = with(saver) { SaverScope { true }.save(value) }
                }

            override fun component1(): T = value

            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}
