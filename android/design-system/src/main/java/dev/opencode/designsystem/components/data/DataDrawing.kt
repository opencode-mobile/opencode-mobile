package dev.opencode.designsystem.components.data

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import dev.opencode.designsystem.spec.DSTypeRole
import java.text.NumberFormat

/** Digits of one width, so a number that changes does not move what is next to it. */
internal fun DSTypeRole.tabular(): DSTypeRole = DSTypeRole(text.copy(fontFeatureSettings = "tnum"), family, uppercase, isTitle)

/** [value] in the digits of the current locale. */
@Composable
internal fun localNumber(value: Int): String = NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0]).format(value)

/** [fraction], 0 to 1, as the current locale writes a percentage. */
@Composable
internal fun localPercent(fraction: Float): String = NumberFormat.getPercentInstance(LocalConfiguration.current.locales[0]).format(fraction)
