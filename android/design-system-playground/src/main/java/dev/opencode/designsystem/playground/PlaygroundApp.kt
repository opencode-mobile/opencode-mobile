package dev.opencode.designsystem.playground

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import dev.opencode.designsystem.playground.foundations.FoundationsPage
import dev.opencode.designsystem.playground.screens.SamplePage
import dev.opencode.designsystem.playground.screens.ScreensPage
import dev.opencode.designsystem.playground.tool.BubblePlace
import dev.opencode.designsystem.playground.tool.ToolPage
import dev.opencode.designsystem.playground.tool.ToolScroll
import dev.opencode.designsystem.playground.tool.ToolTheme
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme

@Composable
internal fun PlaygroundApp(
    library: DSLibrary,
    screens: ScreenFile,
    start: PlaygroundStart,
    /** Hears what to start with the next time. */
    onLeft: (Left) -> Unit = {},
) {
    var styleId by rememberSaveable { mutableStateOf(start.styleId) }
    var themes by rememberSaveable(stateSaver = ThemeMemory.Saver) { mutableStateOf(start.themes.with(start.styleId, start.themeId)) }
    var group by rememberSaveable { mutableStateOf(start.group) }
    var bubble by rememberSaveable(stateSaver = BubblePlace.Saver) { mutableStateOf(start.bubble) }
    LaunchedEffect(styleId, themes, group, bubble) { onLeft(Left(styleId, themes, group, bubble)) }
    var mode by rememberSaveable { mutableStateOf(start.mode) }
    // Routes joined by spaces: ids have none, and a plain string saves itself.
    var history by rememberSaveable { mutableStateOf(PlaygroundPage.parse(start.page).route) }
    // The component that was on the screen last, which a swipe changes without a new page in the history.
    var seen by rememberSaveable { mutableStateOf("") }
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
            screens = screens,
            style = library.style(styleId),
            themes = themes,
            dark = dark,
            onStyle = { styleId = it },
            onTheme = { style, theme -> themes = themes.with(style, theme) },
            onDark = { mode = if (it) PlaygroundMode.Dark else PlaygroundMode.Light },
        )
    val page = remember(history) { PlaygroundPage.parse(history.substringAfterLast(' ')) }
    val open: (PlaygroundPage) -> Unit = { history += " ${it.route}" }
    val back = {
        places.removeState(history)
        history = history.substringBeforeLast(' ', page.area.route)
    }

    BackHandler(enabled = ' ' in history, onBack = back)
    SystemBarIcons(dark)

    // Nothing below is keyed by the look, so a change of style, theme or mode keeps what a person did. The tool reads its own look, and
    // the style is there for what lies on a stage.
    ToolTheme(dark) {
        DSTheme(look.style, look.theme(look.style).id, dark) {
            if (page is PlaygroundPage.Screen) {
                key(history) { SamplePage(page.id, look, bare = start.bare, bubble, { bubble = it }, onBack = back) }
            } else {
                places.SaveableStateProvider(history) {
                    key(history) {
                        val to = remember { history.substringBeforeLast(' ', page.area.route).substringAfterLast(' ') }
                        ListedPage(
                            page = page,
                            look = look,
                            open = open,
                            onBack = back.takeIf { page !is PlaygroundPage.Area },
                            backTo = PlaygroundPage.parse(to).name(library),
                            seen = seen,
                            onSeen = { seen = it },
                            group = screens.group(group),
                            onGroup = {
                                group = it.id
                                // Its screens open looking like the app they follow.
                                if (it.id != GENERIC) styleId = it.id
                            },
                        ) { history = PlaygroundPage.Area(it).route }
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
    backTo: String,
    seen: String,
    onSeen: (String) -> Unit,
    group: ScreenGroup,
    onGroup: (ScreenGroup) -> Unit,
    onArea: (PlaygroundArea) -> Unit,
) {
    val area = page as? PlaygroundPage.Area
    ToolPage(
        top = {
            val eyebrow = look.style.name.takeIf { area?.area == PlaygroundArea.Foundations }
            PlaygroundTopBar(page.title.takeIf { it != backTo || onBack == null }, look, onBack, eyebrow, backTo)
        },
        bottom = area?.let { { AreaBar(it.area, onArea) } },
    ) {
        when (page) {
            is PlaygroundPage.Area ->
                when (page.area) {
                    PlaygroundArea.Foundations -> KeptPage(look) { FoundationsPage(look) }
                    PlaygroundArea.Components -> ComponentsList(look.library, seen, open)
                    PlaygroundArea.Screens -> ScreensPage(look, group, onGroup, open)
                    PlaygroundArea.Compare -> ComparePage(null, look)
                }
            is PlaygroundPage.Component -> ComponentPager(page.id, look, onSeen, open)
            is PlaygroundPage.Compare -> ComparePage(page.id, look)
            is PlaygroundPage.Screen, is PlaygroundPage.ScreensOf -> Unit
        }
    }
}

/** A page of an area that scrolls and keeps its place when the style changes. */
@Composable
private fun KeptPage(
    look: PlaygroundLook,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    CompositionLocalProvider(LocalScrollKeeper provides rememberScrollKeeper(scroll, look.key)) {
        ToolScroll(scroll, hasBar = true, content = content)
    }
}

/** The area a page belongs to, where Back leads when the app was opened on it. */
private val PlaygroundPage.area: PlaygroundArea
    get() =
        when (this) {
            is PlaygroundPage.Area -> area
            is PlaygroundPage.Component -> PlaygroundArea.Components
            is PlaygroundPage.Compare -> PlaygroundArea.Compare
            is PlaygroundPage.ScreensOf, is PlaygroundPage.Screen -> PlaygroundArea.Screens
        }

private fun PlaygroundPage.name(library: DSLibrary): String =
    when (this) {
        is PlaygroundPage.Component -> library.catalog.component(id)?.title ?: "Back"
        else -> area.title
    }

/** What the top bar says. A component's page has its title in the page, where it turns with the page. */
private val PlaygroundPage.title: String?
    get() =
        when (this) {
            is PlaygroundPage.Area -> area.title
            is PlaygroundPage.Compare -> PlaygroundArea.Compare.title
            is PlaygroundPage.Component, is PlaygroundPage.Screen, is PlaygroundPage.ScreensOf -> null
        }

/** Status and navigation bar icons that read on the playground's own light or dark. */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val activity = LocalActivity.current ?: return
    // Set before the page below, so a sample screen with a wash can choose its own.
    DisposableEffect(activity, dark) {
        (activity as? MainActivity)?.isDark = dark
        with(WindowCompat.getInsetsController(activity.window, activity.window.decorView)) {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        onDispose {}
    }
}
