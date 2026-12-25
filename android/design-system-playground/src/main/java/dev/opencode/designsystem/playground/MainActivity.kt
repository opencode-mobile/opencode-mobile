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
        setContent {
            val start =
                remember {
                    PlaygroundStart(
                        styleId = library.style(intent.getStringExtra("style")).id,
                        themeId = intent.getStringExtra("theme"),
                        mode = PlaygroundMode.entries.firstOrNull { it.id == intent.getStringExtra("mode") } ?: PlaygroundMode.System,
                        page = intent.getStringExtra("page").orEmpty(),
                        bare = intent.getBooleanExtra("bare", false),
                    )
                }
            PlaygroundApp(library, start)
        }
    }
}
