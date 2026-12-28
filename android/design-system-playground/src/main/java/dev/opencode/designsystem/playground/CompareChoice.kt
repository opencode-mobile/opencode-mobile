package dev.opencode.designsystem.playground

import androidx.compose.runtime.saveable.listSaver

/**
 * The two styles of a comparison, by id, and which one is drawn where there is room for one. [current] is the playground's own style as this
 * choice last saw it.
 */
internal data class CompareChoice(
    val a: String,
    val b: String,
    val showsB: Boolean = false,
    val current: String = a,
) {
    val shown: String get() = if (showsB) b else a

    /** Picks A. Taking the style B has swaps the two. */
    fun pickA(id: String): CompareChoice = if (id == b) copy(a = b, b = a) else copy(a = id)

    /** Picks B. Taking the style A has swaps the two. */
    fun pickB(id: String): CompareChoice = if (id == a) copy(a = b, b = a) else copy(b = id)

    /** Goes [by] styles on from A, or from B when [ofB], round the end of [styles] and past the one that the other has. */
    fun step(
        ofB: Boolean,
        by: Int,
        styles: List<String>,
    ): CompareChoice {
        val left = styles - if (ofB) a else b
        val next = left[(left.indexOf(if (ofB) b else a) + by).mod(left.size)]
        return if (ofB) copy(b = next) else copy(a = next)
    }

    /** When the playground's style has changed to [id], that one becomes A and is the one drawn. */
    fun following(id: String): CompareChoice = if (id == current) this else pickA(id).copy(showsB = false, current = id)

    companion object {
        /** A is the [current] style and B the next one in the list of [styles]. */
        fun start(
            current: String,
            styles: List<String>,
        ): CompareChoice = CompareChoice(current, styles[(styles.indexOf(current) + 1) % styles.size])

        val Saver =
            listSaver<CompareChoice, Any>({ listOf(it.a, it.b, it.showsB, it.current) }) {
                CompareChoice(it[0] as String, it[1] as String, it[2] as Boolean, it[3] as String)
            }
    }
}
