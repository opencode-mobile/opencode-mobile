package dev.opencode.mobile.evidence

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import dev.opencode.mobile.MainActivity
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.preferences.SessionChatDisplayPreferences
import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle
import dev.opencode.mobile.harness.seedConnectionProfile
import org.json.JSONObject
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * Captures the screens of `scripts/evidence/screens.json` in light and dark, against the store
 * screenshot fixture server. `scripts/evidence.sh` runs it; any other run skips it.
 * `ScreenEvidenceUITests` is the iOS counterpart.
 */
@RunWith(AndroidJUnit4::class)
class ScreenEvidenceTest {
    private class Step(
        val action: String,
        val target: String,
    )

    private class StepFailure(
        message: String,
    ) : Exception(message)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    @Test
    fun capture() {
        val encoded = InstrumentationRegistry.getArguments().getString("evidencePlan")
        assumeTrue("Run scripts/evidence.sh to capture screens.", encoded != null)
        val plan = JSONObject(String(Base64.decode(encoded, Base64.DEFAULT)))
        val out = checkNotNull(context.getExternalFilesDir("evidence"))
        seed(plan.getString("serverURL"), plan.getString("password"))

        // One screen that cannot be reached must not cost the others their images.
        val failures = mutableListOf<String>()
        val screens = plan.getJSONArray("screens")
        for (index in 0 until screens.length()) {
            val screen = screens.getJSONObject(index)
            val name = screen.getString("name")
            try {
                capture(name, stepsOf(screen), out)
            } catch (failure: StepFailure) {
                val shown = device.findObjects(By.text(Pattern.compile(".+"))).take(40).mapNotNull(::textOrNull)
                val message = "${failure.message}. On screen: ${shown.joinToString(" | ")}"
                File(out, "android-$name.error.txt").writeText(message)
                write(screenshot(), File(out, "android-$name-failed.png"))
                failures += "$name: $message"
            }
        }
        setDark(false)
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    private fun seed(
        serverUrl: String,
        password: String,
    ) {
        seedConnectionProfile(
            url = serverUrl,
            password = password,
            name = "Studio Mac",
            worktrees = WORKTREES,
            otherServers =
                listOf(
                    ConnectionProfile(
                        // Long enough to be shortened in a row.
                        baseUrl = "https://a1b2c3d4e5f6a7b8.home-server.tunnel.example.com",
                        username = "opencode",
                        password = password,
                        serverProtocol = ServerProtocol.V2,
                        id = "home-server",
                        name = "Home server",
                    ),
                ),
        )
        // A fresh install starts on Activity Card; the seeded profile would otherwise read as an existing install.
        SessionChatDisplayPreferences.updateTimelineStyle(SessionChatTimelineStyle.ActivityCard)
    }

    private fun stepsOf(screen: JSONObject): List<Step> {
        val steps = screen.getJSONArray("steps")
        return List(steps.length()) { index ->
            val step = steps.getJSONObject(index)
            Step(step.getString("action"), step.getString("target"))
        }
    }

    private fun capture(
        name: String,
        steps: List<Step>,
        out: File,
    ) {
        setDark(false)
        // A menu that gains a row as it opens can take the tap meant for the next one.
        try {
            open(steps)
        } catch (_: StepFailure) {
            open(steps)
        }
        write(settledScreenshot(), File(out, "android-$name-light.png"))
        setDark(true)
        // The activity restarts, and an open sheet does not always survive that.
        try {
            perform(steps.last(), RESTART_TIMEOUT_MS)
        } catch (_: StepFailure) {
            open(steps)
        }
        write(settledScreenshot(), File(out, "android-$name-dark.png"))
    }

    private fun open(steps: List<Step>) {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        steps.dropLast(2).forEach { perform(it) }
        steps.dropLast(1).lastOrNull()?.let { perform(it, before = steps.last().target) }
        perform(steps.last())
    }

    private fun setDark(dark: Boolean) {
        device.executeShellCommand("cmd uimode night ${if (dark) "yes" else "no"}")
    }

    /** [before] is the text that shows the next screen is up, so it must not be on this one. */
    private fun perform(
        step: Step,
        timeoutMs: Long = STEP_TIMEOUT_MS,
        before: String? = null,
    ) {
        // A long page takes many scrolls.
        val limitMs = if (step.action.startsWith("scroll")) SCROLL_TIMEOUT_MS else timeoutMs
        val deadline = SystemClock.uptimeMillis() + limitMs
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                val found = find(step.target)
                if (found != null && step.action != "tap") return
                if (found != null) {
                    if (before != null && find(before) != null) {
                        throw StepFailure("ready \"$before\" already shows before the tap on \"${step.target}\", pick another text")
                    }
                    // A menu that is still opening lets the tap through to the screen below.
                    val bounds = found.visibleBounds
                    SystemClock.sleep(TAP_SETTLE_MS)
                    if (find(step.target)?.visibleBounds == bounds) {
                        found.click()
                        return
                    }
                }
                if (step.action.startsWith("scroll")) closeKeyboard()
                when (step.action) {
                    "scroll" -> page()?.scroll(Direction.DOWN, SCROLL_FRACTION)
                    "scrollUp" -> page()?.scroll(Direction.UP, SCROLL_FRACTION)
                }
            } catch (_: StaleObjectException) {
                // The screen changed between finding and using the element; look again.
            }
            SystemClock.sleep(POLL_MS)
        }
        throw StepFailure("${step.action} \"${step.target}\" timed out")
    }

    /** A drag that starts on the keyboard scrolls nothing. */
    private fun closeKeyboard() {
        if ("mInputShown=true" in device.executeShellCommand("dumpsys input_method")) {
            device.pressBack()
            SystemClock.sleep(TAP_SETTLE_MS)
        }
    }

    /** The scrolling page: the tallest scrollable, not a chip row above it that scrolls sideways. */
    private fun page(): UiObject2? = device.findObjects(By.scrollable(true)).maxByOrNull { it.visibleBounds.height() }

    /** An element whose text or description is [target], else one whose text starts with it. */
    private fun find(target: String): UiObject2? {
        val selectors: List<BySelector> =
            listOf(By.text(target), By.desc(target), By.textStartsWith(target), By.descStartsWith(target))
        return selectors.firstNotNullOfOrNull(device::findObject)
    }

    private fun textOrNull(element: UiObject2): String? =
        try {
            element.text
        } catch (_: StaleObjectException) {
            null
        }

    /**
     * Waits for two equal screenshots in a row, so a transition or a loading state is over. A
     * screen that keeps moving, such as one with a running session, is taken as it is.
     */
    private fun settledScreenshot(): Bitmap {
        var last = screenshot()
        repeat(SETTLE_TRIES) {
            SystemClock.sleep(SETTLE_MS)
            val next = screenshot()
            if (next.sameAs(last)) return next
            last = next
        }
        return last
    }

    private fun screenshot(): Bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "No screenshot" }

    private fun write(
        bitmap: Bitmap,
        file: File,
    ) {
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not write ${file.name}" } }
    }

    private companion object {
        const val STEP_TIMEOUT_MS = 20_000L
        const val SCROLL_TIMEOUT_MS = 60_000L
        const val RESTART_TIMEOUT_MS = 3_000L
        const val POLL_MS = 100L
        const val TAP_SETTLE_MS = 250L
        const val SCROLL_FRACTION = 0.7f
        const val SETTLE_TRIES = 12
        const val SETTLE_MS = 250L

        // The fixture server's projects; iOS adds every project the server lists.
        val WORKTREES =
            listOf("opencode-mobile", "artifact-publisher", "web-app", "api-server").map { "/Users/example/Projects/$it" }
    }
}
