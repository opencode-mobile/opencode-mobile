package dev.opencode.mobile.domain.session

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.text.english
import org.junit.Assert.assertEquals
import org.junit.Test

class OptimisticSessionCreateTest {
    @Test
    fun displayTitleKeysOnlyThePlaceholder() {
        val placeholder = OptimisticSessionCreate.displayTitle(OptimisticSessionCreate.PLACEHOLDER_TITLE)

        assertEquals(UiText.resource(R.string.session_new_title), placeholder)
        assertEquals("New Session", placeholder.english())
        assertEquals(UiText.verbatim("Fix the login bug"), OptimisticSessionCreate.displayTitle("Fix the login bug"))
    }

    /** Same cases as iOS `movedChatOpenedByNewSessionRebindsToTheCreatedSession`. */
    @Test
    fun currentSessionIdPrefersTheCreatedSessionOnlyOnAPlaceholderRoute() {
        val placeholder = OptimisticSessionCreate.PLACEHOLDER_SESSION_ID

        assertEquals("ses_new", OptimisticSessionCreate.currentSessionId(placeholder, "ses_new"))
        assertEquals(placeholder, OptimisticSessionCreate.currentSessionId(placeholder, placeholder))
        assertEquals(placeholder, OptimisticSessionCreate.currentSessionId(placeholder, ""))
        assertEquals("ses_1", OptimisticSessionCreate.currentSessionId("ses_1", "ses_other"))
    }
}
