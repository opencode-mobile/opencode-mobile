package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSBottomFadeStrength

/** Distance the fade extends above the dock card top. */
val OpenCodeBottomFadeOverhang = 16.dp

/** The Design System library draws it: a veil that never hides the list, since the dock lies over it. */
@Composable
fun OpenCodeBottomFade(
    height: Dp,
    modifier: Modifier = Modifier,
) = DSBottomFade(modifier, height = height.coerceAtLeast(0.dp), strength = DSBottomFadeStrength.part)
