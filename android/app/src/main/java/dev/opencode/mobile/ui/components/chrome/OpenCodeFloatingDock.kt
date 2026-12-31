package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.draw.DSSurfaceHook
import dev.opencode.designsystem.draw.LocalDSSurfaceHook
import dev.opencode.designsystem.spec.DSSurfaceLook

val OpenCodeFloatingDockCornerRadius = OpenCodeFloatingChromeCornerRadius

private val DockLook = DSSurfaceLook.own("opencode.dock")

/** The system's shadow, and the dock takes the touches on it: none reaches the list under it. */
private val DockGround =
    DSSurfaceHook(
        shadow = 4.dp,
        inside = Modifier.semantics { isTraversalGroup = true }.pointerInput(Unit) {},
    )

/** A raised ground that floats at the foot of a list, for any content. The Design System library's Surface draws it. */
@Composable
fun OpenCodeFloatingDock(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalDSSurfaceHook provides DockGround) {
        DSSurface(
            modifier =
                modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 4.dp),
            level = DSSurfaceLevel.raised,
            look = DockLook,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}
