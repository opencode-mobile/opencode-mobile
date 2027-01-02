package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSSwipeAction
import dev.opencode.designsystem.components.actions.DSSwipeActions
import dev.opencode.designsystem.components.actions.DSSwipeActionsEdge
import dev.opencode.designsystem.components.actions.DSSwipeActionsState
import dev.opencode.designsystem.components.actions.DSSwipeActionsTone
import dev.opencode.designsystem.components.actions.rememberDSSwipeActionsState
import dev.opencode.designsystem.components.feedback.DSHeldPull
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSPullToRefresh
import dev.opencode.designsystem.components.feedback.DSStatusNotice
import dev.opencode.designsystem.components.feedback.DSStatusStack
import dev.opencode.designsystem.components.navigation.DSBreadcrumbs
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.overlays.DSInlineOverlays
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.Picture
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSSwipeActionsLook
import kotlinx.coroutines.delay

private val wide: (SpecimenProps) -> Boolean = { true }

// ---------- Swipe Actions ----------

internal val SwipePages: PageMap =
    mapOf(
        "swipeActions" to
            ComponentSample(wide, state = "revealed", extra = { SwipeBlocks() }, settings = { SwipeSettings() }) {
                HeldSwipe(it.variant("edge"), it.variant("tone"), it.state)
            },
    )

@Composable
private fun HeldSwipe(
    edge: DSSwipeActionsEdge = DSSwipeActionsEdge.trailing,
    tone: DSSwipeActionsTone = DSSwipeActionsTone.neutral,
    state: String = "revealed",
) {
    val glyph =
        when (tone) {
            DSSwipeActionsTone.neutral -> DSGlyph.more
            DSSwipeActionsTone.accent -> DSGlyph.bookmark
            DSSwipeActionsTone.success -> DSGlyph.check
            DSSwipeActionsTone.warning -> DSGlyph.clock
            DSSwipeActionsTone.danger -> DSGlyph.trash
        }
    val action = listOf(DSSwipeAction(glyph, if (tone == DSSwipeActionsTone.danger) "Delete" else "Keep", tone) {})
    val leads = edge == DSSwipeActionsEdge.leading
    HeldRow(
        leading = if (leads) action else emptyList(),
        trailing = if (leads) emptyList() else action,
        state = rememberDSSwipeActionsState(open = edge.takeIf { state != "resting" }, committed = state == "committed"),
    )
}

/** Stays open when the page scrolls or something else is pressed. */
@Composable
private fun HeldRow(
    leading: List<DSSwipeAction>,
    trailing: List<DSSwipeAction>,
    state: DSSwipeActionsState,
) = DSInlineOverlays { DSSwipeActions(leading = leading, trailing = trailing, fullSwipe = true, state = state) { SampleWalk() } }

/** Open, with the actions that have a glyph and one that has none. */
@Composable
internal fun LookedSwipe(look: DSSwipeActionsLook?) =
    DSInlineOverlays {
        DSSwipeActions(
            open = DSSwipeActionsEdge.trailing,
            onOpenChange = {},
            trailing = listOf(DSSwipeAction(null, "Remove", DSSwipeActionsTone.danger, "Remove from favourites") {}),
            look = look,
        ) { SampleWalk() }
    }

/** The page keeps which side is open. */
@Composable
private fun HeardSwipe() {
    var open by rememberSaveable { mutableStateOf<DSSwipeActionsEdge?>(null) }
    DSSwipeActions(open = open, onOpenChange = { open = it }, trailing = shareAndDelete) { SampleWalk() }
}

private val shareAndDelete =
    listOf(DSSwipeAction(DSGlyph.share, "Share") {}, DSSwipeAction(DSGlyph.trash, "Delete", DSSwipeActionsTone.danger) {})

@Composable
private fun SwipeBlocks() {
    Block("two actions") { HeldRow(emptyList(), shareAndDelete, rememberDSSwipeActionsState(DSSwipeActionsEdge.trailing)) }
    Block("no glyph") { LookedSwipe(null) }
    Block("try it") {
        WideSpecimen("open is the page's") { HeardSwipe() }
        WideSpecimen("both edges") {
            DSSwipeActions(
                leading = listOf(DSSwipeAction(DSGlyph.bookmark, "Keep", DSSwipeActionsTone.accent) {}),
                trailing = shareAndDelete,
                fullSwipe = true,
            ) { SampleWalk() }
        }
    }
}

@Composable
private fun SwipeSettings() {
    SettingSection("swipeActions", "fill") { HeldSwipe(tone = DSSwipeActionsTone.accent) }
    SettingSection("swipeActions", "label") { HeldSwipe() }
    SettingSection("swipeActions", "weight") { HeldSwipe() }
    SettingSection("swipeActions", "labelColor") { HeldSwipe(tone = DSSwipeActionsTone.warning) }
    SettingSection("swipeActions", "shape") { HeldSwipe(tone = DSSwipeActionsTone.danger) }
    SettingSection("swipeActions", "reveal", hint = "Swipe it.", with = mapOf("shape" to "card")) { HeardSwipe() }
    SettingSection("swipeActions", "letGo", hint = "Swipe it a little and fast.") { HeardSwipe() }
    SettingSection("swipeActions", "labelFit", with = mapOf("shape" to "card")) {
        val action = listOf(DSSwipeAction(null, "Take it off the list") {})
        HeldRow(emptyList(), action, rememberDSSwipeActionsState(DSSwipeActionsEdge.trailing))
    }
    SettingSection("swipeActions", "radius", values = listOf("none", "md", "xl")) {
        HeldSwipe(DSSwipeActionsEdge.leading, DSSwipeActionsTone.accent)
    }
}

// ---------- Pull to Refresh and Status Stack ----------

internal val RefreshPages: PageMap =
    mapOf(
        "pullToRefresh" to ComponentSample(settings = { PullSettings() }) { PulledPage(it.state) },
        "statusStack" to
            ComponentSample(wide, settings = { SettingSection("statusStack", "collapsed") { SampleStack() } }) {
                SampleStack(it.state == "expanded")
            },
    )

@Composable
private fun PulledPage(state: String) {
    val pull = pulls[state]
    if (pull == null) LivePull() else DSHeldPull(pull) { PullFrame(refreshing = state == "refreshing") {} }
}

/** How far each held state is pulled, in units. */
private val pulls = mapOf("pulling" to 43f, "armed" to 72f, "refreshing" to 72f)

/** Can be pulled. The work takes a moment and brings nothing new. */
@Composable
private fun LivePull() {
    var refreshing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        if (!refreshing) return@LaunchedEffect
        delay(REFRESH_TIME)
        refreshing = false
    }
    PullFrame(refreshing) { refreshing = true }
}

@Composable
private fun PullFrame(
    refreshing: Boolean,
    onRefresh: () -> Unit,
) = ChromeFrame(height = 300.dp, page = {}) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        DSTopBar("Places")
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            DSPullToRefresh(refreshing, onRefresh, "Refresh", "Refreshing", scroll) { SampleRows() }
        }
    }
}

@Composable
private fun PullSettings() {
    SettingSection("pullToRefresh", "placement") { PulledPage("refreshing") }
    SettingSection("pullToRefresh", "indicator") { Picture("pulling") { PulledPage("pulling") } }
    SettingSection("pullToRefresh", "color") { PulledPage("refreshing") }
    SettingSection("pullToRefresh", "elevation", values = listOf("none", "low", "high"), with = mapOf("placement" to "over")) {
        PulledPage("refreshing")
    }
}

private const val REFRESH_TIME = 1500L

private val notices =
    listOf(
        Triple(DSInlineNoticeTone.info, "Maps update on Wi-Fi only", "You can change this in Settings."),
        Triple(DSInlineNoticeTone.danger, "Upload failed", "Check the connection and try again."),
        Triple(DSInlineNoticeTone.warning, "Storage is almost full", "Remove old files to keep saving."),
        Triple(DSInlineNoticeTone.neutral, "Quiet hours are on", "Alerts start again at eight."),
    )

@Composable
private fun SampleStack(open: Boolean = false) {
    var expanded by rememberSaveable { mutableStateOf(open) }
    var gone by rememberSaveable { mutableStateOf(emptyList<String>()) }
    DSStatusStack(
        notices =
            notices.filter { it.second !in gone }.map { (tone, title, body) ->
                DSStatusNotice(title, title, body, tone, dismissLabel = "Dismiss") { gone = gone + title }
            },
        expanded = expanded,
        onExpandedChange = { expanded = it },
        accessibilityLabel = "Notices",
        moreLabel = { "$it more" },
        lessLabel = "Show less",
    )
}

// ---------- Breadcrumbs ----------

internal val PathPages: PageMap =
    mapOf(
        "breadcrumbs" to ComponentSample(wide, extra = { Paths() }) { SamplePath(places, collapsed = it.state == "collapsed") },
    )

private val places = listOf("Trips", "Northern coast", "Harbour towns", "Old harbour")

@Composable
private fun SamplePath(
    items: List<String>,
    collapsed: Boolean = false,
) = DSBreadcrumbs(items, {}, "Where you are", "Show the places between", collapsed = collapsed)

@Composable
private fun Paths() =
    Block("items") {
        WideSpecimen("two") { SamplePath(listOf("Trips", "Old harbour")) }
        WideSpecimen("a long current place") {
            SamplePath(listOf("Trips", "Everything we saw on the way from the harbour to the lighthouse"))
        }
    }
