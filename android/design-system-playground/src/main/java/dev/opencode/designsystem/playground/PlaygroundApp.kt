package dev.opencode.designsystem.playground

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.playground.foundations.FoundationsPage
import dev.opencode.designsystem.playground.screens.ScreenCompare
import dev.opencode.designsystem.playground.screens.ScreenPage
import dev.opencode.designsystem.playground.screens.ScreensList
import dev.opencode.designsystem.playground.screens.sampleScreen
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme

@Composable
fun PlaygroundApp(
    library: DSLibrary,
    start: PlaygroundStart,
) {
    var styleId by rememberSaveable { mutableStateOf(start.styleId) }
    var themeId by rememberSaveable { mutableStateOf(start.themeId) }
    var mode by rememberSaveable { mutableStateOf(start.mode) }
    // Routes joined by spaces: ids have none, and a plain string saves itself.
    var history by rememberSaveable { mutableStateOf(PlaygroundPage.parse(start.page).route) }

    val dark =
        when (mode) {
            PlaygroundMode.Light -> false
            PlaygroundMode.Dark -> true
            PlaygroundMode.System -> isSystemInDarkTheme()
        }
    val page = remember(history) { PlaygroundPage.parse(history.substringAfterLast(' ')) }
    val open: (PlaygroundPage) -> Unit = { history += " ${it.route}" }
    val back = { history = history.substringBeforeLast(' ', PlaygroundPage.Area(PlaygroundArea.Components).route) }

    BackHandler(enabled = ' ' in history, onBack = back)
    SystemBarIcons(dark)

    DSTheme(library.style(styleId), themeId, dark) {
        if (page is PlaygroundPage.Screen) {
            // A sample screen is the whole window, so its own bars meet the real system bars.
            key(history) { ScreenPage(page.id, onBack = back) }
        } else {
            // A new page starts at its top.
            key(history) {
                val scroll = rememberScrollState()
                val scrolled by remember { derivedStateOf { scroll.value > 0 } }
                DSScreenScaffold(
                    topBar = {
                        PlaygroundTopBar(
                            title = page.title(library),
                            library = library,
                            mode = mode,
                            scrolled = scrolled,
                            onBack = back.takeIf { page !is PlaygroundPage.Area },
                            onStyle = { styleId = it },
                            onTheme = { themeId = it },
                            onMode = { mode = it },
                        )
                    },
                    bottomBar =
                        (page as? PlaygroundPage.Area)?.let { shown ->
                            { AreaBar(shown.area) { history = PlaygroundPage.Area(it).route } }
                        },
                    // A comparison scrolls both ways by itself.
                    scrolls = !page.compares,
                    scroll = scroll,
                ) { PageContent(page, library, open) }
            }
        }
    }
}

@Composable
private fun PageContent(
    page: PlaygroundPage,
    library: DSLibrary,
    open: (PlaygroundPage) -> Unit,
) {
    when (page) {
        is PlaygroundPage.Area ->
            when (page.area) {
                PlaygroundArea.Foundations -> FoundationsPage()
                PlaygroundArea.Components -> ComponentsList(library, open)
                PlaygroundArea.Screens -> ScreensList(open)
            }
        is PlaygroundPage.Component -> ComponentPage(page.id, library, open)
        is PlaygroundPage.Compare -> ComparePage(page.id, library)
        is PlaygroundPage.CompareScreen -> ScreenCompare(page.id, library)
        is PlaygroundPage.Screen -> Unit
    }
}

private val PlaygroundPage.compares: Boolean get() = this is PlaygroundPage.Compare || this is PlaygroundPage.CompareScreen

private fun PlaygroundPage.title(library: DSLibrary): String =
    when (this) {
        is PlaygroundPage.Area -> area.title
        is PlaygroundPage.Component -> library.catalog.component(id)?.title ?: id
        is PlaygroundPage.Compare -> "Compare " + (id?.let { library.catalog.component(it)?.title } ?: "styles")
        is PlaygroundPage.CompareScreen -> "Compare " + (sampleScreen(id)?.title ?: id)
        is PlaygroundPage.Screen -> id
    }

/** Status and navigation bar icons that read on the playground's own light or dark. */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(window, dark) {
        with(WindowCompat.getInsetsController(window, window.decorView)) {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}
