package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSMeter
import dev.opencode.designsystem.components.data.DSMeterKind
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.lists.DSAccordion
import dev.opencode.designsystem.components.lists.DSAccordionGroup
import dev.opencode.designsystem.components.lists.DSAccordionItem
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSStep
import dev.opencode.designsystem.components.lists.DSStepList
import dev.opencode.designsystem.components.lists.DSStepState
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.playground.pages.stepWords
import dev.opencode.designsystem.spec.DSGlyph

/** What hangs on the route screen's bars, for the overlays screen. By default the buttons do nothing. */
internal class RouteBars(
    val share: DSBarAction = DSBarAction(DSGlyph.share, "Share") {},
    val more: DSBarAction = DSBarAction(DSGlyph.more, "More") {},
    val onSave: () -> Unit = {},
    val floating: (@Composable () -> Unit)? = null,
)

@Composable
internal fun RouteScreen(
    onBack: () -> Unit,
    bars: RouteBars = RouteBars(),
) {
    val scroll = rememberScrollState()
    DSScreenScaffold(
        topBar = {
            DSTopBar(
                title = "Morning walk",
                leading = DSTopBarLeading.back,
                onLeading = onBack,
                leadingLabel = "Back",
                actions = listOf(bars.share, bars.more),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = {
            DSToolbar(accessibilityLabel = "Route actions") {
                DSButtonGroup(
                    buttons =
                        listOf(
                            DSButtonGroupItem("Save for later", bars.onSave, DSButtonEmphasis.secondary),
                            DSButtonGroupItem("Start walk", {}, leadingIcon = DSGlyph.play),
                        ),
                    distribution = DSButtonGroupDistribution.fill,
                )
            }
        },
        floating = bars.floating,
        scroll = scroll,
    ) {
        ScreenColumn {
            Picture()
            Together {
                DSText("Morning walk", role = DSTextRole.title, isHeading = true)
                DSStatusLabel("Open now", tone = DSStatusLabelTone.success)
                Tags("Easy" to DSTagTone.success, "Dog friendly" to DSTagTone.info)
            }
            DSGrid {
                DSStatTile("4.2 km", "Distance")
                DSStatTile("42 min", "Time", trend = DSStatTileTrend.up, delta = "3 min faster")
            }
            DSMeter(0.6f, "Shade", kind = DSMeterKind.segments)
            RouteDetails()
        }
    }
}

@Composable
private fun RouteDetails() {
    Part("Stops") {
        DSStepList(
            steps =
                listOf(
                    DSStep("Old bridge", DSStepState.done),
                    DSStep("Market square", DSStepState.current),
                    DSStep("Boathouse", DSStepState.upcoming),
                ),
            stateLabel = ::stepWords,
        )
    }
    Part("Details") {
        DSListGroup {
            row { DSKeyValueRow("Surface", "Paved") }
            row { DSKeyValueRow("Climb", "38 m") }
            row { DSKeyValueRow("Best light", "Before nine") }
        }
    }
    DSAccordion(
        items =
            listOf(
                DSAccordionItem("Getting there", "Tram 4 stops at the bridge. Bike racks are on the north side."),
                DSAccordionItem("Accessibility", "Level paths and two benches."),
            ),
        group = DSAccordionGroup.multiple,
        initiallyExpanded = setOf("Getting there"),
    )
    DSCodeSnippet("trail://route/morning-walk", "Copy", "Copied", kind = DSCodeSnippetKind.block)
}
