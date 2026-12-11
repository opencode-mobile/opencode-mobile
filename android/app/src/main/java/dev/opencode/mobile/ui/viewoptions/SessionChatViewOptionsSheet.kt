package dev.opencode.mobile.ui.viewoptions

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.ProductPresentedScreenViewEffect
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.message.FollowUpDelivery
import dev.opencode.mobile.domain.preferences.AppearancePreferences
import dev.opencode.mobile.domain.preferences.AppearanceTextRegion
import dev.opencode.mobile.domain.preferences.AppearanceTextSize
import dev.opencode.mobile.domain.preferences.SessionChatDisplayPreferences
import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle
import dev.opencode.mobile.ui.components.BottomSheetEntryDecorator
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntry
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeaderAction
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeListItemTextFlow
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/** What Session Chat › View options shows. */
data class SessionChatViewOptionsState(
    val timelineStyle: SessionChatTimelineStyle,
    val availableTimelineStyles: List<SessionChatTimelineStyle>,
    val groupTools: Boolean,
    val linkCards: Boolean,
    val textSize: AppearanceTextSize,
    val followUpDelivery: FollowUpDelivery,
) {
    companion object {
        /** The stored preferences; Compose state, so a reader in composition follows changes. */
        fun current(): SessionChatViewOptionsState =
            SessionChatViewOptionsState(
                timelineStyle = SessionChatDisplayPreferences.timelineStyle,
                availableTimelineStyles = SessionChatDisplayPreferences.availableTimelineStyles,
                groupTools = SessionChatDisplayPreferences.collapseConsecutiveToolCalls,
                linkCards = SessionChatDisplayPreferences.linkCards,
                textSize = AppearancePreferences.textSizes[AppearanceTextRegion.SessionChat],
                followUpDelivery = SessionChatDisplayPreferences.followUpDelivery,
            )
    }
}

/** Changes Session Chat › View options makes. The defaults write the stored preferences. */
data class SessionChatViewOptionsCallbacks(
    val onTimelineStyleChange: (SessionChatTimelineStyle) -> Unit = SessionChatDisplayPreferences::updateTimelineStyle,
    val onGroupToolsChange: (Boolean) -> Unit = SessionChatDisplayPreferences::updateCollapseConsecutiveToolCalls,
    val onLinkCardsChange: (Boolean) -> Unit = SessionChatDisplayPreferences::updateLinkCards,
    val onTextSizeChange: (AppearanceTextSize) -> Unit = { size ->
        AppearancePreferences.updateTextSize(AppearanceTextRegion.SessionChat, size)
    },
    val onFollowUpDeliveryChange: (FollowUpDelivery) -> Unit = SessionChatDisplayPreferences::updateFollowUpDelivery,
)

private enum class SessionChatViewOptionsPage { Main, Timeline, SendWhileWorking }

/**
 * Session Chat › View options (#1250): how Session Chat shows a session and how the composer
 * sends while the agent works. Session Chat's ⋯ menu and Settings › Session Chat both present
 * it. [supportsFollowUpDelivery] is false on v1 servers, which always send at once; the Send
 * while working row is then left out.
 */
@Composable
fun SessionChatViewOptionsSheet(
    visible: Boolean,
    supportsFollowUpDelivery: Boolean,
    onDismiss: () -> Unit,
    state: SessionChatViewOptionsState = SessionChatViewOptionsState.current(),
    callbacks: SessionChatViewOptionsCallbacks = SessionChatViewOptionsCallbacks(),
) {
    var page by rememberSaveable { mutableStateOf(SessionChatViewOptionsPage.Main) }
    LaunchedEffect(visible) {
        if (visible) page = SessionChatViewOptionsPage.Main
    }
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.SESSION_VIEW_OPTIONS,
        presentation = ProductAnalytics.Presentation.SHEET,
        visible = visible,
    )
    val backToMain = { page = SessionChatViewOptionsPage.Main }
    OpenCodeBottomSheet(
        visible = visible,
        title =
            stringResource(
                when (page) {
                    SessionChatViewOptionsPage.Main -> R.string.view_options_title
                    SessionChatViewOptionsPage.Timeline -> R.string.settings_timeline_style_title
                    SessionChatViewOptionsPage.SendWhileWorking -> R.string.settings_follow_up_title
                },
            ),
        onDismissRequest = {
            if (page == SessionChatViewOptionsPage.Main) onDismiss() else backToMain()
        },
        modifier = Modifier.testTag(ViewOptionsTags.SESSION_CHAT_SHEET),
        headerLeadingAction =
            if (page == SessionChatViewOptionsPage.Main) {
                null
            } else {
                OpenCodeBottomSheetHeaderAction(
                    imageVector = OpenCodeIcons.ArrowBack,
                    contentDescription = stringResource(R.string.top_bar_back),
                    onClick = backToMain,
                )
            },
        height = OpenCodeBottomSheetHeight.FitAllContent,
        scrollTargetKey = page,
    ) {
        when (page) {
            SessionChatViewOptionsPage.Main ->
                SessionChatViewOptionsMain(
                    state = state,
                    rows = SessionChatViewOptionsRow.ordered(supportsFollowUpDelivery),
                    callbacks = callbacks,
                    onOpenPage = { page = it },
                )
            SessionChatViewOptionsPage.Timeline ->
                state.availableTimelineStyles.forEach { style ->
                    OpenCodeBottomSheetEntry(
                        title = stringResource(style.settingsTitleRes()),
                        subtitle = stringResource(style.settingsSubtitleRes()),
                        selected = style == state.timelineStyle,
                        onClick = {
                            ProductAnalytics.logUserAction(
                                screenId = ProductAnalytics.Screen.SESSION_VIEW_OPTIONS,
                                actionId = ProductAnalytics.Action.SETTINGS_TIMELINE_STYLE,
                                parameters = mapOf(ProductAnalytics.Param.MODE to style.wireValue),
                            )
                            callbacks.onTimelineStyleChange(style)
                            backToMain()
                        },
                    )
                }
            SessionChatViewOptionsPage.SendWhileWorking ->
                FollowUpDelivery.entries.forEach { mode ->
                    OpenCodeBottomSheetEntry(
                        title = stringResource(mode.settingsTitleRes()),
                        startDecorator = BottomSheetEntryDecorator.Icon(mode.icon()),
                        selected = mode == state.followUpDelivery,
                        onClick = {
                            callbacks.onFollowUpDeliveryChange(mode)
                            backToMain()
                        },
                    )
                }
        }
    }
}

@Composable
private fun SessionChatViewOptionsMain(
    state: SessionChatViewOptionsState,
    rows: List<SessionChatViewOptionsRow>,
    callbacks: SessionChatViewOptionsCallbacks,
    onOpenPage: (SessionChatViewOptionsPage) -> Unit,
) {
    Column {
        rows.forEach { row ->
            val rowModifier = Modifier.testTag(ViewOptionsTags.sessionChatRow(row))
            when (row) {
                SessionChatViewOptionsRow.Timeline -> {
                    val title = stringResource(R.string.settings_timeline_style_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle = stringResource(state.timelineStyle.settingsTitleRes()),
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.Widgets, title),
                        accessory = OpenCodeListItemAccessory.Disclosure,
                        onClick = { onOpenPage(SessionChatViewOptionsPage.Timeline) },
                        modifier = rowModifier,
                    )
                }
                SessionChatViewOptionsRow.GroupTools -> {
                    val title = stringResource(R.string.settings_collapse_tool_calls_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle = stringResource(R.string.settings_collapse_tool_calls_subtitle),
                        textFlow = OpenCodeListItemTextFlow.Wrapped,
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.CollapseContent, title),
                        accessory =
                            OpenCodeListItemAccessory.Toggle(
                                checked = state.groupTools,
                                onCheckedChange = { enabled ->
                                    logSessionViewOptionsToggle(
                                        ProductAnalytics.Action.SETTINGS_TOGGLE_COLLAPSE_CONSECUTIVE_TOOL_CALLS,
                                        enabled,
                                    )
                                    callbacks.onGroupToolsChange(enabled)
                                },
                            ),
                        modifier = rowModifier,
                    )
                }
                SessionChatViewOptionsRow.LinkCards -> {
                    val title = stringResource(R.string.settings_link_cards_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle = stringResource(R.string.settings_link_cards_subtitle),
                        textFlow = OpenCodeListItemTextFlow.Wrapped,
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.Link, title),
                        accessory =
                            OpenCodeListItemAccessory.Toggle(
                                checked = state.linkCards,
                                onCheckedChange = { enabled ->
                                    logSessionViewOptionsToggle(ProductAnalytics.Action.SETTINGS_TOGGLE_LINK_CARDS, enabled)
                                    callbacks.onLinkCardsChange(enabled)
                                },
                            ),
                        modifier = rowModifier,
                    )
                }
                SessionChatViewOptionsRow.TextSize ->
                    ViewOptionsTextSizeSlider(
                        region = AppearanceTextRegion.SessionChat,
                        regionTitle = stringResource(R.string.appearance_text_session_chat_title),
                        selected = state.textSize,
                        analyticsScreenId = ProductAnalytics.Screen.SESSION_VIEW_OPTIONS,
                        onSelect = callbacks.onTextSizeChange,
                        modifier = rowModifier,
                    )
                SessionChatViewOptionsRow.SendWhileWorking -> {
                    OpenCodeSectionHeader(title = stringResource(R.string.view_options_composer))
                    val title = stringResource(R.string.settings_follow_up_title)
                    OpenCodeListItem(
                        title = title,
                        subtitle =
                            joinedSummary(
                                stringResource(state.followUpDelivery.settingsTitleRes()),
                                stringResource(R.string.settings_follow_up_long_press_hint),
                            ),
                        textFlow = OpenCodeListItemTextFlow.Wrapped,
                        style = OpenCodeListItemStyle.Plain,
                        startDecorator = StartDecorator.Icon(state.followUpDelivery.icon(), title),
                        accessory = OpenCodeListItemAccessory.Disclosure,
                        onClick = { onOpenPage(SessionChatViewOptionsPage.SendWhileWorking) },
                        modifier = rowModifier,
                    )
                }
            }
        }
    }
}

private fun FollowUpDelivery.icon() =
    when (this) {
        FollowUpDelivery.Steer -> OpenCodeIcons.ArrowWarmUp
        FollowUpDelivery.Queue -> OpenCodeIcons.ArrowUpward
    }

private fun logSessionViewOptionsToggle(
    actionId: String,
    enabled: Boolean,
) {
    ProductAnalytics.logUserAction(
        screenId = ProductAnalytics.Screen.SESSION_VIEW_OPTIONS,
        actionId = actionId,
        parameters = mapOf(ProductAnalytics.Param.OUTCOME to if (enabled) "enabled" else "disabled"),
    )
}
