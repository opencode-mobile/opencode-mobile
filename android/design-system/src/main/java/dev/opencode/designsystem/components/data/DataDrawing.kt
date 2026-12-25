package dev.opencode.designsystem.components.data

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.spec.DSTypeRole
import java.text.NumberFormat

/** Digits of one width, so a number that changes does not move what is next to it. */
internal fun DSTypeRole.tabular(): DSTypeRole = DSTypeRole(text.copy(fontFeatureSettings = "tnum"), family, uppercase)

/** The height of one line, which grows with the system text size. */
@Composable
internal fun DSTypeRole.lineHeight(): Dp = with(LocalDensity.current) { text.lineHeight.toDp() }

/** [value] in the digits of the current locale. */
@Composable
internal fun localNumber(value: Int): String = NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0]).format(value)

/** [fraction], 0 to 1, as the current locale writes a percentage. */
@Composable
internal fun localPercent(fraction: Float): String =
    NumberFormat.getPercentInstance(LocalConfiguration.current.locales[0]).format(fraction)
