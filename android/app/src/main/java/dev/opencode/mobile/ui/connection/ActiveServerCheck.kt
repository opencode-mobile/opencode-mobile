package dev.opencode.mobile.ui.connection

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons

private val ActiveServerCheckSize = 18.dp

/** Marks the active server in a list of servers. The row carries the selected state; the check stays silent. */
@Composable
internal fun ActiveServerCheck() {
    Icon(
        imageVector = OpenCodeIcons.Check,
        contentDescription = null,
        tint = openCodeColor("interactive"),
        modifier = Modifier.size(ActiveServerCheckSize),
    )
}
