package dev.opencode.mobile.domain.push

import java.util.concurrent.atomic.AtomicReference

/**
 * The Session Chat on screen while the app is in the foreground, so a push about it isn't also
 * shown as a notification (#1171). Session Chat sets it while resumed and clears it when paused;
 * it always belongs to the active Connection Profile.
 */
object VisibleSessionTracker {
    private val visible = AtomicReference<String?>(null)

    fun show(sessionId: String) {
        visible.set(sessionId)
    }

    fun hide(sessionId: String) {
        visible.compareAndSet(sessionId, null)
    }

    /** Whether [sessionId] is on screen, given whether its profile is the active one. */
    fun isVisible(
        sessionId: String?,
        profileIsActive: Boolean,
    ): Boolean = profileIsActive && sessionId != null && visible.get() == sessionId
}
