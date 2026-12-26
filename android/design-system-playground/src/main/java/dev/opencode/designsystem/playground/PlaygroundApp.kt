package dev.opencode.designsystem.playground

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.playground.foundations.FoundationsPage
import dev.opencode.designsystem.playground.screens.SamplePage
import dev.opencode.designsystem.playground.screens.ScreenCompare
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
    val places = rememberSaveableStateHolder()

    val dark =
        when (mode) {
            PlaygroundMode.Light -> false
            PlaygroundMode.Dark -> true
            PlaygroundMode.System -> isSystemInDarkTheme()
        }
    val look =
        PlaygroundLook(
            library = library,
            style = library.style(styleId),
            themeId = themeId,
            dark = dark,
            onStyle = { styleId = it },
            onTheme = { themeId = it },
            onDark = { mode = if (it) PlaygroundMode.Dark else PlaygroundMode.Light },
        )
    val page = remember(history) { PlaygroundPage.parse(history.substringAfterLast(' ')) }
    val open: (PlaygroundPage) -> Unit = { history += " ${it.route}" }
    val back = {
        places.removeState(history)
        history = history.substringBeforeLast(' ', PlaygroundPage.Area(PlaygroundArea.Components).route)
    }

    BackHandler(enabled = ' ' in history, onBack = back)
    SystemBarIcons(dark)

    // Nothing below is keyed by the look, so a change of style, theme or mode keeps what a person did.
    DSTheme(look.style, themeId, dark) {
        if (page is PlaygroundPage.Screen) {
            key(history) { SamplePage(page.id, look, bare = start.bare, onBack = back) }
        } else {
            places.SaveableStateProvider(history) {
                key(history) {
                    ListedPage(page, look, open, back.takeIf { page !is PlaygroundPage.Area }) {
                        history = PlaygroundPage.Area(it).route
                    }
                }
            }
        }
    }
}

/** A page of the playground itself, in its own frame. */
@Composable
private fun ListedPage(
    page: PlaygroundPage,
    look: PlaygroundLook,
    open: (PlaygroundPage) -> Unit,
    onBack: (() -> Unit)?,
    onArea: (PlaygroundArea) -> Unit,
) {
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    val keeper = rememberScrollKeeper(scroll, look.key)
    DSScreenScaffold(
        topBar = { PlaygroundTopBar(page.title, look, ruled = scrolled || page.compares, onBack = onBack) },
        bottomBar = (page as? PlaygroundPage.Area)?.let { shown -> { AreaBar(shown.area, onArea) } },
        // A comparison scrolls by itself.
        scrolls = !page.compares,
        scroll = scroll,
    ) {
        CompositionLocalProvider(LocalScrollKeeper provides keeper) { PageContent(page, look, open) }
    }
}

@Composable
private fun PageContent(
    page: PlaygroundPage,
    look: PlaygroundLook,
    open: (PlaygroundPage) -> Unit,
) {
    val library = look.library
    when (page) {
        is PlaygroundPage.Area ->
            when (page.area) {
                PlaygroundArea.Foundations -> FoundationsPage()
                PlaygroundArea.Components -> ComponentsList(library, open)
                PlaygroundArea.Screens -> ScreensList(open)
                PlaygroundArea.Compare -> ComparePage(null, look)
            }
        is PlaygroundPage.Component -> ComponentPage(page.id, library, open)
        is PlaygroundPage.Compare -> ComparePage(page.id, look)
        is PlaygroundPage.CompareScreen -> ScreenCompare(page.id, library)
        is PlaygroundPage.Screen -> Unit
    }
}

private val PlaygroundPage.compares: Boolean
    get() = this is PlaygroundPage.Compare || this is PlaygroundPage.CompareScreen || this == PlaygroundPage.Area(PlaygroundArea.Compare)

/** What the top bar says. A component's page has its title in the page, where there is room for a long one. */
private val PlaygroundPage.title: String?
    get() =
        when (this) {
            is PlaygroundPage.Area -> area.title
            is PlaygroundPage.Compare -> PlaygroundArea.Compare.title
            is PlaygroundPage.CompareScreen -> sampleScreen(id)?.title ?: id
            is PlaygroundPage.Component, is PlaygroundPage.Screen -> null
        }

/** Status and navigation bar icons that read on the playground's own light or dark. */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    // Set before the page below, so a sample screen with a wash can choose its own.
    DisposableEffect(window, dark) {
        with(WindowCompat.getInsetsController(window, window.decorView)) {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        onDispose {}
    }
}
