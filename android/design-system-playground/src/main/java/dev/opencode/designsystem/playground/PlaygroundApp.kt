package dev.opencode.designsystem.playground

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import dev.opencode.designsystem.playground.foundations.FoundationsPage
import dev.opencode.designsystem.playground.screens.ScreenPage
import dev.opencode.designsystem.playground.screens.ScreensList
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
    var showLook by rememberSaveable { mutableStateOf(false) }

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
        Box(Modifier.fillMaxSize().background(DSTheme.colors.bg)) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                PlaygroundTopBar(
                    title = page.title(library),
                    onBack = back.takeIf { page !is PlaygroundPage.Area },
                    onLook = { showLook = !showLook },
                )
                StylePicker(library, onStyle = { styleId = it })
                if (showLook) LookPicker(mode, onTheme = { themeId = it }, onMode = { mode = it })
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    // A new page starts at its top.
                    key(history) { PageContent(page, library, open) }
                }
                if (page is PlaygroundPage.Area) AreaBar(page.area) { history = PlaygroundPage.Area(it).route }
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
        is PlaygroundPage.Screen -> ScreenPage(page.id)
    }
}

private fun PlaygroundPage.title(library: DSLibrary): String =
    when (this) {
        is PlaygroundPage.Area -> area.title
        is PlaygroundPage.Component -> library.catalog.component(id)?.title ?: id
        is PlaygroundPage.Compare -> "Compare " + (id?.let { library.catalog.component(it)?.title } ?: "styles")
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
