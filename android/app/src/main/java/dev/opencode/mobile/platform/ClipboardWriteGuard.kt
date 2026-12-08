package dev.opencode.mobile.platform

/** What happened to a clipboard write that went through [ClipboardWriteGuard]. */
enum class ClipboardWriteResult {
    Copied,

    /** Not copied: the clip was over [ClipboardWriteGuard.MAX_CLIP_CHARS] or the system rejected its size. */
    TooLarge,
}

/**
 * The size rule every clipboard write in the app goes through (#1223, #1043).
 *
 * Android hands a clip to the clipboard service in one Binder call. A call's data has to fit
 * the process's Binder transaction buffer, about 1 MB and shared by every call in flight, and
 * when it does not, `ClipboardManager.setPrimaryClip` throws `TransactionTooLargeException`
 * wrapped in a `RuntimeException` on the caller's thread. Compose's text-selection Copy calls it
 * on the main thread, so an oversized selection crashed the app.
 *
 * The guard refuses a clip over [MAX_CLIP_CHARS] before calling the system, and turns a
 * transaction-size failure from the write itself into [ClipboardWriteResult.TooLarge]. Any other
 * failure is not this guard's to handle and propagates.
 */
object ClipboardWriteGuard {
    /**
     * Most UTF-16 chars one clip may hold.
     *
     * A parcel writes a String as UTF-16, two bytes per char, so 200,000 chars is about 400 KB:
     * under half the 1 MB Binder buffer. The rest leaves room for what else travels with the text
     * (label, MIME types, the span markup of a styled selection) and for other transactions in
     * flight at the same moment. The crash in #1223 was a 1,044,416-byte parcel, about 520,000
     * chars. Apps that read the clipboard later (keyboards, clipboard history) receive the same
     * clip over Binder, so a cap also keeps a huge clip from failing there.
     */
    const val MAX_CLIP_CHARS: Int = 200_000

    /** True when a clip of [chars] UTF-16 chars is small enough to try writing. */
    fun fits(chars: Long): Boolean = chars in 0L..MAX_CLIP_CHARS.toLong()

    /**
     * Runs [write] when a clip of [chars] fits; returns [ClipboardWriteResult.TooLarge] when it does
     * not, or when [write] throws an exception that [isSizeFailure] recognises. Inline so [write] may
     * suspend.
     */
    inline fun write(
        chars: Long,
        isSizeFailure: (RuntimeException) -> Boolean,
        write: () -> Unit,
    ): ClipboardWriteResult {
        if (!fits(chars)) return ClipboardWriteResult.TooLarge
        return try {
            write()
            ClipboardWriteResult.Copied
        } catch (error: RuntimeException) {
            if (!isSizeFailure(error)) throw error
            ClipboardWriteResult.TooLarge
        }
    }
}

/** True when this throwable or any of its causes is a [type]. Stops on a cause cycle. */
fun Throwable.hasCauseOfType(type: Class<out Throwable>): Boolean {
    val seen = HashSet<Throwable>()
    var current: Throwable? = this
    while (current != null && seen.add(current)) {
        if (type.isInstance(current)) return true
        current = current.cause
    }
    return false
}
