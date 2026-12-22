package dev.opencode.mobile.platform

import android.content.ActivityNotFoundException
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalLauncherTest {
    private val failures = mutableListOf<ExternalLaunchFailure>()
    private val started = mutableListOf<ExternalLaunchAttempt>()

    private fun plan(
        target: ExternalTarget,
        sdkInt: Int = 34,
    ) = ExternalLaunchPlanner.plan(target, PACKAGE, sdkInt)

    private fun launcher(
        sdkInt: Int = 34,
        start: (ExternalLaunchAttempt) -> Unit = {},
    ) = PlannedExternalLauncher(PACKAGE, sdkInt, failures::add) { attempt ->
        started += attempt
        start(attempt)
    }

    // Plan

    @Test
    fun web_plansOneViewOfTheLink() {
        val plan = plan(ExternalTarget.Web("  https://example.com/a?q=b|c d  "))
        assertEquals("web", plan?.kind)
        assertEquals(listOf(ExternalLaunchAttempt.View("https://example.com/a?q=b|c d")), plan?.attempts)
        assertEquals("https://example.com/a?q=b|c d", plan?.copyable)
    }

    @Test
    fun web_takesHttpInAnyCase() {
        listOf("http://192.0.2.1:4096/status", "HTTPS://Example.com").forEach { assertTrue(it, plan(ExternalTarget.Web(it)) != null) }
    }

    @Test
    fun web_rejectsOtherSchemesAndMalformedLinks() {
        listOf(
            "tel:+15555550100",
            "mailto:someone@example.com",
            "file:///etc/passwd",
            "intent://scan/#Intent;scheme=zxing;end",
            "javascript:alert(1)",
            "opencode-mobile://connect",
            "market://details?id=example",
            "example.com",
            "not a url",
            "https:",
            "",
            "   ",
        ).forEach { assertNull(it, plan(ExternalTarget.Web(it))) }
    }

    @Test
    fun systemLink_alsoTakesMailAndPhone() {
        listOf("https://example.com", "http://example.com", "mailto:someone@example.com", "tel:+15555550100").forEach {
            assertEquals(it, listOf(ExternalLaunchAttempt.View(it)), plan(ExternalTarget.SystemLink(it))?.attempts)
        }
        listOf("intent://scan/#Intent;end", "file:///etc/passwd", "javascript:alert(1)", "sms:+15555550100").forEach {
            assertNull(it, plan(ExternalTarget.SystemLink(it)))
        }
    }

    @Test
    fun storeListing_triesTheStoreAppThenTheWebPage() {
        val plan = plan(ExternalTarget.StoreListing("com.example.app"))
        assertEquals(
            listOf(
                ExternalLaunchAttempt.View("market://details?id=com.example.app"),
                ExternalLaunchAttempt.View("https://play.google.com/store/apps/details?id=com.example.app"),
            ),
            plan?.attempts,
        )
        assertEquals("https://play.google.com/store/apps/details?id=com.example.app", plan?.copyable)
    }

    @Test
    fun appSettings_opensThisAppsPage() {
        val plan = plan(ExternalTarget.AppSettings)
        assertEquals(
            listOf(ExternalLaunchAttempt.Settings(ExternalLaunchPlanner.ACTION_APP_SETTINGS, PACKAGE, packageUri = true)),
            plan?.attempts,
        )
        assertNull(plan?.copyable)
    }

    @Test
    fun notificationSettings_fallBackToAppSettings() {
        val appSettings = ExternalLaunchAttempt.Settings(ExternalLaunchPlanner.ACTION_APP_SETTINGS, PACKAGE, packageUri = true)
        assertEquals(
            listOf(
                ExternalLaunchAttempt.Settings(ExternalLaunchPlanner.ACTION_APP_NOTIFICATION_SETTINGS, PACKAGE, packageUri = false),
                appSettings,
            ),
            plan(ExternalTarget.AppNotificationSettings, sdkInt = 26)?.attempts,
        )
        assertEquals(listOf(appSettings), plan(ExternalTarget.AppNotificationSettings, sdkInt = 25)?.attempts)
    }

    @Test
    fun share_wrapsTheSendIntentInAChooser() {
        val send = Intent()
        val attempt = plan(ExternalTarget.Share(send, "Share report"))?.attempts?.single() as ExternalLaunchAttempt.Chooser
        assertTrue(attempt.send === send)
        assertEquals("Share report", attempt.title)
    }

    // Executor

    @Test
    fun open_reportsOpened() {
        assertEquals(ExternalLaunchResult.Opened, launcher().open(ExternalTarget.Web(LINK)))
        assertEquals(listOf(ExternalLaunchAttempt.View(LINK)), started)
        assertTrue(failures.isEmpty())
    }

    @Test
    fun open_withNoApp_reportsNoHandlerWithTheLinkToCopy() {
        val noBrowser = launcher { throw ActivityNotFoundException("No Activity found to handle Intent { dat=$LINK }") }
        val result = noBrowser.open(ExternalTarget.Web(LINK))
        assertEquals(ExternalLaunchResult.NoHandler(copyable = LINK), result)
        assertEquals(listOf(ExternalLaunchFailure("web", "no_handler")), failures)
    }

    @Test
    fun open_whenTheSystemRefuses_reportsBlocked() {
        val result = launcher { throw SecurityException("Permission Denial: $LINK") }.open(ExternalTarget.Web(LINK))
        assertEquals(ExternalLaunchResult.Blocked(copyable = LINK), result)
        assertEquals(listOf(ExternalLaunchFailure("web", "blocked")), failures)
    }

    @Test
    fun open_letsOtherExceptionsThrough() {
        val launcher = launcher { throw IllegalStateException("bug") }
        assertThrows(IllegalStateException::class.java) { launcher.open(ExternalTarget.Web(LINK)) }
        assertTrue(failures.isEmpty())
    }

    @Test
    fun open_rejectedTarget_startsNothingAndReportsItWithoutTheLink() {
        assertEquals(ExternalLaunchResult.Rejected, launcher().open(ExternalTarget.Web("intent://scan/#Intent;end")))
        assertEquals(ExternalLaunchResult.Rejected, launcher().open(ExternalTarget.SystemLink("sms:+15555550100")))
        assertTrue(started.isEmpty())
        assertEquals(listOf(ExternalLaunchFailure("web", "rejected"), ExternalLaunchFailure("system_link", "rejected")), failures)
    }

    @Test
    fun storeListing_fallsThroughToTheWebPage() {
        val result =
            launcher { attempt ->
                if ((attempt as ExternalLaunchAttempt.View).uri.startsWith("market:")) throw ActivityNotFoundException()
            }.open(ExternalTarget.StoreListing("com.example.app"))
        assertEquals(ExternalLaunchResult.Opened, result)
        assertEquals(2, started.size)
        assertTrue(failures.isEmpty())
    }

    @Test
    fun storeListing_failsOnlyWhenBothAttemptsFail() {
        val result = launcher { throw ActivityNotFoundException() }.open(ExternalTarget.StoreListing("com.example.app"))
        assertEquals(
            ExternalLaunchResult.NoHandler(copyable = "https://play.google.com/store/apps/details?id=com.example.app"),
            result,
        )
        assertEquals(listOf(ExternalLaunchFailure("store", "no_handler")), failures)
    }

    @Test
    fun notificationSettings_fallBackWhenThePageIsMissing() {
        val result =
            launcher { attempt ->
                if ((attempt as ExternalLaunchAttempt.Settings).action == ExternalLaunchPlanner.ACTION_APP_NOTIFICATION_SETTINGS) {
                    throw ActivityNotFoundException()
                }
            }.open(ExternalTarget.AppNotificationSettings)
        assertEquals(ExternalLaunchResult.Opened, result)
        assertTrue(failures.isEmpty())
    }

    @Test
    fun theLastFailureDecidesTheResult() {
        var first = true
        val result =
            launcher {
                if (first) {
                    first = false
                    throw SecurityException()
                }
                throw ActivityNotFoundException()
            }.open(ExternalTarget.AppNotificationSettings)
        assertEquals(ExternalLaunchResult.NoHandler(copyable = null), result)
    }

    @Test
    fun share_withNoApp_hasNothingToCopy() {
        val result = launcher { throw ActivityNotFoundException() }.open(ExternalTarget.Share(Intent(), "Share"))
        assertEquals(ExternalLaunchResult.NoHandler(copyable = null), result)
        assertEquals(listOf(ExternalLaunchFailure("share", "no_handler")), failures)
    }

    @Test
    fun failureRecord_neverCarriesTheLink() {
        val throwing = launcher { throw ActivityNotFoundException("No Activity found to handle Intent { dat=$LINK }") }
        listOf(
            ExternalTarget.Web(LINK),
            ExternalTarget.SystemLink("mailto:someone@example.com"),
            ExternalTarget.StoreListing("com.example.app"),
        ).forEach(throwing::open)
        assertEquals(3, failures.size)
        failures.forEach { failure ->
            val text = failure.toString()
            assertFalse(text, text.contains("example") || text.contains("://") || text.contains("mailto"))
        }
    }

    // Activity-result launches

    @Test
    fun guardedLaunch_reportsEachOutcome() {
        assertEquals(ExternalLaunchResult.Opened, GuardedLaunch.run(failures::add) {})
        assertEquals(ExternalLaunchResult.NoHandler(null), GuardedLaunch.run(failures::add) { throw ActivityNotFoundException() })
        assertEquals(ExternalLaunchResult.Blocked(null), GuardedLaunch.run(failures::add) { throw SecurityException() })
        assertEquals(
            listOf(ExternalLaunchFailure("activity_result", "no_handler"), ExternalLaunchFailure("activity_result", "blocked")),
            failures,
        )
        assertThrows(IllegalArgumentException::class.java) { GuardedLaunch.run(failures::add) { throw IllegalArgumentException() } }
    }

    private companion object {
        const val PACKAGE = "dev.opencode.example"
        const val LINK = "https://example.com/private/path"
    }
}
