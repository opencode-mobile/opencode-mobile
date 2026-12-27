package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.LinkRow
import dev.opencode.designsystem.playground.PageColumn
import dev.opencode.designsystem.playground.PlaygroundPage
import dev.opencode.designsystem.playground.pages.ChromeFrame
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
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
fun ScreensList(open: (PlaygroundPage) -> Unit) {
    PageColumn {
        val (reference, samples) = SampleScreens.partition { it.reference }
        DSListGroup {
            samples.forEach { screen ->
                row(screen.id) { ScreenRow(screen, open) }
            }
        }
        DSListGroup(header = "Reference screens") {
            reference.forEach { screen ->
                row(screen.id) { ScreenRow(screen, open) }
            }
        }
        DSListGroup(header = "In every style") {
            SampleScreens.forEach { screen ->
                row(screen.id) { LinkRow(screen.title, "Side by side") { open(PlaygroundPage.CompareScreen(screen.id)) } }
            }
        }
    }
}

@Composable
private fun ScreenRow(
    screen: SampleScreen,
    open: (PlaygroundPage) -> Unit,
) {
    val show = { open(PlaygroundPage.Screen(screen.id)) }
    if (!screen.wide) {
        LinkRow(screen.title, screen.summary, onClick = show)
        return
    }
    val window =
        with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.width
                .toDp()
        }
    Column {
        DSListItem(
            title = screen.title,
            subtitle = screen.summary,
            lines = DSListItemLines.two,
            trailing = DSListItemTrailing.badge,
            trailingContent = {
                Row(Modifier, Arrangement.spacedBy(DSTheme.space.sm), Alignment.CenterVertically) {
                    DSTag("Wide")
                    DSIcon(DSGlyph.chevronRight, size = DSIconSize.small, tone = DSIconTone.muted)
                }
            },
            onClick = show,
        )
        if (window < WIDE_FORM) {
            DSText(
                "Its wide form needs a window at least 840 units wide",
                Modifier.padding(horizontal = DSTheme.space.lg).padding(bottom = DSTheme.space.md),
                role = DSTextRole.caption,
                tone = DSTextTone.muted,
            )
        }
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

/** One sample screen in every style, the selected one first. */
@Composable
fun ScreenCompare(
    id: String,
    library: DSLibrary,
) {
    val screen = sampleScreen(id)
    if (screen == null) {
        DSText("No sample screen \"$id\".")
        return
    }
    val current = DSTheme.style
    val currentTheme = DSTheme.colorTheme.id
    val dark = DSTheme.isDark
    DSEdgeToEdge(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState()),
        ) {
            (listOf(current) + (library.styles - current)).forEach { style ->
                DSTheme(style, currentTheme.takeIf { style == current }, dark) {
                    Column(
                        modifier =
                            Modifier
                                .width(COLUMN)
                                .fillMaxHeight()
                                .background(DSTheme.colors.bg)
                                .padding(COLUMN_MARGIN),
                        verticalArrangement = Arrangement.spacedBy(DSTheme.space.md),
                    ) {
                        DSText(style.name, role = DSTextRole.overline, tone = DSTextTone.accent)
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

// A phone-sized frame and the room around it, the same in every style so the frames line up.
private val COLUMN = 392.dp
private val COLUMN_MARGIN = 20.dp
private val SCREEN_HEIGHT = 760.dp
