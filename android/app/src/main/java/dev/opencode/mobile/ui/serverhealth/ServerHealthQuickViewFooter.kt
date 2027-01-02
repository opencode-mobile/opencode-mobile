package dev.opencode.mobile.ui.serverhealth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.serverhealth.ServerHealthConnectionState
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodePulsingDot
import dev.opencode.mobile.ui.components.foreground
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve

/**
 * The active server's health under its row on the Servers page, such as
 * "Live · 236 ms · 28 reconnects in 24 h". Tapping it opens Server Health.
 */
@Composable
fun ServerHealthQuickViewFooter(
    quickView: ServerHealthQuickView,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusColor = quickView.state.statusTone().foreground()
    val status = stringResource(ServerHealthFormat.statusLabel(quickView.state))
    val details = listOfNotNull(quickView.currentPingMs?.let(ServerHealthFormat::milliseconds), quickView.reconnectsLabel?.resolve())
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                // Keeps the press highlight inside the row's selection highlight.
                .padding(start = 8.dp, end = 8.dp, bottom = 2.dp)
                .clip(RoundedCornerShape(OpenCodeRadius.medium))
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.server_health_open_details),
                    onClick = onClick,
                ).heightIn(min = 40.dp)
                // In line with the row's title, after its badge.
                .padding(start = 52.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OpenCodePulsingDot(color = statusColor, animated = quickView.state == ServerHealthConnectionState.Live)
        Text(
            text =
                buildAnnotatedString {
                    withStyle(SpanStyle(color = statusColor, fontWeight = FontWeight.SemiBold)) { append(status) }
                    details.forEach { append(" · $it") }
                },
            style = MaterialTheme.typography.labelMedium,
            color = openCodeColor("text-base"),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = OpenCodeIcons.ChevronRight,
            contentDescription = null,
            tint = openCodeColor("text-base"),
            modifier = Modifier.size(18.dp),
        )
    }
}
