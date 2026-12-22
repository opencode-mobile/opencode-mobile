package dev.opencode.voiceengine

import java.util.IdentityHashMap

/**
 * Holds the loaded engine so it is never freed under a running transcription: [use] borrows the current one, and
 * [replace] closes the one it lets go of at once, or when its last borrower finishes. Native memory is freed exactly
 * once whichever comes last, so closing the voice engine while a take turns into text is safe.
 */
internal class EngineLease<T : Any>(
    private val close: (T) -> Unit,
) {
    private var current: T? = null
    private val borrowers = IdentityHashMap<T, Int>()

    /** The engine held now, for a quick check; borrow it with [use] to call into it. */
    @Synchronized fun peek(): T? = current

    /** Holds [next] instead of the current engine, which closes now or after its last [use] ends. */
    fun replace(next: T?) {
        val closeNow =
            synchronized(this) {
                val old = current
                current = next
                old?.takeIf { it !== next && (borrowers[it] ?: 0) == 0 }
            }
        closeNow?.let(close)
    }

    /** Runs [block] on the current engine, kept open until it returns; null with no engine held. */
    internal inline fun <R> use(block: (T) -> R): R? {
        val engine = borrow() ?: return null
        try {
            return block(engine)
        } finally {
            giveBack(engine)
        }
    }

    @Synchronized
    internal fun borrow(): T? = current?.also { borrowers[it] = (borrowers[it] ?: 0) + 1 }

    internal fun giveBack(engine: T) {
        val closeNow =
            synchronized(this) {
                val left = (borrowers[engine] ?: 1) - 1
                if (left > 0) {
                    borrowers[engine] = left
                    false
                } else {
                    borrowers.remove(engine)
                    engine !== current
                }
            }
        if (closeNow) close(engine)
    }
}
