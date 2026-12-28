package dev.opencode.designsystem.playground

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import dev.opencode.designsystem.spec.DSLibrary

/**
 * Opens on a page and look given as string extras: `style`, `theme`, `mode` (light, dark, system) and `page` (see
 * [PlaygroundPage.parse]). The boolean extra `bare` leaves the playground's controls off a sample screen.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val library = DSLibrary.load(this)
        val screens = ScreenFile.load(this, library)
        val memory = PlaygroundMemory(this)
        val bare = intent.getBooleanExtra("bare", false)
        setContent {
            // Captures start from nothing and leave nothing.
            val start = remember { playgroundStart(library, screens, if (bare) Left() else memory.read(), bare, intent::getStringExtra) }
            PlaygroundApp(library, screens, start) { if (!bare) memory.write(it) }
        }
    }
}
