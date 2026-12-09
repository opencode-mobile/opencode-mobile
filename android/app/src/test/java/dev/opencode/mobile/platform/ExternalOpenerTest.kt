package dev.opencode.mobile.platform

import android.content.ActivityNotFoundException
import android.content.Intent
import dev.opencode.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalOpenerTest {
    private val copied = mutableListOf<String>()
    private var result: ExternalLaunchResult = ExternalLaunchResult.Opened
    private val launched = mutableListOf<ExternalTarget>()
    private val launcher =
        object : ExternalLauncher {
            override fun open(target: ExternalTarget): ExternalLaunchResult {
                launched += target
                return result
            }
        }
    private val failures = mutableListOf<ExternalLaunchFailure>()
    private val opener = FeedbackExternalOpener(launcher, copy = copied::add, onFailure = failures::add, onMain = { it() })

    private val web = ExternalTarget.Web(LINK)
    private val share = ExternalTarget.Share(Intent(), "Share")
    private val noHandler = ExternalLaunchResult.NoHandler(copyable = LINK)
    private val blocked = ExternalLaunchResult.Blocked(copyable = LINK)

    // Result to message

    @Test
    fun openedAndRejected_sayNothing() {
        assertNull(externalOpenFeedback(web, ExternalLaunchResult.Opened))
        assertNull(externalOpenFeedback(web, ExternalLaunchResult.Rejected))
    }

    @Test
    fun linkWithNoApp_offersToCopyIt() {
        val expected = ExternalOpenFeedback(R.string.external_open_no_handler_link, copyable = LINK)
        assertEquals(expected, externalOpenFeedback(web, noHandler))
        assertEquals(expected, externalOpenFeedback(ExternalTarget.SystemLink(LINK), noHandler))
        assertEquals(expected, externalOpenFeedback(ExternalTarget.StoreListing("com.example.app"), noHandler))
    }

    @Test
    fun blockedLink_saysSoAndOffersToCopyIt() {
        assertEquals(ExternalOpenFeedback(R.string.external_open_link_blocked, copyable = LINK), externalOpenFeedback(web, blocked))
    }

    @Test
    fun linkWithoutCopyOffer_hasNoAction() {
        assertEquals(ExternalOpenFeedback(R.string.external_open_no_handler_link), externalOpenFeedback(web, noHandler, offerCopy = false))
        assertEquals(ExternalOpenFeedback(R.string.external_open_link_blocked), externalOpenFeedback(web, blocked, offerCopy = false))
    }

    @Test
    fun share_hasNoAction() {
        val expected = ExternalOpenFeedback(R.string.external_open_no_app_action)
        assertEquals(expected, externalOpenFeedback(share, ExternalLaunchResult.NoHandler(copyable = null)))
        assertEquals(expected, externalOpenFeedback(share, ExternalLaunchResult.Blocked(copyable = null)))
    }

    @Test
    fun settings_sayTheyDidNotOpen() {
        val expected = ExternalOpenFeedback(R.string.external_open_settings_failed)
        listOf(ExternalTarget.AppSettings, ExternalTarget.AppNotificationSettings).forEach { target ->
            assertEquals(expected, externalOpenFeedback(target, ExternalLaunchResult.NoHandler(copyable = null)))
            assertEquals(expected, externalOpenFeedback(target, ExternalLaunchResult.Blocked(copyable = null)))
        }
    }

    // Opener

    @Test
    fun open_passesTheTargetOnAndReturnsTheResult() {
        assertEquals(ExternalLaunchResult.Opened, opener.open(web))
        assertEquals(listOf<ExternalTarget>(web), launched)
        assertNull(opener.feedback)
    }

    @Test
    fun failedOpen_showsTheMessage_andCopyWritesTheLink() {
        result = noHandler
        assertEquals(noHandler, opener.open(web))
        assertEquals(ExternalOpenFeedback(R.string.external_open_no_handler_link, copyable = LINK), opener.feedback)

        opener.copyLink()
        assertEquals(listOf(LINK), copied)

        opener.dismissed()
        assertNull(opener.feedback)
    }

    @Test
    fun theSameFailureTwice_showsAgain() {
        result = noHandler
        opener.open(web)
        val first = opener.shownCount
        opener.open(web)
        assertEquals(first + 1, opener.shownCount)
    }

    @Test
    fun quiet_showsNothingButStillReturnsTheResult() {
        result = noHandler
        assertEquals(noHandler, opener.open(web, quiet = true))
        assertNull(opener.feedback)
    }

    @Test
    fun withoutCopyOffer_theMessageHasNoAction_andCopyDoesNothing() {
        result = noHandler
        opener.open(web, offerCopy = false)
        assertEquals(ExternalOpenFeedback(R.string.external_open_no_handler_link), opener.feedback)

        opener.copyLink()
        assertEquals(emptyList<String>(), copied)
    }

    // Activity-result launches

    @Test
    fun launchForResult_thatStarts_saysNothing() {
        var launched = false
        assertEquals(ExternalLaunchResult.Opened, opener.launchForResult { launched = true })
        assertEquals(true, launched)
        assertNull(opener.feedback)
        assertEquals(emptyList<ExternalLaunchFailure>(), failures)
    }

    @Test
    fun launchForResult_withNoApp_saysSoWithoutAnAction() {
        val result = opener.launchForResult { throw ActivityNotFoundException() }
        assertEquals(ExternalLaunchResult.NoHandler(copyable = null), result)
        assertEquals(ExternalOpenFeedback(R.string.external_open_no_app_action), opener.feedback)
        assertEquals(listOf(ExternalLaunchFailure("activity_result", "no_handler")), failures)
    }

    @Test
    fun launchForResult_quiet_showsNothingButReportsTheFailure() {
        val result = opener.launchForResult(quiet = true) { throw SecurityException() }
        assertEquals(ExternalLaunchResult.Blocked(copyable = null), result)
        assertNull(opener.feedback)
        assertEquals(listOf(ExternalLaunchFailure("activity_result", "blocked")), failures)
    }

    private companion object {
        const val LINK = "https://example.com/page"
    }
}
