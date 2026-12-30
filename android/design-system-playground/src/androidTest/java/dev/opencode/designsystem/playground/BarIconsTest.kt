package dev.opencode.designsystem.playground

import android.content.Intent
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

/** The icons of the status bar stay readable when the window turns or changes size. */
class BarIconsTest {
    @Test
    fun theIconsKeepTheModeOfThePlayground() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (mode in listOf("dark", "light")) {
            val intent = Intent(context, MainActivity::class.java).putExtra("bare", true).putExtra("mode", mode)
            ActivityScenario.launch<MainActivity>(intent).use { scenario ->
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity { activity ->
                    val window = activity.window
                    window.decorView.dispatchConfigurationChanged(activity.resources.configuration)
                    assertEquals(
                        mode,
                        mode == "light",
                        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars,
                    )
                }
            }
        }
    }
}
