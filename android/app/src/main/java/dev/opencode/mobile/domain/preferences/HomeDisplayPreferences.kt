package dev.opencode.mobile.domain.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.opencode.mobile.domain.home.RecentWindow
import dev.opencode.mobile.domain.home.RecentsPromoPolicy
import dev.opencode.mobile.domain.home.RecentsPromoState

/** How Home draws a session row (#803): two compact lines, or the three-line row from #798. */
enum class HomeSessionRowStyle(
    val wireValue: String,
) {
    Compact("compact"),
    Classic("classic"),
    ;

    companion object {
        val DEFAULT = Compact

        fun fromWire(value: String?): HomeSessionRowStyle? = entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * How Home lists sessions (#1217): today's time-ladder (Recent, Today, Yesterday, …), or Recents,
 * which shows only recent sessions and those waiting on the user, with All sessions a tap away.
 */
enum class HomeStyle(
    val wireValue: String,
) {
    TimeLadder("time_ladder"),
    Recents("recents"),
    ;

    companion object {
        val DEFAULT = TimeLadder

        fun fromWire(value: String?): HomeStyle? = entries.firstOrNull { it.wireValue == value }
    }
}

object HomeDisplayPreferences {
    private const val PREFS_NAME = "opencode_home_display"
    private const val KEY_SHOW_SESSION_LIST_ON_HOME = "show_session_list_on_home"
    private const val KEY_HIDE_USER_DIRECTORY_PREFIX = "hide_user_directory_prefix"
    private const val KEY_RECENT_WINDOW_HOURS = "recent_window_hours"
    private const val KEY_LAST_HOME_HIDDEN_AT_EPOCH_MS = "last_home_hidden_at_epoch_ms"
    private const val KEY_SESSION_LIST_PROJECT_PICKER_ENABLED = "session_list_project_picker_enabled"
    private const val KEY_SHOWS_WORKTREES = "shows_worktrees"
    private const val KEY_SESSION_ROW_STYLE = "session_row_style"
    private const val KEY_HOME_STYLE = "home_style"
    private const val KEY_RECENTS_PROMO = "recents_promo"

    /** When true, replace remote `/Users/…` or `/home/…` with `~` in path labels. */
    var hideUserDirectoryPrefix: Boolean by mutableStateOf(true)
        private set

    var recentWindowHours: Int by mutableIntStateOf(RecentWindow.DEFAULT_HOURS)
        private set

    var homeStyle: HomeStyle by mutableStateOf(HomeStyle.DEFAULT)
        private set

    /** The one-time Recents promo (#1238); null until [resolveRecentsPromo] runs at launch. */
    var recentsPromo: RecentsPromoState? = null
        private set

    /** The promo was pending when this launch resolved it, so it may show in this process. */
    var recentsPromoPendingAtLaunch: Boolean = false
        private set

    /**
     * When true, Home shows each project's worktrees and branches, and holding New session can
     * pick a worktree. Off changes presentation only: sessions of every worktree stay listed.
     */
    var showsWorktrees: Boolean by mutableStateOf(true)
        private set

    var sessionRowStyle: HomeSessionRowStyle by mutableStateOf(HomeSessionRowStyle.DEFAULT)
        private set

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        initialize(context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    }

    internal fun initialize(prefs: SharedPreferences) {
        preferences = prefs
        hideUserDirectoryPrefix =
            if (prefs.contains(KEY_HIDE_USER_DIRECTORY_PREFIX)) {
                prefs.getBoolean(KEY_HIDE_USER_DIRECTORY_PREFIX, true)
            } else {
                true
            }
        // A saved window that is no longer an option (2 or 8 hours) becomes the default (#1217).
        val savedWindowHours = prefs.getInt(KEY_RECENT_WINDOW_HOURS, RecentWindow.DEFAULT_HOURS)
        recentWindowHours = RecentWindow.migrate(savedWindowHours)
        if (prefs.contains(KEY_RECENT_WINDOW_HOURS) && savedWindowHours != recentWindowHours) {
            // Saved back, as on iOS, so the old value is migrated once.
            prefs.edit().putInt(KEY_RECENT_WINDOW_HOURS, recentWindowHours).apply()
        }
        homeStyle = HomeStyle.fromWire(prefs.getString(KEY_HOME_STYLE, null)) ?: HomeStyle.DEFAULT
        recentsPromo = RecentsPromoState.fromWire(prefs.getString(KEY_RECENTS_PROMO, null))
        recentsPromoPendingAtLaunch = false
        showsWorktrees = prefs.getBoolean(KEY_SHOWS_WORKTREES, true)
        sessionRowStyle = HomeSessionRowStyle.fromWire(prefs.getString(KEY_SESSION_ROW_STYLE, null)) ?: HomeSessionRowStyle.DEFAULT
    }

    fun updateSessionRowStyle(value: HomeSessionRowStyle) {
        sessionRowStyle = value
        prefs()?.edit()?.putString(KEY_SESSION_ROW_STYLE, value.wireValue)?.apply()
    }

    /** Any Home style choice, from Settings or the promo, also ends the Recents promo. */
    fun updateHomeStyle(value: HomeStyle) {
        homeStyle = value
        prefs()?.edit()?.putString(KEY_HOME_STYLE, value.wireValue)?.apply()
        finishRecentsPromo()
    }

    /**
     * Once per launch, and after Clear All Data. [existingInstall] is the app root's signal: past
     * App onboarding or with a saved server.
     */
    fun resolveRecentsPromo(existingInstall: Boolean) {
        val state =
            RecentsPromoPolicy.resolve(
                stored = recentsPromo,
                existingInstall = existingInstall,
                homeStyleChosen = prefs()?.contains(KEY_HOME_STYLE) == true,
            )
        storeRecentsPromo(state)
        recentsPromoPendingAtLaunch = state == RecentsPromoState.Pending
    }

    /** Home showed a loaded list. */
    fun noteHomeLoadedForRecentsPromo() {
        val current = recentsPromo ?: return
        val next = RecentsPromoPolicy.afterHomeLoaded(current)
        if (next != current) storeRecentsPromo(next)
    }

    /** The sheet is on screen, or a Home style was chosen: never offer it again. */
    fun finishRecentsPromo() {
        if (recentsPromo == RecentsPromoState.Done) return
        storeRecentsPromo(RecentsPromoState.Done)
    }

    private fun storeRecentsPromo(state: RecentsPromoState) {
        recentsPromo = state
        prefs()?.edit()?.putString(KEY_RECENTS_PROMO, state.wireValue)?.apply()
    }

    fun updateShowsWorktrees(value: Boolean) {
        showsWorktrees = value
        prefs()?.edit()?.putBoolean(KEY_SHOWS_WORKTREES, value)?.apply()
    }

    fun updateHideUserDirectoryPrefix(value: Boolean) {
        hideUserDirectoryPrefix = value
        prefs()?.edit()?.putBoolean(KEY_HIDE_USER_DIRECTORY_PREFIX, value)?.apply()
    }

    fun lastHomeHiddenAtEpochMs(): Long? {
        val prefs = prefs() ?: return null
        if (!prefs.contains(KEY_LAST_HOME_HIDDEN_AT_EPOCH_MS)) return null
        return prefs.getLong(KEY_LAST_HOME_HIDDEN_AT_EPOCH_MS, 0L)
    }

    fun setLastHomeHiddenAtEpochMs(value: Long?) {
        val editor = prefs()?.edit() ?: return
        if (value == null) {
            editor.remove(KEY_LAST_HOME_HIDDEN_AT_EPOCH_MS)
        } else {
            editor.putLong(KEY_LAST_HOME_HIDDEN_AT_EPOCH_MS, value)
        }
        editor.apply()
    }

    fun updateRecentWindowHours(value: Int) {
        val sanitized = RecentWindow.migrate(value)
        recentWindowHours = sanitized
        prefs()?.edit()?.putInt(KEY_RECENT_WINDOW_HOURS, sanitized)?.apply()
    }

    fun clear() {
        prefs()
            ?.edit()
            ?.remove(KEY_SHOW_SESSION_LIST_ON_HOME)
            ?.remove(KEY_HIDE_USER_DIRECTORY_PREFIX)
            ?.remove(KEY_RECENT_WINDOW_HOURS)
            ?.remove(KEY_LAST_HOME_HIDDEN_AT_EPOCH_MS)
            ?.remove(KEY_SESSION_LIST_PROJECT_PICKER_ENABLED)
            ?.remove(KEY_SHOWS_WORKTREES)
            ?.remove(KEY_SESSION_ROW_STYLE)
            ?.remove(KEY_HOME_STYLE)
            ?.remove(KEY_RECENTS_PROMO)
            ?.apply()
        recentsPromo = null
        recentsPromoPendingAtLaunch = false
        hideUserDirectoryPrefix = true
        showsWorktrees = true
        sessionRowStyle = HomeSessionRowStyle.DEFAULT
        homeStyle = HomeStyle.DEFAULT
        recentWindowHours = RecentWindow.DEFAULT_HOURS
    }

    private fun prefs() = preferences
}
