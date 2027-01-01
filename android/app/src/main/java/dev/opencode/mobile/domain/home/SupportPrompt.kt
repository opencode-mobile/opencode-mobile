package dev.opencode.mobile.domain.home

/** What this install has stored about the one-time Support us popup (#1430). */
data class SupportPromptRecord(
    /** The app version of the last launch; null before the first launch that recorded one. */
    val lastVersion: String? = null,
    /** When the first launch of an update happened; null until this install is updated. */
    val updatedAtMs: Long? = null,
    /** The popup was shown, or the person opened Support us themselves. */
    val done: Boolean = false,
)

/** Pure rules for the Support us popup. No I/O. */
object SupportPromptPolicy {
    /** At least this long after an update, and after another one-time sheet on Home. */
    const val DELAY_MS: Long = 24L * 60 * 60 * 1000

    /**
     * The record a launch starts from. The first launch of an update starts the wait; later
     * updates do not restart it. An existing install without a stored version was updated to the
     * first version with the popup.
     */
    fun atLaunch(
        record: SupportPromptRecord,
        installedVersion: String,
        existingInstall: Boolean,
        nowMs: Long,
    ): SupportPromptRecord {
        val updated = existingInstall && record.lastVersion != installedVersion
        // A clock set back since then must not stretch the wait.
        val updatedAtMs = record.updatedAtMs?.coerceAtMost(nowMs) ?: nowMs.takeIf { updated }
        return record.copy(lastVersion = installedVersion, updatedAtMs = updatedAtMs)
    }

    /**
     * Whether to show the popup over an idle Home now. [otherSheetAtMs] is when What's new or the
     * Recents promo showed in this process.
     */
    fun shouldShow(
        record: SupportPromptRecord,
        otherSheetAtMs: Long?,
        listLoaded: Boolean,
        nowMs: Long,
    ): Boolean {
        val updatedAtMs = record.updatedAtMs ?: return false
        return !record.done &&
            listLoaded &&
            nowMs - updatedAtMs >= DELAY_MS &&
            (otherSheetAtMs == null || nowMs - otherSheetAtMs >= DELAY_MS)
    }
}
