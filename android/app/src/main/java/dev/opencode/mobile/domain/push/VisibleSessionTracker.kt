package dev.opencode.mobile.domain.push

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Session Chat on screen while the app is in the foreground, so a push about it isn't also
 * shown as a notification (#1171). Session Chat sets it while resumed and clears it when paused;
 * it always belongs to the active Connection Profile. [visible] lets held pushes be posted once
 * the user leaves the session (#1176).
 */
object VisibleSessionTracker {
    private val state = MutableStateFlow<String?>(null)

    val visible: StateFlow<String?> = state.asStateFlow()

    fun show(sessionId: String) {
        state.value = sessionId
    }

    fun hide(sessionId: String) {
        state.compareAndSet(sessionId, null)
    }

    /** Whether [sessionId] is on screen, given whether its profile is the active one. */
    fun isVisible(
        sessionId: String?,
        profileIsActive: Boolean,
    ): Boolean = profileIsActive && sessionId != null && state.value == sessionId
}
