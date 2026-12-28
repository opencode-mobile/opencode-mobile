package dev.opencode.mobile.ui.viewoptions

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.message.FollowUpDelivery
import dev.opencode.mobile.domain.preferences.AppearanceTextSize
import dev.opencode.mobile.domain.preferences.HomeSessionRowStyle
import dev.opencode.mobile.domain.preferences.HomeStyle
import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle

/** Rows of Home › View options (#1250), top to bottom. */
enum class HomeViewOptionsRow {
    HomeStyle,
    RecentWindow,
    SessionRows,
    Worktrees,
    ShortPaths,
    TextSize,
    ;

    companion object {
        val ordered: List<HomeViewOptionsRow> = entries.toList()
    }
}

/** Rows of Session Chat › View options (#1250), top to bottom. */
enum class SessionChatViewOptionsRow {
    Timeline,
    GroupTools,
    LinkCards,
    TextSize,

    /** Under the Composer header. v1 servers send at once, so the row is left out there. */
    SendWhileWorking,
    ;

    companion object {
        fun ordered(supportsFollowUpDelivery: Boolean): List<SessionChatViewOptionsRow> =
            entries.filter { it != SendWhileWorking || supportsFollowUpDelivery }
    }
}

/** Test tags of the View options sheets. */
object ViewOptionsTags {
    const val HOME_SHEET = "homeViewOptionsSheet"
    const val SESSION_CHAT_SHEET = "sessionViewOptionsSheet"

    fun homeRow(row: HomeViewOptionsRow): String = "homeViewOptions-${row.name}"

    fun sessionChatRow(row: SessionChatViewOptionsRow): String = "sessionViewOptions-${row.name}"

    fun homeStyleOption(style: HomeStyle): String = "homeViewOptions-homeStyle-${style.wireValue}"
}

internal fun HomeSessionRowStyle.settingsTitleRes(): Int =
    when (this) {
        HomeSessionRowStyle.Compact -> R.string.settings_session_rows_compact_title
        HomeSessionRowStyle.Classic -> R.string.settings_session_rows_classic_title
    }

internal fun HomeSessionRowStyle.settingsSubtitleRes(): Int =
    when (this) {
        HomeSessionRowStyle.Compact -> R.string.settings_session_rows_compact_subtitle
        HomeSessionRowStyle.Classic -> R.string.settings_session_rows_classic_subtitle
    }

internal fun HomeStyle.settingsTitleRes(): Int =
    when (this) {
        HomeStyle.TimeLadder -> R.string.settings_home_style_time_ladder_title
        HomeStyle.Recents -> R.string.settings_home_style_recents_title
    }

internal fun HomeStyle.settingsSubtitleRes(): Int =
    when (this) {
        HomeStyle.TimeLadder -> R.string.settings_home_style_time_ladder_subtitle
        HomeStyle.Recents -> R.string.settings_home_style_recents_subtitle
    }

/**
 * "Recommended" on Recents, the style Home offers to switch to; the same label the Timeline
 * Style picker puts on its recommended style. Null when the style carries no tag.
 */
internal fun HomeStyle.settingsTagRes(): Int? =
    when (this) {
        HomeStyle.TimeLadder -> null
        HomeStyle.Recents -> R.string.session_chat_sheet_timeline_style_picker_recommended
    }

internal fun SessionChatTimelineStyle.settingsTitleRes(): Int =
    when (this) {
        SessionChatTimelineStyle.Standard -> R.string.settings_timeline_style_standard_title
        SessionChatTimelineStyle.StepRail -> R.string.settings_timeline_style_step_rail_title
        SessionChatTimelineStyle.ActivityCard -> R.string.settings_timeline_style_activity_card_title
        SessionChatTimelineStyle.Minimal -> R.string.settings_timeline_style_minimal_title
    }

internal fun SessionChatTimelineStyle.settingsSubtitleRes(): Int =
    when (this) {
        SessionChatTimelineStyle.Standard -> R.string.settings_timeline_style_standard_subtitle
        SessionChatTimelineStyle.StepRail -> R.string.settings_timeline_style_step_rail_subtitle
        SessionChatTimelineStyle.ActivityCard -> R.string.settings_timeline_style_activity_card_subtitle
        SessionChatTimelineStyle.Minimal -> R.string.settings_timeline_style_minimal_subtitle
    }

internal fun FollowUpDelivery.settingsTitleRes(): Int =
    when (this) {
        FollowUpDelivery.Steer -> R.string.settings_follow_up_steer
        FollowUpDelivery.Queue -> R.string.settings_follow_up_queue
    }

internal fun AppearanceTextSize.labelRes(): Int =
    when (this) {
        AppearanceTextSize.Smallest -> R.string.appearance_text_size_smallest
        AppearanceTextSize.ExtraSmall -> R.string.appearance_text_size_extra_small
        AppearanceTextSize.Small -> R.string.appearance_text_size_small
        AppearanceTextSize.Default -> R.string.appearance_text_size_default
        AppearanceTextSize.Large -> R.string.appearance_text_size_large
        AppearanceTextSize.ExtraLarge -> R.string.appearance_text_size_extra_large
    }

/** "First · Second": the summary a Settings row shows for two values. */
internal fun joinedSummary(vararg parts: String): String = parts.filter { it.isNotEmpty() }.joinToString(" · ")
