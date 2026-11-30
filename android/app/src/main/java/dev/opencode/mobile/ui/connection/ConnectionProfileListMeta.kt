package dev.opencode.mobile.ui.connection

import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.ui.components.OpenCodeListItemStatus
import dev.opencode.mobile.ui.components.OpenCodeListItemStatusTone

internal fun ConnectionProfile.listCaption(isActive: Boolean): String? = serverProtocol?.takeIf { isActive }?.apiCaption

/**
 * [activeLabel] is the localised "Active" text (`R.string.servers_status_active`). [signInFailedLabel],
 * when set, replaces it on the active server whose sign-in failed.
 */
internal fun ConnectionProfile.listStatus(
    isActive: Boolean,
    activeLabel: String,
    signInFailedLabel: String? = null,
): OpenCodeListItemStatus? =
    when {
        isActive && signInFailedLabel != null -> OpenCodeListItemStatus(signInFailedLabel, OpenCodeListItemStatusTone.Error)
        isActive -> OpenCodeListItemStatus(activeLabel, OpenCodeListItemStatusTone.Interactive)
        else -> serverProtocol?.let { OpenCodeListItemStatus(it.shortLabel, OpenCodeListItemStatusTone.Info) }
    }
