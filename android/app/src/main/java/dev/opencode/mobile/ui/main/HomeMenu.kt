package dev.opencode.mobile.ui.main

import dev.opencode.mobile.ui.components.OpenCodeOverflowMenuEntry
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/**
 * Home's top-bar ⋯ menu. Feature entries come first, in the order given; Settings always closes
 * the menu, after a divider when anything sits above it.
 */
object HomeMenu {
    const val SETTINGS_TEST_TAG = "homeMenuSettings"
    const val ARCHIVED_SESSIONS_TEST_TAG = "homeMenuArchivedSessions"
    const val MARK_ALL_AS_READ_TEST_TAG = "homeMenuMarkAllAsRead"
    const val VIEW_OPTIONS_TEST_TAG = "homeMenuViewOptions"

    fun entries(
        features: List<OpenCodeOverflowMenuEntry>,
        settingsTitle: String,
        onSettingsClick: () -> Unit,
    ): List<OpenCodeOverflowMenuEntry> =
        features +
            OpenCodeOverflowMenuEntry(
                title = settingsTitle,
                icon = OpenCodeIcons.Settings,
                onClick = onSettingsClick,
                testTag = SETTINGS_TEST_TAG,
                dividerAbove = features.isNotEmpty(),
            )

    /** View options (#1250): the last feature entry, after Worktrees. */
    fun viewOptionsEntry(
        title: String,
        onClick: () -> Unit,
    ): OpenCodeOverflowMenuEntry =
        OpenCodeOverflowMenuEntry(
            title = title,
            icon = OpenCodeIcons.List,
            onClick = onClick,
            testTag = VIEW_OPTIONS_TEST_TAG,
        )
}
