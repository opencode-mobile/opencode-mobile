package dev.opencode.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** How large text is drawn, which the app says to [DSTheme]: "Text size" in the spec's README. */
@Immutable
sealed interface DSTextSize {
    /** As the density says in which the host stands: that of the phone, or one that the app provides for a part of a screen. */
    data object System : DSTextSize

    /** Every size, line height and tracking times [scale], whatever the person's setting is. */
    data class Given(
        val scale: Float,
    ) : DSTextSize {
        init {
            require(scale > 0f && scale.isFinite()) { "A text size is a number above 0: $scale" }
        }
    }
}

/** A density with a text size of the app's, which remembers the one [outside] every host with such a size. */
private class GivenDensity(
    val outside: Density,
    val scale: Float,
) : Density by Density(outside.density, scale) {
    override fun equals(other: Any?): Boolean = other is GivenDensity && other.scale == scale && other.outside == outside

    override fun hashCode(): Int = outside.hashCode() * 31 + scale.hashCode()
}

/** The innermost size counts, and two of them are not multiplied. Null leaves what is here. */
internal fun Density.with(textSize: DSTextSize?): Density {
    val outside = (this as? GivenDensity)?.outside ?: this
    return when (textSize) {
        null -> this
        DSTextSize.System -> outside
        is DSTextSize.Given -> GivenDensity(outside, textSize.scale)
    }
}

@Composable
internal fun ProvideTextSize(
    textSize: DSTextSize?,
    content: @Composable () -> Unit,
) {
    if (textSize == null) return content()
    val here = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides remember(here, textSize) { here.with(textSize) }, content = content)
}

/** A window starts with the phone's own text size. What opens over a page has that of the place that opened it: [density], read there. */
@Composable
internal fun KeepTextSize(
    density: Density,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalDensity provides density, content = content)
