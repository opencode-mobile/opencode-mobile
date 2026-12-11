package dev.opencode.mobile.ui.viewoptions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.ProductPresentedScreenViewEffect
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.preferences.AppearancePreferences
import dev.opencode.mobile.domain.preferences.AppearanceTextRegion
import dev.opencode.mobile.domain.preferences.AppearanceTextSize
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.HomeSessionRowStyle
import dev.opencode.mobile.domain.preferences.HomeStyle
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntry
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeaderAction
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeListItemTextFlow
import dev.opencode.mobile.ui.components.OpenCodeTextSizeSlider
import dev.opencode.mobile.ui.components.OpenCodeTextSizeSliderStyle
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.settings.RecentWindowOptions
import dev.opencode.mobile.ui.settings.recentWindowHoursLabel
import dev.opencode.mobile.ui.text.resolve

/** What Home › View options shows. */
data class HomeViewOptionsState(
    val homeStyle: HomeStyle,
    val recentWindowHours: Int,
    val sessionRowStyle: HomeSessionRowStyle,
    val showsWorktrees: Boolean,
    val shortPaths: Boolean,
    val textSize: AppearanceTextSize,
) {
    companion object {
        /** The stored preferences; Compose state, so a reader in composition follows changes. */
        fun current(): HomeViewOptionsState =
            HomeViewOptionsState(
                homeStyle = HomeDisplayPreferences.homeStyle,
                recentWindowHours = HomeDisplayPreferences.recentWindowHours,
                sessionRowStyle = HomeDisplayPreferences.sessionRowStyle,
                showsWorktrees = HomeDisplayPreferences.showsWorktrees,
                shortPaths = HomeDisplayPreferences.hideUserDirectoryPrefix,
                textSize = AppearancePreferences.textSizes[AppearanceTextRegion.HomeList],
            )
    }
}

/** Changes Home › View options makes. The defaults write the stored preferences. */
data class HomeViewOptionsCallbacks(
    val onHomeStyleChange: (HomeStyle) -> Unit = HomeDisplayPreferences::updateHomeStyle,
    val onRecentWindowHoursChange: (Int) -> Unit = HomeDisplayPreferences::updateRecentWindowHours,
    val onSessionRowStyleChange: (HomeSessionRowStyle) -> Unit = HomeDisplayPreferences::updateSessionRowStyle,
    val onShowsWorktreesChange: (Boolean) -> Unit = HomeDisplayPreferences::updateShowsWorktrees,
    val onShortPathsChange: (Boolean) -> Unit = HomeDisplayPreferences::updateHideUserDirectoryPrefix,
    val onTextSizeChange: (AppearanceTextSize) -> Unit = { size ->
        AppearancePreferences.updateTextSize(AppearanceTextRegion.HomeList, size)
    },
)

private enum class HomeViewOptionsPage { Main, HomeStyle, RecentWindow, SessionRows }

/**
 * Home › View options (#1250): how Home lists sessions. Home's ⋯ menu and Settings › Home both
 * present it. A choice row opens its options as a page of the same sheet, with Back in the header.
 */
@Composable
fun HomeViewOptionsSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    state: HomeViewOptionsState = HomeViewOptionsState.current(),
    callbacks: HomeViewOptionsCallbacks = HomeViewOptionsCallbacks(),
) {
    var page by rememberSaveable { mutableStateOf(HomeViewOptionsPage.Main) }
    LaunchedEffect(visible) {
        if (visible) page = HomeViewOptionsPage.Main
    }
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_VIEW_OPTIONS,
        presentation = ProductAnalytics.Presentation.SHEET,
        visible = visible,
    )
    val backToMain = { page = HomeViewOptionsPage.Main }
    OpenCodeBottomSheet(
        visible = visible,
        title =
            stringResource(
                when (page) {
                    HomeViewOptionsPage.Main -> R.string.view_options_title
                    HomeViewOptionsPage.HomeStyle -> R.string.settings_home_style_title
                    HomeViewOptionsPage.RecentWindow -> R.string.settings_recent_window_title
                    HomeViewOptionsPage.SessionRows -> R.string.settings_session_rows_title
                },
            ),
        onDismissRequest = {
            if (page == HomeViewOptionsPage.Main) onDismiss() else backToMain()
        },
        modifier = Modifier.testTag(ViewOptionsTags.HOME_SHEET),
        headerLeadingAction =
            if (page == HomeViewOptionsPage.Main) {
                null
            } else {
                OpenCodeBottomSheetHeaderAction(
                    imageVector = OpenCodeIcons.ArrowBack,
                    contentDescription = stringResource(R.string.top_bar_back),
                    onClick = backToMain,
                )
            },
        height = OpenCodeBottomSheetHeight.FitAllContent,
        scrollTargetKey = if (page == HomeViewOptionsPage.RecentWindow) state.recentWindowHours else page,
    ) {
        when (page) {
            HomeViewOptionsPage.Main ->
                HomeViewOptionsMain(
                    state = state,
                    callbacks = callbacks,
                    onOpenPage = { page = it },
                )
            HomeViewOptionsPage.HomeStyle ->
                HomeStyle.entries.forEach { style ->
                    OpenCodeBottomSheetEntry(
                        title = stringResource(style.settingsTitleRes()),
                        subtitle = stringResource(style.settingsSubtitleRes()),
                        selected = style == state.homeStyle,
                        modifier = Modifier.testTag(ViewOptionsTags.homeStyleOption(style)),
                        onClick = {
                            callbacks.onHomeStyleChange(style)
                            backToMain()
                        },
                    )
                }
            HomeViewOptionsPage.RecentWindow ->
                RecentWindowOptions(
                    selectedHours = state.recentWindowHours,
                    analyticsScreenId = ProductAnalytics.Screen.HOME_VIEW_OPTIONS,
                    onSelect = { hours ->
                        callbacks.onRecentWindowHoursChange(hours)
                        backToMain()
                    },
                )
            HomeViewOptionsPage.SessionRows ->
                HomeSessionRowStyle.entries.forEach { style ->
                    OpenCodeBottomSheetEntry(
                        title = stringResource(style.settingsTitleRes()),
                        subtitle = stringResource(style.settingsSubtitleRes()),
                        selected = style == state.sessionRowStyle,
                        onClick = {
                            logHomeViewOptions(
                                ProductAnalytics.Action.SETTINGS_SESSION_ROWS,
                                mapOf(ProductAnalytics.Param.MODE to style.wireValue),
                            )
                            callbacks.onSessionRowStyleChange(style)
                            backToMain()
                        },
                    )
                }
        }
    }
}

@Composable
private fun HomeViewOptionsMain(
    state: HomeViewOptionsState,
    callbacks: HomeViewOptionsCallbacks,
    onOpenPage: (HomeViewOptionsPage) -> Unit,
) {
    Column {
        HomeViewOptionsRow.ordered.forEach { row ->
            val rowModifier = Modifier.testTag(ViewOptionsTags.homeRow(row))
            when (row) {
                HomeViewOptionsRow.HomeStyle -> {
                    val title = stringResource(R.string.settings_home_style_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle = stringResource(state.homeStyle.settingsTitleRes()),
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.Clock, title),
                        accessory = OpenCodeListItemAccessory.Disclosure,
                        onClick = { onOpenPage(HomeViewOptionsPage.HomeStyle) },
                        modifier = rowModifier,
                    )
                }
                HomeViewOptionsRow.RecentWindow -> {
                    val title = stringResource(R.string.settings_recent_window_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle = recentWindowHoursLabel(state.recentWindowHours).resolve(),
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.List, title),
                        accessory = OpenCodeListItemAccessory.Disclosure,
                        onClick = {
                            logHomeViewOptions(ProductAnalytics.Action.SETTINGS_OPEN_RECENT_WINDOW_PICKER)
                            onOpenPage(HomeViewOptionsPage.RecentWindow)
                        },
                        modifier = rowModifier,
                    )
                }
                HomeViewOptionsRow.SessionRows -> {
                    val title = stringResource(R.string.settings_session_rows_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle = stringResource(state.sessionRowStyle.settingsTitleRes()),
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.List, title),
                        accessory = OpenCodeListItemAccessory.Disclosure,
                        onClick = {
                            logHomeViewOptions(ProductAnalytics.Action.SETTINGS_OPEN_SESSION_ROWS_PICKER)
                            onOpenPage(HomeViewOptionsPage.SessionRows)
                        },
                        modifier = rowModifier,
                    )
                }
                HomeViewOptionsRow.Worktrees -> {
                    val title = stringResource(R.string.settings_worktrees_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle = stringResource(R.string.settings_worktrees_subtitle),
                        textFlow = OpenCodeListItemTextFlow.Wrapped,
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.CallSplit, title),
                        accessory =
                            OpenCodeListItemAccessory.Toggle(
                                checked = state.showsWorktrees,
                                onCheckedChange = { enabled ->
                                    logHomeViewOptionsToggle(ProductAnalytics.Action.SETTINGS_TOGGLE_WORKTREES, enabled)
                                    callbacks.onShowsWorktreesChange(enabled)
                                },
                            ),
                        modifier = rowModifier,
                    )
                }
                HomeViewOptionsRow.ShortPaths -> {
                    val title = stringResource(R.string.settings_hide_user_directory_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle = stringResource(R.string.settings_hide_user_directory_subtitle),
                        textFlow = OpenCodeListItemTextFlow.Wrapped,
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.Folder, title),
                        accessory =
                            OpenCodeListItemAccessory.Toggle(
                                checked = state.shortPaths,
                                onCheckedChange = { enabled ->
                                    logHomeViewOptionsToggle(
                                        ProductAnalytics.Action.SETTINGS_TOGGLE_HIDE_USER_DIRECTORY,
                                        enabled,
                                    )
                                    callbacks.onShortPathsChange(enabled)
                                },
                            ),
                        modifier = rowModifier,
                    )
                }
                HomeViewOptionsRow.TextSize ->
                    ViewOptionsTextSizeSlider(
                        region = AppearanceTextRegion.HomeList,
                        regionTitle = stringResource(R.string.appearance_text_home_title),
                        selected = state.textSize,
                        analyticsScreenId = ProductAnalytics.Screen.HOME_VIEW_OPTIONS,
                        onSelect = callbacks.onTextSizeChange,
                        modifier = rowModifier,
                    )
            }
        }
    }
}

/** The text size slider of a View options sheet; logs a change as Appearance's slider did. */
@Composable
internal fun ViewOptionsTextSizeSlider(
    region: AppearanceTextRegion,
    regionTitle: String,
    selected: AppearanceTextSize,
    analyticsScreenId: String,
    onSelect: (AppearanceTextSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenCodeTextSizeSlider(
        title = stringResource(R.string.view_options_text_size),
        stepNames = AppearanceTextSize.entries.map { stringResource(it.labelRes()) },
        selectedIndex = selected.ordinal,
        defaultIndex = AppearanceTextSize.DEFAULT.ordinal,
        onSelectedIndexChange = { index ->
            val size = AppearanceTextSize.atIndex(index)
            if (size == selected) return@OpenCodeTextSizeSlider
            ProductAnalytics.logUserAction(
                screenId = analyticsScreenId,
                actionId = ProductAnalytics.Action.SETTINGS_TEXT_SIZE,
                parameters =
                    mapOf(
                        ProductAnalytics.Param.TEXT_REGION to region.wireValue,
                        ProductAnalytics.Param.TEXT_SIZE to size.wireValue,
                    ),
            )
            onSelect(size)
        },
        accessibilityLabel = stringResource(R.string.appearance_text_size_accessibility, regionTitle),
        style = OpenCodeTextSizeSliderStyle.Plain,
        modifier = modifier.openCodeBottomSheetContentInset().padding(vertical = 8.dp),
    )
}

private fun logHomeViewOptions(
    actionId: String,
    parameters: Map<String, String> = emptyMap(),
) {
    ProductAnalytics.logUserAction(
        screenId = ProductAnalytics.Screen.HOME_VIEW_OPTIONS,
        actionId = actionId,
        parameters = parameters,
    )
}

private fun logHomeViewOptionsToggle(
    actionId: String,
    enabled: Boolean,
) {
    logHomeViewOptions(actionId, mapOf(ProductAnalytics.Param.OUTCOME to if (enabled) "enabled" else "disabled"))
}
