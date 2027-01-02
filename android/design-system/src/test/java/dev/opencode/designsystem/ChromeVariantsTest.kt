package dev.opencode.designsystem

import androidx.compose.foundation.ExperimentalFoundationApi
import dev.opencode.designsystem.components.actions.BarLabel
import dev.opencode.designsystem.components.actions.BarLabels
import dev.opencode.designsystem.components.actions.buttonShares
import dev.opencode.designsystem.components.actions.droppedLabels
import dev.opencode.designsystem.components.actions.withRoomForWords
import dev.opencode.designsystem.components.navigation.DSTabBarLabels
import dev.opencode.designsystem.components.navigation.DSTabsWidth
import dev.opencode.designsystem.components.navigation.DSToolbarPlacement
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.navigation.actionsWrap
import dev.opencode.designsystem.components.navigation.keptActions
import dev.opencode.designsystem.components.navigation.readableWidth
import dev.opencode.designsystem.components.overlays.DSBottomSheetDetent
import dev.opencode.designsystem.components.overlays.DSBottomSheetEdge
import dev.opencode.designsystem.components.overlays.DSBottomSheetGrows
import dev.opencode.designsystem.components.overlays.DSBottomSheetKeyboard
import dev.opencode.designsystem.components.overlays.DSDialogKind
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSModalKind
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.overlays.DSTooltipEdge
import dev.opencode.designsystem.components.overlays.wayOut
import kotlin.enums.EnumEntries
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalFoundationApi::class)
class ChromeVariantsTest {
    private val library = bundledLibrary()

    @Test
    fun `navigation and overlay variant enums match the catalogue`() {
        assertVariant("topBar", "size", DSTopBarSize.entries)
        assertVariant("topBar", "leading", DSTopBarLeading.entries)
        assertVariant("tabBar", "labels", DSTabBarLabels.entries)
        assertVariant("tabs", "width", DSTabsWidth.entries)
        assertVariant("toolbar", "placement", DSToolbarPlacement.entries)
        assertVariant("bottomSheet", "detent", DSBottomSheetDetent.entries)
        assertVariant("bottomSheet", "edge", DSBottomSheetEdge.entries)
        assertVariant("bottomSheet", "grows", DSBottomSheetGrows.entries)
        assertVariant("bottomSheet", "keyboard", DSBottomSheetKeyboard.entries)
        assertVariant("dialog", "kind", DSDialogKind.entries)
        assertVariant("modal", "kind", DSModalKind.entries)
        assertVariant("menu", "item", DSMenuItemKind.entries)
        assertVariant("tooltip", "edge", DSTooltipEdge.entries)
    }

    @Test
    fun `a screen reader's own way out does what cancels does`() {
        var done = ""

        fun action(
            name: String,
            enabled: Boolean = true,
            cancels: Boolean = false,
        ) = DSOverlayAction(name, enabled = enabled, cancels = cancels) { done = name }

        fun leave(
            vararg actions: DSOverlayAction,
            outside: Boolean = false,
        ): String? {
            done = ""
            return wayOut(actions.toList(), outside) { done = "outside" }?.let {
                it()
                done
            }
        }
        assertEquals("cancel", leave(action("ok"), action("cancel", cancels = true), outside = true))
        assertEquals("nothing while it is disabled", null, leave(action("cancel", enabled = false, cancels = true), outside = true))
        assertEquals("outside", leave(action("ok"), outside = true))
        assertEquals("it has to be answered", null, leave(action("ok")))
    }

    @Test
    fun `a collapsed title shows whole or with twelve characters and the ellipsis`() {
        // Every character is 10 wide.
        fun readable(
            title: String,
            room: Int,
        ) = readableWidth(title) { 10 * it.codePointCount(0, it.length) } <= room
        assertEquals(listOf(false, true), listOf(99, 100).map { readable("Recipients", it) })
        assertEquals(listOf(false, true), listOf(129, 130).map { readable("Neighbourhood walks", it) })
        assertEquals(listOf(false, true), listOf(129, 130).map { readable("🚶".repeat(20), it) })
        assertEquals(true, readable("Thirteen long", 130))
    }

    @Test
    fun `a bar's labels give way from the end and the primary one last`() {
        // Invite, a primary Add and Upload, each 60 narrower without its label.
        fun dropped(room: Int) = droppedLabels(width = 300, room = room, savings = listOf(60, 60, 60), primary = listOf(false, true, false))
        assertEquals(
            listOf(emptySet(), setOf(2), setOf(2, 0), setOf(2, 0, 1), setOf(2, 0, 1)),
            listOf(300, 299, 239, 179, 50).map { dropped(it) },
        )
    }

    @Test
    fun `labels come back when there is room again`() {
        val labels = BarLabels()
        val invite = BarLabel(0).apply { saving = 60 }
        val add =
            BarLabel(1).apply {
                saving = 40
                primary = true
            }
        labels.add(add)
        labels.add(invite)
        labels.fit(width = 300, room = 250)
        assertEquals(listOf(true, false), listOf(invite.dropped, add.dropped))
        labels.fit(width = 240, room = 250)
        assertEquals(listOf(true, false), listOf(invite.dropped, add.dropped))
        labels.fit(width = 240, room = 300)
        assertEquals(listOf(false, false), listOf(invite.dropped, add.dropped))
    }

    @Test
    fun `a button without a glyph keeps its label`() {
        val labels = BarLabels()
        val invite = BarLabel(0).apply { gives = false }
        val add = BarLabel(1).apply { saving = 40 }
        labels.add(invite)
        labels.add(add)
        labels.fit(width = 300, room = 100)
        assertEquals(listOf(false, true, true), listOf(invite.dropped, add.dropped, labels.anyLeft))
    }

    @Test
    fun `a title sends the actions below only while one of them has a label`() {
        assertEquals(false, actionsWrap(line = 200, title = 100, width = 300, hasLabel = true))
        assertEquals(true, actionsWrap(line = 201, title = 100, width = 300, hasLabel = true))
        assertEquals(false, actionsWrap(line = 201, title = 100, width = 300, hasLabel = false))
        assertEquals(true, actionsWrap(line = 301, title = 0, width = 300, hasLabel = false))
    }

    @Test
    fun `a button in a full row gets room for its longest word from the others`() {
        assertEquals(listOf(100, 100), listOf(100, 100).withRoomForWords(listOf(80, 90)))
        assertEquals(listOf(130, 70), listOf(100, 100).withRoomForWords(listOf(130, 60)))
        assertEquals(listOf(90, 140, 70), listOf(100, 100, 100).withRoomForWords(listOf(80, 140, 40)))
        assertEquals(listOf(100, 100), listOf(100, 100).withRoomForWords(listOf(150, 60)))
    }

    @Test
    fun `buttons that fill a row stand under each other when their longest words do not fit beside each other`() {
        assertEquals(listOf(100, 100), buttonShares(room = 200, least = listOf(80, 90)))
        assertEquals(listOf(130, 70), buttonShares(room = 200, least = listOf(130, 60)))
        assertEquals(listOf(130, 70), buttonShares(room = 200, least = listOf(130, 70)))
        assertEquals(null, buttonShares(room = 200, least = listOf(130, 71)))
    }

    @Test
    fun `a mini player's actions give way until the words have their room, and the last stays`() {
        fun kept(room: Int) = keptActions(count = 3, room = room, side = 48, words = 96)
        assertEquals(
            listOf(listOf(0, 1, 2), listOf(0, 2), listOf(0, 2), listOf(2), listOf(2)),
            listOf(240, 239, 192, 191, 20).map { kept(it) },
        )
        assertEquals(listOf(0), keptActions(count = 1, room = 0, side = 48, words = 96))
        assertEquals(emptyList<Int>(), keptActions(count = 0, room = 200, side = 48, words = 96))
    }

    private fun assertVariant(
        component: String,
        variant: String,
        entries: EnumEntries<*>,
    ) = assertEquals(
        "$component.$variant",
        CatalogPending.drawn(
            library.catalog
                .component(component)
                ?.variants
                ?.get(variant),
            "$component.$variant",
        ),
        entries.map { it.name },
    )
}
