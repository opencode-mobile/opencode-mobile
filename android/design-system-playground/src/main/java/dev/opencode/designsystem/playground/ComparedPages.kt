package dev.opencode.designsystem.playground

import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaveableStateRegistry

/** What a person did on a page: the values its `rememberSaveable`s hold. A page opened with it is a copy with its own state. */
internal class PageEdits private constructor(
    private val values: Map<String, List<Any?>>,
) {
    /** Whether nothing differs but how far something scrolled, the only plain numbers among the values. */
    fun sameAs(other: PageEdits): Boolean = done() == other.done()

    private fun done() = values.mapValues { (_, list) -> list.filter { it !is Int } }.filterValues { it.isNotEmpty() }

    fun registry(): SaveableStateRegistry = SaveableStateRegistry(values.mapValues { (_, list) -> list.map(::opened) }) { true }

    /** The value of a state object, and which kind of object it was. */
    private data class Held(
        val kind: Kind,
        val value: Any?,
    )

    private enum class Kind { Whole, Fraction, Any }

    companion object {
        fun of(registry: SaveableStateRegistry) = PageEdits(registry.performSave().mapValues { (_, list) -> list.map(::closed) })

        private fun closed(value: Any?): Any? =
            when (value) {
                is MutableIntState -> Held(Kind.Whole, value.intValue)
                is MutableFloatState -> Held(Kind.Fraction, value.floatValue)
                is MutableState<*> -> Held(Kind.Any, value.value)
                else -> value
            }

        private fun opened(value: Any?): Any? =
            when ((value as? Held)?.kind) {
                Kind.Whole -> mutableIntStateOf(value.value as Int)
                Kind.Fraction -> mutableFloatStateOf(value.value as Float)
                Kind.Any -> mutableStateOf(value.value)
                null -> value
            }
    }
}

/** One page of a comparison and the [registry] its state lives in. [content] is made once for each page. */
internal class ComparedPage<T>(
    edits: PageEdits?,
    val content: T,
) {
    val registry: SaveableStateRegistry = edits?.registry() ?: SaveableStateRegistry(null) { true }

    fun edits(): PageEdits = PageEdits.of(registry)
}

/**
 * The pages of a comparison: in a wide window a column for each style, in a narrow one a single page that styles take turns
 * on. That one starts as a copy of the column of the style it shows. Back in columns, the style shown last gets the copy if
 * anything was done on it, and every other column is as it was left.
 */
internal class ComparedPages<T>(
    private val content: () -> T,
) {
    private var columns = emptyMap<String, ComparedPage<T>>()
    private var left = emptyMap<String, PageEdits>()
    private var single: ComparedPage<T>? = null
    private var began: PageEdits? = null

    fun one(shown: String): ComparedPage<T> {
        single?.let { return it }
        // Still composed at this point, so the columns can say what was done on them.
        left = left + columns.mapValues { it.value.edits() }
        columns = emptyMap()
        began = left[shown]
        return ComparedPage(began, content()).also { single = it }
    }

    fun all(
        styles: List<String>,
        shown: String,
    ): Map<String, ComparedPage<T>> {
        if (columns.isEmpty()) {
            single?.edits()?.let { now -> if (began?.sameAs(now) != true) left = left + (shown to now) }
            single = null
            columns = styles.associateWith { ComparedPage(left[it], content()) }
        }
        return columns
    }
}
