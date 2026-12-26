package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.layout.dsFullBleed
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.spec.DSGlyph

private fun reviews(
    glyph: DSGlyph,
    tone: DSIconTone,
    vararg rows: Pair<String, String>,
) = rows.map { (title, age) -> PlanRow(title, listOf(glyph to tone), age) }

private val ready =
    reviews(
        DSGlyph.pullRequest,
        DSIconTone.success,
        "Offline map chip that never scrolls" to "9d",
        "Walk Lab: say which watch is paired" to "9d",
        "Watch: pair again on its own after a restart" to "12d",
        "Show the safety notes on every route page" to "3w",
    )
private val drafts =
    reviews(
        DSGlyph.pullRequestDraft,
        DSIconTone.muted,
        "#218 Route sharing with a live position" to "18h",
        "Move the route catalogue to its own service" to "3mo",
    )
private val merged =
    reviews(
        DSGlyph.pullRequest,
        DSIconTone.accent,
        "Stop the route timeline jumping to its end" to "20h",
        "#204 Keep the newest spoken words in view" to "20h",
        "Log route ids only, never place names" to "1d",
        "Open the last walk from the lock screen" to "1d",
        "Keep the map centred when it is turned" to "2d",
        "Let a saved walk finish uploading on its own" to "2d",
    )

/** Reviews, made for Linear in dark. */
@Composable
internal fun RefLinearReviewsScreen() =
    PlanScreen("Reviews", place = 1, tabs = listOf(DSTabsItem("Created"), DSTabsItem("To review"))) {
        PlanPart("Ready to merge", ready)
        PlanPart("Draft", drafts)
        PlanPart("Merged", merged)
    }

private fun issues(
    state: Pair<DSGlyph, DSIconTone>,
    vararg titles: String,
) = titles.map { PlanRow(it, listOf(DSGlyph.priority to DSIconTone.muted, state)) }

private val todo =
    issues(
        DSGlyph.circle to DSIconTone.default,
        "Route card while it loads and when it is empty",
        "Pick a map from a preview with filters",
        "Polish the pace and climb numbers on a walk",
    )
private val backlog = issues(DSGlyph.circleDashed to DSIconTone.muted, "Count failed syncs by their cause")

/** A person's issues, made for Linear in dark. */
@Composable
internal fun RefLinearIssuesScreen() {
    val tabs = listOf(DSTabsItem("Assigned", trailingIcon = DSGlyph.filter), DSTabsItem("Created"), DSTabsItem("Subscribed"))
    PlanScreen("My issues", place = 2, tabs = tabs) {
        PlanPart("Todo", todo)
        DSDivider(Modifier.dsFullBleed())
        PlanPart("Backlog", backlog)
    }
}
