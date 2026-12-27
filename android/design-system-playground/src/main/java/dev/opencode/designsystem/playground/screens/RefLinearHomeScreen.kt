package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.lists.DSTreeRow
import dev.opencode.designsystem.components.lists.DSTreeRowItem
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.spec.DSGlyph

private fun team(
    title: String,
    tone: DSIconTone,
    open: Boolean = false,
    vararg more: DSTreeRowItem,
) = DSTreeRowItem(
    title,
    DSGlyph.folder,
    tone,
    open = open,
    items =
        listOf(
            DSTreeRowItem("Issues", DSGlyph.focus),
            DSTreeRowItem("Cycles", DSGlyph.refresh),
            DSTreeRowItem("Projects", DSGlyph.send),
            DSTreeRowItem("Views", DSGlyph.grid),
            *more,
        ),
)

private val trees =
    listOf(
        "Trail" to
            listOf(
                DSTreeRowItem("Projects", DSGlyph.send),
                DSTreeRowItem("Views", DSGlyph.grid),
                DSTreeRowItem("Initiatives", DSGlyph.target),
            ),
        "Favourites" to
            listOf(
                DSTreeRowItem("Autumn launch", DSGlyph.send),
                DSTreeRowItem(
                    "Watch",
                    DSGlyph.folder,
                    open = true,
                    items =
                        listOf(
                            DSTreeRowItem("Pairing on its own", DSGlyph.focus),
                            DSTreeRowItem("Pace on the wrist", DSGlyph.focus),
                        ),
                ),
            ),
        "Your teams" to
            listOf(
                team(
                    "Trail app",
                    DSIconTone.accent,
                    open = true,
                    DSTreeRowItem("Archive", DSGlyph.folder, items = listOf(DSTreeRowItem("Spring launch", DSGlyph.send))),
                ),
                team("Maps", DSIconTone.success),
                team("Trail watch", DSIconTone.warning),
            ),
    )

/** How the playground says where a row of a tree is. */
fun treePlace(
    level: Int,
    place: Int,
    of: Int,
): String = "Level $level, $place of $of"

/** The places of a team, made for Linear in dark. */
@Composable
internal fun RefLinearHomeScreen() =
    PlanScreen("Teams", place = 3) {
        val notices = LocalTapNotices.current
        trees.forEach { (label, items) ->
            Column {
                DSSectionHeader(label)
                DSTreeRow(items, label, { notices.demo(it.title) }, placeLabel = ::treePlace)
            }
        }
    }
