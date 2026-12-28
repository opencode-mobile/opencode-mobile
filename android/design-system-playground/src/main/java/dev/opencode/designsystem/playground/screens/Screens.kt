package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.layout.dsPageScroll
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.ColumnHead
import dev.opencode.designsystem.playground.GroupLabel
import dev.opencode.designsystem.playground.LinkRow
import dev.opencode.designsystem.playground.PlaygroundLook
import dev.opencode.designsystem.playground.PlaygroundPage
import dev.opencode.designsystem.playground.pages.ChromeFrame
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.toolSides
import dev.opencode.designsystem.theme.DSTheme

/** How a sample screen is shown: which [overlay] is open, and whether it is [framed] inside a page. */
class SampleScreenPlace(
    val onBack: () -> Unit = {},
    val overlay: String? = null,
    val framed: Boolean = false,
)

/**
 * A screen of `shared/design-system/screens.md`, composed only of library components. Opens as `screen:<id>`.
 * A [reference] screen follows a real app's layout, to test how close a style comes to it.
 */
class SampleScreen(
    val id: String,
    val title: String,
    val summary: String,
    val reference: Boolean = false,
    /** Whether it has a second form for a wide window. The others are drawn as wide as a phone in any window. */
    val wide: Boolean = false,
    val content: @Composable (SampleScreenPlace) -> Unit,
)

/** Add a sample screen here; keep each one's code in its own file in this folder. */
val SampleScreens: List<SampleScreen> =
    listOf(
        SampleScreen("signIn", "Sign in", "A form with an error, a notice and two ways in") { SignInScreen() },
        SampleScreen("home", "Routes", "The first tab: search, filters, cards and a list") { HomeScreen(it) },
        SampleScreen("route", "Route detail", "One walk: a picture, numbers, stops and details") { RouteScreen(it) },
        SampleScreen("stats", "Stats", "Numbers, charts, progress and an empty part") { StatsScreen(it) },
        SampleScreen("guide", "Guide", "One long text with everything a text can hold") { GuideScreen(it) },
        SampleScreen("walks", "Walk log", "A long table with more columns than fit") { WalksScreen(it) },
        SampleScreen("plan", "Plan a walk", "A day, a time and stops to put in order") { PlanWalkScreen(it) },
        SampleScreen("settings", "Settings", "Every kind of control on one page") { SettingsScreen(it) },
        SampleScreen("offline", "Offline maps", "Rows to swipe and to hold, in a page to pull") { OfflineScreen(it) },
        SampleScreen("photos", "Photos", "A grid of pictures that open one by one") { PhotosScreen(it) },
        SampleScreen("verify", "Enter a code", "One field for a code sent by email") { VerifyScreen(it) },
        SampleScreen("saved", "Saved", "A list and its page, side by side or one at a time", wide = true) { SavedScreen(it) },
        SampleScreen("overlays", "Overlays", "The route screen with one overlay open") { OverlaysScreen(it) },
        SampleScreen("refLinear", "Project page", "Made for Linear, dark: dense rows under pill tabs", reference = true) {
            RefLinearScreen(it.onBack)
        },
        SampleScreen("refSpotify", "Playlist", "Made for Spotify, dark: a cover, round actions, chips and tracks", reference = true) {
            RefSpotifyScreen()
        },
        SampleScreen("refWise", "Cards", "Made for Wise, light: one card, three actions and a floating bar", reference = true) {
            RefWiseScreen()
        },
        SampleScreen("refHex", "Talk", "Made for Hex, light: one large sentence between two quiet bars", reference = true) {
            RefHexScreen(it)
        },
        SampleScreen(
            "refSpotifySearch",
            "Search results",
            "Made for Spotify, dark: artists to follow and rows that scroll",
            reference = true,
        ) {
            RefSpotifySearchScreen(it.onBack)
        },
        SampleScreen("refSpotifyHome", "Music home", "Made for Spotify, dark: picture tiles and a mini player", reference = true) {
            RefSpotifyHomeScreen()
        },
        SampleScreen("refLinearReviews", "Reviews", "Made for Linear, dark: groups of one-line rows with their age", reference = true) {
            RefLinearReviewsScreen()
        },
        SampleScreen("refLinearIssues", "My issues", "Made for Linear, dark: short groups under a tab with a filter", reference = true) {
            RefLinearIssuesScreen()
        },
        SampleScreen(
            "refLinearInbox",
            "Inbox",
            "Made for Linear, dark: updates in two lines, one swiped open",
            reference = true,
            wide = true,
        ) {
            RefLinearInboxScreen(it)
        },
        SampleScreen("refWiseRecipients", "Recipients", "Made for Wise, dark: people, and a notice at the foot", reference = true) {
            RefWiseRecipientsScreen()
        },
        SampleScreen("refWiseHome", "Money home", "Made for Wise, dark: a balance, account cards and an offer", reference = true) {
            RefWiseHomeScreen()
        },
        SampleScreen("refWiseCurrency", "Choose a currency", "Made for Wise, light: one choice from a long list", reference = true) {
            RefWiseCurrencyScreen(it)
        },
        SampleScreen("refLinearHome", "Teams", "Made for Linear, dark: the places of a team in a tree", reference = true) {
            RefLinearHomeScreen()
        },
        SampleScreen("refWiseInterest", "Interest", "Made for Wise, light: an amount over a chart of months", reference = true) {
            RefWiseInterestScreen(it)
        },
    )

fun sampleScreen(id: String): SampleScreen? = SampleScreens.firstOrNull { it.id == id }

@Composable
internal fun ScreensList(open: (PlaygroundPage) -> Unit) {
    val (reference, samples) = SampleScreens.partition { it.reference }
    GroupLabel("Sample screens")
    samples.forEach { ScreenRow(it, open) }
    GroupLabel("Reference screens")
    reference.forEach { ScreenRow(it, open) }
    GroupLabel("In every style")
    SampleScreens.forEach { screen -> LinkRow(screen.title) { open(PlaygroundPage.CompareScreen(screen.id)) } }
}

@Composable
private fun ScreenRow(
    screen: SampleScreen,
    open: (PlaygroundPage) -> Unit,
) {
    val window =
        with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.width
                .toDp()
        }
    val note = "\nIts wide form needs a window at least 840 units wide".takeIf { screen.wide && window < WIDE_FORM }
    LinkRow(screen.title, summary = screen.summary + note.orEmpty(), tag = "Wide".takeIf { screen.wide }) {
        open(PlaygroundPage.Screen(screen.id))
    }
}

/** From here on a screen with a wide form shows it. */
private val WIDE_FORM = 840.dp

/** The screen of [route] by itself, with what a person did on it in [state]. */
@Composable
internal fun ScreenPage(
    route: String,
    state: SampleState,
    onBack: () -> Unit,
) {
    val screen = sampleScreen(route.substringBefore(':'))
    if (screen == null) {
        DSScreenScaffold { DSText("No sample screen \"$route\".") }
    } else {
        val place = SampleScreenPlace(onBack, overlay = route.substringAfter(':', "").ifEmpty { null })
        key(state.round) { CompositionLocalProvider(LocalSampleState provides state) { screen.content(place) } }
    }
}

/** One sample screen in every style, the selected one first. A phone's frame is its stage. */
@Composable
internal fun ScreenCompare(
    id: String,
    look: PlaygroundLook,
) {
    val screen = sampleScreen(id)
    if (screen == null) {
        ToolText("No sample screen \"$id\".", Modifier.toolSides().padding(top = 24.dp), color = Tool.colors.danger)
        return
    }
    Row(
        Modifier
            .fillMaxSize()
            .dsPageScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Tool.margin, vertical = 12.dp),
        Arrangement.spacedBy(COLUMN_GAP),
    ) {
        (listOf(look.style) + (look.library.styles - look.style)).forEach { style ->
            // The chosen style comes first, and what was done in a column goes with its style.
            key(style.id) {
                Column(Modifier.width(COLUMN)) {
                    ColumnHead(style, look)
                    DSTheme(style, look.theme(style).id, look.dark) {
                        ChromeFrame(height = SCREEN_HEIGHT, page = {}) {
                            CompositionLocalProvider(LocalSampleState provides remember { SampleState() }) {
                                screen.content(SampleScreenPlace(framed = true))
                            }
                        }
                    }
                }
            }
        }
    }
}

// A phone-sized frame, the same in every style so the frames line up.
private val COLUMN = 352.dp
private val COLUMN_GAP = 24.dp
private val SCREEN_HEIGHT = 760.dp
