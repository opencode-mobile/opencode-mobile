package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.LinkRow
import dev.opencode.designsystem.playground.PlaygroundLook
import dev.opencode.designsystem.playground.PlaygroundPage
import dev.opencode.designsystem.playground.ScreenGroup
import dev.opencode.designsystem.playground.ScreenSpec
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolMenu
import dev.opencode.designsystem.playground.tool.ToolRow
import dev.opencode.designsystem.playground.tool.ToolSays
import dev.opencode.designsystem.playground.tool.ToolScroll
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.ToolType
import dev.opencode.designsystem.playground.tool.toolSides

/** How a sample screen is shown: which [overlay] is open, and whether it is [framed] inside a page. */
class SampleScreenPlace(
    val onBack: () -> Unit = {},
    val overlay: String? = null,
    val framed: Boolean = false,
)

/**
 * A screen of `shared/design-system/screens.md`, composed only of library components. Opens as `screen:<id>`.
 * Its title, its group and its forms are in `screens.json`.
 */
class SampleScreen(
    val id: String,
    val summary: String,
    val content: @Composable (SampleScreenPlace) -> Unit,
)

/** Add a sample screen here, or in the list of its app; keep the code in files of its own in this folder. */
val SampleScreens: List<SampleScreen> =
    listOf(
        SampleScreen("signIn", "A form with an error, a notice and two ways in") { SignInScreen() },
        SampleScreen("home", "The first tab: search, filters, cards and a list") { HomeScreen(it) },
        SampleScreen("route", "One walk: a picture, numbers, stops and details") { RouteScreen(it) },
        SampleScreen("stats", "Numbers, charts, progress and an empty part") { StatsScreen(it) },
        SampleScreen("guide", "One long text with everything a text can hold") { GuideScreen(it) },
        SampleScreen("walks", "A long table with more columns than fit") { WalksScreen(it) },
        SampleScreen("plan", "A day, a time and stops to put in order") { PlanWalkScreen(it) },
        SampleScreen("settings", "Every kind of control on one page") { SettingsScreen(it) },
        SampleScreen("offline", "Rows to swipe and to hold, in a page to pull") { OfflineScreen(it) },
        SampleScreen("photos", "A grid of pictures that open one by one") { PhotosScreen(it) },
        SampleScreen("verify", "One field for a code sent by email") { VerifyScreen(it) },
        SampleScreen("saved", "A list and its page, side by side or one at a time") { SavedScreen(it) },
        SampleScreen("overlays", "The route screen with one overlay open") { OverlaysScreen(it) },
        SampleScreen("refLinear", "Made for Linear, dark: dense rows under pill tabs") {
            RefLinearScreen(it.onBack)
        },
        SampleScreen("refSpotify", "Made for Spotify, dark: a cover, round actions, chips and tracks") {
            RefSpotifyScreen()
        },
        SampleScreen("refWise", "Made for Wise, light: one card, three actions and a floating bar") {
            RefWiseScreen()
        },
        SampleScreen("refHex", "Made for Hex, light: one large sentence between two quiet bars") {
            RefHexScreen(it)
        },
        SampleScreen("refSpotifySearch", "Made for Spotify, dark: artists to follow and rows that scroll") {
            RefSpotifySearchScreen(it.onBack)
        },
        SampleScreen("refSpotifyHome", "Made for Spotify, dark: picture tiles and a mini player") {
            RefSpotifyHomeScreen()
        },
        SampleScreen("refLinearReviews", "Made for Linear, dark: groups of one-line rows with their age") {
            RefLinearReviewsScreen()
        },
        SampleScreen("refLinearIssues", "Made for Linear, dark: short groups under a tab with a filter") {
            RefLinearIssuesScreen()
        },
        SampleScreen("refLinearInbox", "Made for Linear, dark: updates in two lines, one swiped open") {
            RefLinearInboxScreen(it)
        },
        SampleScreen("refWiseRecipients", "Made for Wise, dark: people, and a notice at the foot") {
            RefWiseRecipientsScreen()
        },
        SampleScreen("refWiseHome", "Made for Wise, dark: a balance, account cards and an offer") {
            RefWiseHomeScreen()
        },
        SampleScreen("refWiseCurrency", "Made for Wise, light: one choice from a long list") {
            RefWiseCurrencyScreen(it)
        },
        SampleScreen("refLinearHome", "Made for Linear, dark: the places of a crew in a tree") {
            RefLinearHomeScreen()
        },
        SampleScreen("refWiseInterest", "Made for Wise, light: an amount over a chart of months") {
            RefWiseInterestScreen(it)
        },
    ) + linearScreens + spotifyScreens + boltScreens + tradeRepublicScreens + wiseScreens + redditScreens + zalandoScreens

fun sampleScreen(id: String): SampleScreen? = SampleScreens.firstOrNull { it.id == id }

/** The screens of one group, and the choice of the group: a list beside them, or a Select over them where that has no room. */
@Composable
internal fun ScreensPage(
    look: PlaygroundLook,
    group: ScreenGroup,
    onGroup: (ScreenGroup) -> Unit,
    open: (PlaygroundPage) -> Unit,
) {
    var said by remember { mutableStateOf("") }
    val choose = { chosen: ScreenGroup ->
        onGroup(chosen)
        val style = look.library.styles.firstOrNull { it.id == chosen.id }
        said = chosen.spoken + style?.let { ", shown in ${it.name}" }.orEmpty()
    }
    ToolSays(said)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val beside = maxWidth >= WIDE_FORM
        Row(Modifier.fillMaxSize()) {
            if (beside) {
                ToolScroll(rememberScrollState(), hasBar = true, Modifier.width(GROUPS_WIDTH)) {
                    Column(Modifier.padding(top = 16.dp).selectableGroup().semantics { contentDescription = SCREENS_OF }) {
                        look.screens.groups.forEach {
                            LinkRow(it.name, count = it.screens.size, isChosen = it.id == group.id, spoken = it.spoken) { choose(it) }
                        }
                    }
                }
            }
            val scroll = rememberScrollState()
            LaunchedEffect(group.id) { if (scroll.value > 0) scroll.scrollTo(0) }
            ToolScroll(scroll, hasBar = true, Modifier.weight(1f)) {
                if (!beside) {
                    ToolRow(Modifier.toolSides().padding(top = 16.dp), gap = 8.dp) {
                        // The menu has the same words for its name.
                        ToolText(SCREENS_OF, Modifier.clearAndSetSemantics {}, color = Tool.colors.faint)
                        val groups = look.screens.groups
                        ToolMenu(
                            name = SCREENS_OF,
                            options = groups.map { it.label },
                            chosen = groups.indexOfFirst { it.id == group.id },
                            onChoose = { choose(groups[it]) },
                            framed = true,
                            spoken = groups.map { it.spoken },
                        )
                    }
                }
                Column(Modifier.padding(top = 16.dp)) {
                    group.drawn.forEach { spec -> ScreenRow(spec, sampleScreen(spec.id)?.summary.orEmpty(), wide = beside, open) }
                }
                group.note?.let { ToolText(it, Modifier.toolSides().padding(top = 16.dp), ToolType.body, Tool.colors.muted) }
            }
        }
    }
}

@Composable
private fun ScreenRow(
    screen: ScreenSpec,
    summary: String,
    wide: Boolean,
    open: (PlaygroundPage) -> Unit,
) {
    val note = "\nIts wide form needs a window at least 840 units wide".takeIf { screen.wide && !wide }
    LinkRow(screen.title, summary = summary + note.orEmpty(), tag = "Wide".takeIf { screen.wide }) {
        open(PlaygroundPage.Screen(screen.id))
    }
}

private const val SCREENS_OF = "Screens of"
private val GROUPS_WIDTH = 280.dp

/** From here on a screen with a wide form shows it, and the groups stand beside their screens. */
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
