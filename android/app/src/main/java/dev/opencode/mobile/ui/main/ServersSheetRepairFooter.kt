package dev.opencode.mobile.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.sessionchat.SessionConnectionStatus

/** The active server rejected the saved sign-in; the Servers sheet offers Re-pair. */
internal fun activeServerSignInFailed(
    active: ConnectionProfile?,
    liveConnectionStatus: SessionConnectionStatus,
): Boolean = active != null && liveConnectionStatus == SessionConnectionStatus.AuthFailed

/** Under the active server when its sign-in failed: Re-pair opens setup for that server. */
@Composable
internal fun ServersSheetRepairFooter(onRepairClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_servers_sheet_sign_in_failed_hint),
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-base"),
            modifier = Modifier.weight(1f),
        )
        OpenCodeButton(
            variant = OpenCodeButtonVariant.CompactText(stringResource(R.string.home_servers_sheet_repair)),
            onClick = onRepairClick,
            modifier = Modifier.testTag("homeServersRepair"),
        )
    }
}
