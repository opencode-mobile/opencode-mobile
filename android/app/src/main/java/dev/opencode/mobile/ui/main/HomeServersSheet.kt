package dev.opencode.mobile.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileIdentity
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeLayout
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.badgeDecorator
import dev.opencode.mobile.ui.connection.listStatus
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/** The inset a list row carries of its own. */
private val ListRowInset = 16.dp

/** Brings a row's content to the sheet's edge, in line with the title. */
private val ServersSheetRowInset = OpenCodeLayout.SheetContentHorizontalInset - ListRowInset

private val ServersSheetCheckSize = 18.dp

/**
 * Home's Servers sheet: every saved server in one list, the current one first and checked.
 * Add server and Manage stay pinned below, in reach however many servers are saved.
 * With [signInFailed] the current server's row says so and offers Re-pair.
 */
@Composable
internal fun HomeServersSheet(
    servers: HomeServersChrome,
    signInFailed: Boolean,
    onDismiss: () -> Unit,
    onSwitch: (ConnectionProfile) -> Unit,
    onAddClick: () -> Unit,
    onManageClick: () -> Unit,
    onRepairClick: () -> Unit,
) {
    OpenCodeBottomSheet(
        visible = servers.sheetVisible,
        title = stringResource(R.string.servers_title),
        onDismissRequest = onDismiss,
        pinnedBottom = { ServersSheetActions(onAddClick = onAddClick, onManageClick = onManageClick) },
    ) {
        servers.active?.let { active ->
            ServerRow(
                profile = active,
                isActive = true,
                signInFailed = signInFailed,
                onClick = onDismiss,
                onRepairClick = onRepairClick,
            )
        }
        servers.others.forEach { profile ->
            ServerRow(profile = profile, isActive = false, onClick = { onSwitch(profile) })
        }
    }
}

@Composable
private fun ServerRow(
    profile: ConnectionProfile,
    isActive: Boolean,
    onClick: () -> Unit,
    signInFailed: Boolean = false,
    onRepairClick: () -> Unit = {},
) {
    val failedStatus =
        if (signInFailed) {
            profile.listStatus(
                isActive = isActive,
                activeLabel = stringResource(R.string.servers_status_active),
                signInFailedLabel = stringResource(R.string.home_servers_sheet_sign_in_failed),
            )
        } else {
            null
        }
    OpenCodeListItem(
        title = profile.displayName,
        subtitle = ConnectionProfileIdentity.hostLabel(profile.baseUrl),
        subtitleReadsLeftToRight = true,
        subtitleOverflow = TextOverflow.MiddleEllipsis,
        status = failedStatus,
        startDecorator = badgeDecorator(BadgeSubject.server(profile.id, profile.displayName)),
        onClick = onClick,
        // The row carries the selected state; the check stays silent.
        choiceSelected = isActive,
        trailing = if (isActive) ({ ActiveServerCheck() }) else null,
        footer = if (signInFailed) ({ ServersSheetRepairFooter(onRepairClick = onRepairClick) }) else null,
        modifier = Modifier.padding(horizontal = ServersSheetRowInset),
    )
}

@Composable
private fun ActiveServerCheck() {
    Icon(
        imageVector = OpenCodeIcons.Check,
        contentDescription = null,
        tint = openCodeColor("interactive"),
        modifier = Modifier.size(ServersSheetCheckSize),
    )
}

@Composable
private fun ServersSheetActions(
    onAddClick: () -> Unit,
    onManageClick: () -> Unit,
) {
    Column {
        HorizontalDivider(color = openCodeColor("border-weaker-base"), modifier = Modifier.padding(bottom = 8.dp))
        OpenCodeListItem(
            title = stringResource(R.string.servers_add),
            startDecorator = StartDecorator.IconCircle(OpenCodeIcons.Add, contentDescription = null),
            onClick = onAddClick,
            modifier = Modifier.horizontalOutset(ListRowInset),
        )
        OpenCodeListItem(
            title = stringResource(R.string.home_servers_sheet_manage),
            startDecorator = StartDecorator.IconCircle(OpenCodeIcons.Settings, contentDescription = null),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = onManageClick,
            modifier = Modifier.horizontalOutset(ListRowInset),
        )
    }
}

/** Widens a row past the sheet's pinned inset by [outset] on each side, so its content sits on that inset. */
private fun Modifier.horizontalOutset(outset: Dp): Modifier =
    layout { measurable, constraints ->
        val extra = outset.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = extra * 2))
        layout(constraints.constrainWidth(placeable.width - extra * 2), placeable.height) {
            placeable.place(-extra, 0)
        }
    }
