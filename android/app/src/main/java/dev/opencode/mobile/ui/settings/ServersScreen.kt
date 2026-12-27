package dev.opencode.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileIdentity
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.badgeDecorator
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.connection.ActiveServerCheck
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.serverhealth.ServerHealthQuickView
import dev.opencode.mobile.ui.serverhealth.ServerHealthQuickViewFooter

/** The Edit button's empty margin around its icon; stepping out by it lines the icon up with the row's edge. */
private val EditIconMargin = 10.dp

/**
 * Every saved server in one list, the active one checked with its health under it. A tap makes a
 * server active; the pencil opens Edit.
 */
@Composable
fun ServersScreen(
    uiState: ServersUiState,
    onNavigateBack: () -> Unit,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
    onAddServer: () -> Unit,
    onSelectProfile: (ConnectionProfile) -> Unit,
    onEditProfile: (ConnectionProfile) -> Unit,
    modifier: Modifier = Modifier,
    onOpenHealth: (String) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize()) {
        OpenCodeTopBar(
            title = stringResource(R.string.servers_title),
            leading = openCodeDetailLeading(detailControl, onNavigateBack),
            showDivider = true,
        )
        OpenCodeReadableColumn(modifier = Modifier.weight(1f)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp, bottom = 24.dp),
            ) {
                uiState.profiles.forEach { profile ->
                    val isActive = profile.id == uiState.activeId
                    ServerRow(
                        profile = profile,
                        isActive = isActive,
                        health = uiState.healthQuickView.takeIf { isActive },
                        onSelect = { onSelectProfile(profile) },
                        onEdit = { onEditProfile(profile) },
                        onOpenHealth = { onOpenHealth(profile.id) },
                    )
                }
                if (uiState.profiles.isNotEmpty()) {
                    HorizontalDivider(
                        color = openCodeColor("border-weaker-base"),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                OpenCodeListItem(
                    title = stringResource(R.string.servers_add),
                    startDecorator = StartDecorator.IconCircle(OpenCodeIcons.Add, contentDescription = null),
                    onClick = onAddServer,
                )
            }
        }
    }
}

@Composable
private fun ServerRow(
    profile: ConnectionProfile,
    isActive: Boolean,
    health: ServerHealthQuickView?,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onOpenHealth: () -> Unit,
) {
    OpenCodeListItem(
        title = profile.displayName,
        subtitle = ConnectionProfileIdentity.hostLabel(profile.baseUrl),
        subtitleReadsLeftToRight = true,
        subtitleOverflow = TextOverflow.MiddleEllipsis,
        selected = isActive,
        choiceSelected = isActive,
        startDecorator = badgeDecorator(BadgeSubject.server(profile.id, profile.displayName)),
        onClick = onSelect.takeUnless { isActive },
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.offset(x = EditIconMargin),
            ) {
                if (isActive) ActiveServerCheck()
                OpenCodeButton(
                    variant =
                        OpenCodeButtonVariant.IconCircle(
                            OpenCodeIcons.Edit,
                            stringResource(R.string.servers_edit_profile, profile.displayName),
                        ),
                    contrast = OpenCodeButtonContrast.Text,
                    onClick = onEdit,
                )
            }
        },
        footer = health?.let { { ServerHealthQuickViewFooter(it, onClick = onOpenHealth) } },
    )
}
