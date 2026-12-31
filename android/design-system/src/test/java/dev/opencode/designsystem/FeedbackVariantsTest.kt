package dev.opencode.designsystem

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import dev.opencode.designsystem.components.feedback.DSBannerAction
import dev.opencode.designsystem.components.feedback.DSBannerTone
import dev.opencode.designsystem.components.feedback.DSEmptyStateKind
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSInlineNoticeEmphasis
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSProgressBarKind
import dev.opencode.designsystem.components.feedback.DSProgressBarTone
import dev.opencode.designsystem.components.feedback.DSProgressRingKind
import dev.opencode.designsystem.components.feedback.DSProgressRingSize
import dev.opencode.designsystem.components.feedback.DSProgressRingTone
import dev.opencode.designsystem.components.feedback.DSSnackbarAction
import dev.opencode.designsystem.components.feedback.DSSnackbarHostState
import dev.opencode.designsystem.components.feedback.DSSnackbarState
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.feedback.leastMessage
import dev.opencode.designsystem.components.feedback.millis
import dev.opencode.designsystem.components.feedback.progressFraction
import dev.opencode.designsystem.components.feedback.ringInk
import kotlin.enums.EnumEntries
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackVariantsTest {
    private val library = bundledLibrary()

    @Test
    fun `variant enums match the catalogue`() {
        assertVariant("progressBar", "kind", DSProgressBarKind.entries)
        assertVariant("progressBar", "tone", DSProgressBarTone.entries)
        assertVariant("progressRing", "kind", DSProgressRingKind.entries)
        assertVariant("progressRing", "size", DSProgressRingSize.entries)
        assertVariant("progressRing", "tone", DSProgressRingTone.entries)
        assertVariant("inlineNotice", "tone", DSInlineNoticeTone.entries)
        assertVariant("inlineNotice", "action", DSInlineNoticeAction.entries)
        assertVariant("inlineNotice", "emphasis", DSInlineNoticeEmphasis.entries)
        assertVariant("banner", "tone", DSBannerTone.entries)
        assertVariant("banner", "action", DSBannerAction.entries)
        assertVariant("snackbar", "tone", DSSnackbarTone.entries)
        assertVariant("snackbar", "action", DSSnackbarAction.entries)
        assertVariant("emptyState", "kind", DSEmptyStateKind.entries)
        assertVariant("statusLabel", "tone", DSStatusLabelTone.entries)
        assertEquals(library.catalog.component("snackbar")?.states, DSSnackbarState.entries.map { it.name })
    }

    @Test
    fun `progress stays between empty and full`() {
        assertEquals(0f, progressFraction(-1f, complete = false))
        assertEquals(1f, progressFraction(3f, complete = false))
        assertEquals(0f, progressFraction(Float.NaN, complete = false))
        assertEquals(1f, progressFraction(0.2f, complete = true))
    }

    @Test
    fun `a ring draws in the ink of its tone`() {
        val colors = library.style("opencode").themes.first().light
        val inks = listOf(colors.accentText, colors.text, colors.textMuted, colors.success, colors.warning, colors.dangerText)
        assertEquals(inks, DSProgressRingTone.entries.map { colors.ringInk(it) })
    }

    @Test
    fun `snackbars take turns and report their button`() =
        runTest {
            val host = DSSnackbarHostState()
            val first = async { host.show("First", actionLabel = "Undo") }
            val second = async { host.show("Second") }
            runCurrent()

            val visit = requireNotNull(host.current)
            assertEquals("First", visit.message)
            visit.leave(acted = true)
            visit.leave(acted = false)
            visit.finish()
            assertTrue(first.await())
            runCurrent()

            val next = requireNotNull(host.current)
            assertEquals("Second", next.message)
            next.leave(acted = false)
            next.finish()
            assertFalse(second.await())
            assertNull(host.current)
        }

    @Test
    fun `where messages replace each other a new one takes the place at once`() =
        runTest {
            val host = DSSnackbarHostState().apply { replaces = true }
            val first = async { host.show("First", actionLabel = "Undo") }
            runCurrent()
            val second = async { host.show("Second", actionLabel = "Retry") }
            runCurrent()
            assertFalse("the first is told", first.await())

            val visit = requireNotNull(host.current)
            assertEquals("Second", visit.message)
            visit.leave(acted = true)
            assertTrue("the caller does not wait for the way out", second.await())
            assertSame("which is still to be seen", visit, host.current)
            host.drop(visit)
            assertNull(host.current)
        }

    @Test
    fun `the same message once more only has its time again`() =
        runTest {
            val host = DSSnackbarHostState().apply { replaces = true }
            val first = async { host.show("Saved") }
            runCurrent()
            val visit = requireNotNull(host.current)
            val again = async { host.show("Saved") }
            runCurrent()
            assertSame(visit, host.current)
            assertEquals(1, visit.round)
            first.cancel()
            runCurrent()
            assertEquals("the first caller going does not take it away", DSSnackbarState.entering, visit.state)
            again.cancel()
            runCurrent()
            assertEquals("the last one does", DSSnackbarState.leaving, visit.state)
        }

    @Test
    fun `a way out lasts as long as it moves`() {
        assertEquals(150L, tween<Float>(150).millis())
        assertTrue(spring<Float>(dampingRatio = 0.9f, stiffness = 168f).millis() in 200L..800L)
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

    @Test
    fun `a message beside its action keeps its longest word, and two touches when it is that long`() {
        assertEquals(96, leastMessage(word = 60, whole = 400, roomy = 96))
        assertEquals(130, leastMessage(word = 130, whole = 400, roomy = 96))
        assertEquals(50, leastMessage(word = 50, whole = 50, roomy = 96))
    }
}
