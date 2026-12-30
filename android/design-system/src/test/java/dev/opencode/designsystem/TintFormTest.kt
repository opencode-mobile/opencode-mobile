package dev.opencode.designsystem

import dev.opencode.designsystem.draw.SELECTED
import dev.opencode.designsystem.draw.TintForm
import dev.opencode.designsystem.draw.WASH
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.hoverWash
import dev.opencode.designsystem.draw.tintForm
import dev.opencode.designsystem.draw.washOver
import dev.opencode.designsystem.spec.DSPressForm
import dev.opencode.designsystem.spec.DSPressStyle
import dev.opencode.designsystem.spec.DSSolidBorder
import dev.opencode.designsystem.spec.DSStateStyle
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Press, hover and haptics" in the spec's README. */
class TintFormTest {
    @Test
    fun `a press is the system's ripple, and on glass the library's wash`() {
        assertEquals(TintForm.ripple, tintForm(DSPressForm.platform, onGlass = false, isStill = false))
        assertEquals(TintForm.wash, tintForm(DSPressForm.platform, onGlass = true, isStill = false))
    }

    @Test
    fun `it is flat where the style asks for it or animations are off`() {
        for (onGlass in listOf(false, true)) {
            assertEquals(TintForm.flat, tintForm(DSPressForm.flat, onGlass, isStill = false))
            assertEquals(TintForm.flat, tintForm(DSPressForm.platform, onGlass, isStill = true))
        }
    }

    @Test
    fun `no style we ship asks for the flat one`() =
        assertEquals(
            listOf(DSPressForm.platform),
            bundledLibrary()
                .styles
                .map {
                    it.state.pressForm
                }.distinct(),
        )

    @Test
    fun `a style can ask for the flat one`() {
        val flat =
            dev.opencode.designsystem.spec.DSLibrary.parse {
                java.io
                    .File(
                        "src/main/assets/design-system/$it",
                    ).readText()
                    .replace("\"pressedOverlay\"", "\"pressForm\": \"flat\", \"pressedOverlay\"")
            }
        assertEquals(listOf(DSPressForm.flat), flat.styles.map { it.state.pressForm }.distinct())
    }

    @Test
    fun `hover is half of a press`() {
        fun state(press: DSPressStyle) =
            bundledLibrary().defaultStyle.state.let {
                DSStateStyle(press, DSPressForm.platform, 0.2f, it.disabledOpacity, it.focusWidth, it.focusOffset, DSSolidBorder.fill)
            }
        assertEquals(0.1f, state(DSPressStyle.scale).hoverOpacity(), 0.0001f)
        assertEquals(0.06f, state(DSPressStyle.sink).hoverOpacity(), 0.0001f)
    }

    @Test
    fun `on glass hover goes half way to the wash of a press, and both come to no more than it`() {
        assertEquals(listOf(0.06f, 0.09f, 0.12f), listOf(0f, WASH, SELECTED).map { Math.round(hoverWash(it) * 1000) / 1000f })
        for (under in listOf(0f, WASH, SELECTED)) {
            val mouse = washOver(hoverWash(under), under)
            val press = washOver(washOver(SELECTED, under), mouse)
            assertEquals(SELECTED, 1 - (1 - under) * (1 - mouse) * (1 - press), 0.0001f)
        }
    }
}
