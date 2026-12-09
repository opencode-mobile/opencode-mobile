package dev.opencode.hexcode.app

import android.content.Intent
import dev.opencode.hexcode.R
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
    private val opener = ToastHexExternalOpener(launcher, copy = copied::add, onMain = { it() })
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

    private companion object {
        const val LINK = "https://example.com/page"
    }
}
