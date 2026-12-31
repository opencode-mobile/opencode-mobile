package dev.opencode.designsystem.spec

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlinx.serialization.Serializable
import kotlin.math.PI

/**
 * One entry of a style's `moves`: a time [ms] on a [curve], or a [spring], which is how many milliseconds one swing takes without
 * [damping]. `ms: 0` is at once. [after] is how long it waits.
 */
@Serializable
internal data class DSMove(
    val ms: Int? = null,
    val curve: String? = null,
    val spring: Int? = null,
    val damping: Float = 1f,
    val after: Int = 0,
) {
    init {
        require((ms == null) != (spring == null)) { "A movement has either `ms` or `spring`" }
        require(ms == null || ms == 0 || curve in CURVES) { "`$curve` is no curve of a movement" }
    }

    /** [visible] is the step a spring may leave out at its end. */
    fun <T> spec(visible: T? = null): FiniteAnimationSpec<T> =
        when {
            spring != null -> spring(damping, stiffness(spring), visible)
            ms == 0 -> snap(after)
            else -> tween(checkNotNull(ms), after, CURVES.getValue(checkNotNull(curve)))
        }

    companion object {
        private val CURVES: Map<String, Easing> =
            mapOf(
                "out" to CubicBezierEasing(0f, 0f, 0.58f, 1f),
                "inOut" to CubicBezierEasing(0.42f, 0f, 0.58f, 1f),
                "standard" to FastOutSlowInEasing,
                "accelerate" to FastOutLinearInEasing,
            )

        fun stiffness(millis: Int): Float = (2 * PI / (millis / 1000.0)).let { it * it }.toFloat()
    }
}
