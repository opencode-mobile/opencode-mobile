package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.iconButtonFill
import dev.opencode.designsystem.components.navigation.CutRowPolicy
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.TitleSlots
import dev.opencode.designsystem.components.navigation.barButtonLook
import dev.opencode.designsystem.components.navigation.leastRow
import dev.opencode.designsystem.components.navigation.onBar
import dev.opencode.designsystem.components.primitives.raisedElevation
import dev.opencode.designsystem.components.primitives.raisedFill
import dev.opencode.designsystem.components.primitives.toward
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.LocalDSMoreContrast
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.spec.DSSurfaceLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** The Top Bar and the dock of the app, and that another style keeps its own. */
class TopBarAndDockTest {
    private val library = bundledLibrary()
    private val openCode = library.style("opencode")
    private val linear = library.style("linear")
    private val colors = openCode.themes.first().light
    private val dock = DSSurfaceLook.own("opencode.dock")

    /** An app's own bar and dock: sizes between two steps, and a shadow and a line of its own. */
    private val app =
        openCodeOver(
            """{ "between": {
                "topBar": { "padX": 12, "padY": 12, "titleInset": 18, "leading": 20, "titleMark": 18, "subtitleGap": 6, "subtitleWidth": 220, "leastBare": 40 },
                "surface": { "opencode.dock": { "edge": 0.12, "ground": 0.95, "shadow": 8, "shadowY": 4, "shadowStrength": 0.12 } } },
              "components": { "topBar": { "overflow": "cut" } },
              "looks": { "surface": { "opencode.dock": { "strokePlace": "over", "shadowForm": "system" } } } }""",
        )

    private fun <T> look(
        component: String,
        style: DSStyle = openCode,
        look: DSLook? = null,
        read: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose {
            CompositionLocalProvider(LocalDSMoreContrast provides false) {
                DSTheme(style, dark = false) { results += read(DSTheme.component(component, look)) }
            }
        }
        return results.single()
    }

    @Test
    fun `the dock has a ground, a line and a shadow of its own`() {
        val fill = look("surface", app, dock) { it.raisedFill(dsFill("raised", stroke = 1.dp).asGround()) }
        assertEquals(0.95f, fill.background.alpha, STEP)
        assertEquals(colors.surfaceRaised.toward(colors.text, 0.12f) to 1.dp, fill.border to fill.borderWidth)
        val shadow = look("surface", app, dock) { it.raisedElevation() }
        assertEquals("twice as much as it is high", 8.dp, shadow.blur)
        assertEquals("system", look("surface", app, dock) { it.option("shadowForm") })
        assertEquals(26.dp, look("surface", app, dock) { it.sizeBetween("radius") })
        assertEquals("over", look("surface", app, dock) { it.option("strokePlace") })
        assertEquals("as shipped, the library's small one", openCode.elevation.low, look("surface", look = dock) { it.raisedElevation() })
    }

    @Test
    fun `a raised surface without that look keeps the style's`() {
        listOf(openCode, linear).forEach { style ->
            val (own, drawn) =
                look("surface", style) {
                    val raised = dsFill("raised", stroke = 1.dp).asGround()
                    raised to it.raisedFill(raised)
                }
            assertEquals(own, drawn)
            assertEquals(look("surface", style) { it.elevation("elevation") }, look("surface", style) { it.raisedElevation() })
            assertEquals("beside", look("surface", style) { it.option("strokePlace") })
            assertEquals("auto", look("surface", style) { it.option("shadowForm") })
        }
    }

    @Test
    fun `a line is mixed channel by channel`() {
        val mixed = Color.White.toward(Color.Black, 0.25f)
        listOf(mixed.red, mixed.green, mixed.blue).forEach { assertEquals(0.75f, it, STEP) }
        assertEquals(1f, mixed.alpha, STEP)
        assertEquals(Color.White, Color.White.toward(Color.Black, 0f))
    }

    @Test
    fun `sizes between two steps reach only the style that has them`() {
        val keys = listOf("padX", "padY", "titleInset", "leading", "titleMark", "subtitleGap", "subtitleWidth", "least")
        assertEquals(
            listOf(12.dp, 12.dp, 18.dp, 20.dp, 18.dp, 6.dp, 220.dp, null),
            look("topBar", app) { style -> keys.map { style.sizeBetween(it) } },
        )
        look("topBar", linear) { style -> keys.map { style.sizeBetween(it) } }.forEach { assertNull(it) }
        assertEquals(listOf("cut", "wrap"), listOf(app, linear).map { style -> look("topBar", style) { it.option("overflow") } })
    }

    @Test
    fun `a bar without a title is as low as its buttons, and as any other bar in another style`() {
        fun least(style: DSStyle) = look("topBar", style) { listOf(it.leastRow(bare = true), it.leastRow(bare = false)) }
        assertEquals(listOf(40.dp, 48.dp), least(app))
        assertEquals(listOf(48.dp, 48.dp), least(openCode))
        assertEquals(listOf(48.dp, 48.dp), least(linear))
    }

    @Test
    fun `the circles of the app's bar are solid here`() {
        assertEquals(false, look("topBar") { it.asksForGlass("actionMaterial") })
    }

    @Test
    fun `an action that says nothing is quiet, and secondary where each is its own Icon Button`() {
        fun action(emphasis: DSIconButtonEmphasis? = null) = DSBarAction(DSGlyph.share, "Share", emphasis) {}
        assertEquals(DSIconButtonEmphasis.tertiary to DSIconButtonEmphasis.secondary, action().let { it.emphasis to it.ownEmphasis })
        DSIconButtonEmphasis.entries.forEach { said ->
            assertEquals(said to said, action(said).let { it.emphasis to it.ownEmphasis })
        }
    }

    @Test
    fun `an action of its own is glass, but one with a colour is not`() {
        val settings = mapOf("actionFill" to "own", "actionMaterial" to "glass")
        val style = sampleStyle().withSettings(mapOf("topBar" to settings, "iconButton" to mapOf("dangerFill" to "ghost")))

        fun fill(emphasis: DSIconButtonEmphasis) =
            look("iconButton", style) {
                val own = it.iconButtonFill(emphasis)
                own to own.onBar(emphasis)
            }
        listOf(DSIconButtonEmphasis.primary, DSIconButtonEmphasis.accent, DSIconButtonEmphasis.tertiary).forEach {
            val (own, drawn) = fill(it)
            assertEquals(it.name, own, drawn)
        }
        listOf(DSIconButtonEmphasis.secondary, DSIconButtonEmphasis.danger).forEach {
            assertEquals(it.name, DSFillMaterial.glass, fill(it).second.material)
        }
        assertEquals(true to false, look("topBar", style) { bar -> bar.barButtonLook().let { it.own to it.circled } })
    }

    @Test
    fun `a sentence for the title takes the place of its block, unless the title is a button`() {
        val block = Modifier.semantics {}

        fun slots(
            action: (() -> Unit)?,
            spoken: String?,
        ) = TitleSlots(action, null, null, spoken)
        assertSame(block, slots(null, null).heard(block))
        assertSame(block, slots({}, "Session, live").heard(block))
        assertNotSame(block, slots(null, "Session, live").heard(block))
    }

    /** Compose lays a bar out again when its policy is another one, and a bar is composed with every token of an answer. */
    @Test
    fun `a bar that has not changed is not laid out again`() {
        fun policy(least: Int) = CutRowPolicy(centered = false, minHeight = least.dp, fixed = false, titleFills = false, gap = 8.dp)
        assertEquals(policy(48), policy(48))
        assertNotEquals(policy(48), policy(32))
    }

    private companion object {
        /** A colour holds each channel in 255 steps. */
        const val STEP = 0.004f
    }
}
