package dev.opencode.hexcode.app

import android.content.ActivityNotFoundException
import android.content.Intent
import dev.opencode.hexcode.R
import dev.opencode.mobile.platform.ExternalLaunchFailure
import dev.opencode.mobile.platform.ExternalLaunchResult
import dev.opencode.mobile.platform.ExternalLauncher
import dev.opencode.mobile.platform.ExternalTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HexExternalOpenerTest {
    private val copied = mutableListOf<String>()
    private var result: ExternalLaunchResult = ExternalLaunchResult.Opened
    private val launcher =
        object : ExternalLauncher {
            override fun open(target: ExternalTarget): ExternalLaunchResult = result
        }
    private val failures = mutableListOf<ExternalLaunchFailure>()
    private val opener = ToastHexExternalOpener(launcher, copy = copied::add, onFailure = failures::add, onMain = { it() })
    private val link = ExternalTarget.SystemLink(LINK)

    @Test
    fun openedAndRejected_sayNothing() {
        assertNull(hexExternalOpenFeedback(link, ExternalLaunchResult.Opened))
        assertNull(hexExternalOpenFeedback(link, ExternalLaunchResult.Rejected))
    }

    @Test
    fun eachFailure_hasItsToast() {
        assertEquals(
            HexExternalOpenFeedback(R.string.external_no_handler_link, copyable = LINK),
            hexExternalOpenFeedback(link, ExternalLaunchResult.NoHandler(LINK)),
        )
        assertEquals(
            HexExternalOpenFeedback(R.string.external_link_blocked, copyable = LINK),
            hexExternalOpenFeedback(ExternalTarget.Web(LINK), ExternalLaunchResult.Blocked(LINK)),
        )
        assertEquals(
            HexExternalOpenFeedback(R.string.external_settings_failed),
            hexExternalOpenFeedback(ExternalTarget.AppSettings, ExternalLaunchResult.NoHandler(null)),
        )
        assertEquals(
            HexExternalOpenFeedback(R.string.external_no_app_action),
            hexExternalOpenFeedback(ExternalTarget.Share(Intent(), "Share results"), ExternalLaunchResult.NoHandler(null)),
        )
    }

    @Test
    fun failedOpen_showsTheToast_andCopyWritesTheLink() {
        result = ExternalLaunchResult.NoHandler(LINK)
        assertEquals(result, opener.open(link))
        assertEquals(HexExternalOpenFeedback(R.string.external_no_handler_link, copyable = LINK), opener.feedback)

        opener.copyLink()
        assertEquals(listOf(LINK), copied)

        opener.dismissed()
        assertNull(opener.feedback)
    }

    @Test
    fun quiet_showsNothing() {
        result = ExternalLaunchResult.NoHandler(LINK)
        assertEquals(result, opener.open(link, quiet = true))
        assertNull(opener.feedback)
    }

    @Test
    fun launchForResult_withNoApp_showsTheToastWithoutAnAction() {
        assertEquals(ExternalLaunchResult.Opened, opener.launchForResult {})
        assertNull(opener.feedback)

        val result = opener.launchForResult { throw ActivityNotFoundException() }
        assertEquals(ExternalLaunchResult.NoHandler(copyable = null), result)
        assertEquals(HexExternalOpenFeedback(R.string.external_no_app_action), opener.feedback)
        assertEquals(listOf(ExternalLaunchFailure("activity_result", "no_handler")), failures)
    }

    @Test
    fun launchForResult_quiet_showsNothing() {
        opener.launchForResult(quiet = true) { throw ActivityNotFoundException() }
        assertNull(opener.feedback)
    }

    private companion object {
        const val LINK = "https://example.com/page"
    }
}
