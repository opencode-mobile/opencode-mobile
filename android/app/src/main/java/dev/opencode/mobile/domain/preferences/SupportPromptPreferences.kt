package dev.opencode.mobile.domain.preferences

import android.content.Context
import android.content.SharedPreferences
import dev.opencode.mobile.domain.app.AppVersion
import dev.opencode.mobile.domain.home.SupportPromptPolicy
import dev.opencode.mobile.domain.home.SupportPromptRecord

/** Stores where this install is with the one-time Support us popup (#1430). */
object SupportPromptPreferences {
    private const val PREFS_NAME = "opencode_support_prompt"
    private const val KEY_LAST_VERSION = "last_version"
    private const val KEY_UPDATED_AT = "updated_at_ms"
    private const val KEY_DONE = "done"

    var record: SupportPromptRecord = SupportPromptRecord()
        private set

    /** When another one-time sheet showed over Home in this process. */
    private var otherSheetAtMs: Long? = null
    private var installedVersion: String = AppVersion.FALLBACK_VERSION
    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        initialize(
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
            installedVersion = AppVersion.from(context).version,
        )
    }

    internal fun initialize(
        prefs: SharedPreferences,
        installedVersion: String,
    ) {
        preferences = prefs
        this.installedVersion = installedVersion
        otherSheetAtMs = null
        record =
            SupportPromptRecord(
                lastVersion = prefs.getString(KEY_LAST_VERSION, null),
                updatedAtMs = if (prefs.contains(KEY_UPDATED_AT)) prefs.getLong(KEY_UPDATED_AT, 0L) else null,
                done = prefs.getBoolean(KEY_DONE, false),
            )
    }

    /** Once per launch, and after Clear All Data, with the app root's existing-install signal. */
    fun resolve(
        existingInstall: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        store(SupportPromptPolicy.atLaunch(record, installedVersion, existingInstall, nowMs))
    }

    /** What's new or the Recents promo is on Home in this process: the popup keeps its distance. */
    fun noteOtherSheet(nowMs: Long) {
        if (otherSheetAtMs == null) otherSheetAtMs = nowMs
    }

    fun shouldShow(
        listLoaded: Boolean,
        nowMs: Long,
    ): Boolean = SupportPromptPolicy.shouldShow(record, otherSheetAtMs, listLoaded, nowMs)

    /** The popup is on screen, or Support us was opened: never offer it again. */
    fun finish() {
        if (!record.done) store(record.copy(done = true))
    }

    fun clear() {
        preferences?.edit()?.clear()?.apply()
        record = SupportPromptRecord()
        otherSheetAtMs = null
    }

    private fun store(next: SupportPromptRecord) {
        record = next
        preferences
            ?.edit()
            ?.putString(KEY_LAST_VERSION, next.lastVersion)
            ?.apply { next.updatedAtMs?.let { putLong(KEY_UPDATED_AT, it) } ?: remove(KEY_UPDATED_AT) }
            ?.putBoolean(KEY_DONE, next.done)
            ?.apply()
    }
}
