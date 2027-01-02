package dev.opencode.designsystem.components.actions

import kotlin.math.ceil
import kotlin.math.floor

/**
 * One action of an Action Row, in dp: what has a fixed width, its label on one line included, and the second half of a Split Button
 * that can get narrower, or 0. All but that half is never narrower than [least], so that a short label in the first half can be touched.
 */
internal data class ActionWidths(
    val fixed: Double,
    val menu: Double = 0.0,
    val least: Double = 0.0,
) {
    /** All but the second half, with this [side] room. */
    fun before(side: Double): Double = maxOf(least, fixed + 2 * side)
}

/** How wide an action is drawn, and the side room and the second half that go with that width. */
internal data class ActionLook(
    val width: Double,
    val side: Double,
    val menu: Double,
)

/** What an Action Row goes by, in dp. [tightens] and [shares] are its `fit` and `overflow`. */
internal data class ActionRowRule(
    val gap: Double,
    val padX: Double,
    val padStep: Double,
    val padLeast: Double,
    val menuLeast: Double,
    val tightens: Boolean,
    val shares: Boolean,
) {
    /** The side rooms to try, from the button's own down. A step that is not smaller than the one before is none. */
    private val sides =
        if (!tightens) {
            listOf(padX)
        } else {
            listOf(padStep, padLeast).fold(listOf(padX)) { found, step -> if (step < found.last()) found + step else found }
        }

    private val leastSide = sides.last()

    /**
     * The lines of [actions] in a row [room] wide. On one line while that fits at any step, then the last on a line of its own under the
     * others, then a line each. `samples/actionRow.json` has the cases every platform is tested against.
     */
    fun lines(
        room: Double,
        actions: List<ActionWidths>,
    ): List<List<ActionLook>> {
        if (actions.isEmpty()) return emptyList()
        val wide = wholeRoom(room)
        fitting(actions, wide)?.let { widths -> return listOf(actions.zip(widths, ::look)) }
        val before = actions.dropLast(1)
        val needs = if (shares && before.size > 1) fitting(before, wide) else null
        if (needs == null) return actions.map { listOf(look(it, wide)) }
        return listOf(before.zip(shared(needs, wide - gap * (before.size - 1)), ::look), listOf(look(actions.last(), wide)))
    }

    /** How wide each of [actions] is at the first step at which they fit on one line. */
    private fun fitting(
        actions: List<ActionWidths>,
        room: Double,
    ): List<Double>? {
        val narrows = actions.any { menuOf(it) < it.menu }
        val steps =
            sides.map { side -> actions.map { it.before(side) + it.menu } } +
                if (narrows) listOf(actions.map { it.before(leastSide) + menuOf(it) }) else emptyList()
        return steps.firstOrNull { it.sum() + gap * (it.size - 1) <= room }
    }

    /** Equal parts of [room]. One that [needs] more than its part takes that, and the others divide the rest. */
    private fun shared(
        needs: List<Double>,
        room: Double,
    ): List<Double> {
        var open = needs.indices.toList()
        while (true) {
            val part = (room - needs.filterIndexed { at, _ -> at !in open }.sum()) / open.size
            val fits = open.filter { needs[it] <= part + NOISE }
            if (fits.size == open.size || fits.isEmpty()) return needs.mapIndexed { at, need -> if (at in open) part else need }
            open = fits
        }
    }

    /** The side room gives way first, then the second half, so one width means one look. */
    private fun look(
        action: ActionWidths,
        width: Double,
    ): ActionLook {
        val menu = (width - action.before(leastSide)).coerceIn(menuOf(action), action.menu)
        return ActionLook(width, maxOf(leastSide, (width - action.fixed - menu) / 2), menu)
    }

    private fun menuOf(action: ActionWidths) = if (tightens) minOf(action.menu, menuLeast) else action.menu
}

/** A width that is needed, in whole units. A hundredth that comes from measuring is none. */
internal fun wholeWidth(width: Double): Double = ceil(width - MEASURED)

/** The room there is, in whole units. */
internal fun wholeRoom(room: Double): Double = if (room.isInfinite()) room else floor(room + MEASURED)

/**
 * The room a parent gives in [pixels], in dp. A parent that is whole units wide was rounded to a pixel, which can make it up to half a
 * pixel smaller; that half is given back, or 300 would count as 299.
 */
internal fun roomOf(
    pixels: Int,
    density: Float,
): Double = (pixels + 0.5) / density

private const val MEASURED = 0.05

private const val NOISE = 1e-6
