package dev.opencode.designsystem.playground

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

/**
 * The parts of one of two pages side by side, in the order of the page. Each takes the room of the larger of the two at its place in
 * the [other] page as well, so that the same part starts at the same height in both.
 */
internal class Twins {
    lateinit var other: Twins
    private val parts = mutableStateListOf<Part>()

    fun add(): Part = Part().also { parts += it }

    fun remove(part: Part) {
        parts -= part
    }

    private fun twinOf(part: Part): Part? = other.parts.getOrNull(parts.indexOf(part))

    /** One part, as large as its own content is. */
    inner class Part {
        private val width = mutableIntStateOf(0)
        private val height = mutableIntStateOf(0)

        val sizes: LayoutModifier = Sizes()

        private val twinWidth: Int get() = twinOf(this)?.width?.intValue ?: 0
        private val twinHeight: Int get() = twinOf(this)?.height?.intValue ?: 0

        private inner class Sizes : LayoutModifier {
            override fun MeasureScope.measure(
                measurable: Measurable,
                constraints: Constraints,
            ): MeasureResult {
                val content = measurable.measure(constraints)
                width.intValue = content.width
                height.intValue = content.height
                return layout(
                    constraints.constrainWidth(maxOf(content.width, twinWidth)),
                    constraints.constrainHeight(maxOf(content.height, twinHeight)),
                ) { content.placeRelative(0, 0) }
            }

            override fun IntrinsicMeasureScope.minIntrinsicWidth(
                measurable: IntrinsicMeasurable,
                height: Int,
            ) = measurable.minIntrinsicWidth(height)

            override fun IntrinsicMeasureScope.maxIntrinsicWidth(
                measurable: IntrinsicMeasurable,
                height: Int,
            ) = maxOf(measurable.maxIntrinsicWidth(height), twinWidth)

            override fun IntrinsicMeasureScope.minIntrinsicHeight(
                measurable: IntrinsicMeasurable,
                width: Int,
            ) = maxOf(measurable.minIntrinsicHeight(width), twinHeight)

            override fun IntrinsicMeasureScope.maxIntrinsicHeight(
                measurable: IntrinsicMeasurable,
                width: Int,
            ) = maxOf(measurable.maxIntrinsicHeight(width), twinHeight)
        }
    }

    companion object {
        fun pair(): List<Twins> {
            val (first, second) = List(2) { Twins() }
            first.other = second
            second.other = first
            return listOf(first, second)
        }
    }
}

/** The parts of the page this is in, where it has another one beside it. */
internal val LocalTwins = staticCompositionLocalOf<Twins?> { null }
