package dev.opencode.mobile.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.spec.DSGlyph
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

/** Every icon of the app is the same picture in the design system library. */
class OpenCodeGlyphsTest {
    private val icons: List<ImageVector> =
        OpenCodeIcons::class.java.methods
            .filter { it.returnType == ImageVector::class.java && it.parameterCount == 0 }
            .map { it.invoke(OpenCodeIcons) as ImageVector }

    private val library: Map<String, JsonObject> =
        Json
            .parseToJsonElement(File("../design-system/src/main/assets/design-system/icons.json").readText())
            .jsonObject
            .getValue("glyphs")
            .jsonArray
            .map { it.jsonObject }
            .associateBy { it.getValue("id").jsonPrimitive.content }

    /** The library's drawing under [name], and whether the app's own glyph of that name turns from right to left. */
    private val own = mapOf("app.description" to ("file" to true))

    /** Pictures the library has none of: the app gives it its own. */
    private val foreign = setOf("app.commit", "app.repository", "app.server")

    private val shared get() = icons.filter { it.libraryGlyph!!.name !in foreign }

    @Test
    fun everyIconHasAGlyph() {
        assertEquals(82, icons.size)
        icons.forEach { assertNotNull(it.name, it.libraryGlyph) }
    }

    @Test
    fun theGlyphIsTheSameDrawing() {
        val differing =
            shared.filter { icon ->
                val glyph = library.getValue(own[icon.libraryGlyph!!.name]?.first ?: icon.libraryGlyph!!.name)
                val paths = glyph.nodes()
                icon.nodes().strokes() != paths.withoutLastClose().strokes()
            }
        // The app rounds the numbers of its brain otherwise than the library does. It has the same eight strokes.
        assertEquals(listOf("Agent"), differing.map { it.name })
        val brain = library.getValue("brain").nodes()
        assertEquals(brain.strokes().size, OpenCodeIcons.Agent.nodes().strokes().size)
    }

    /** Each stroke by itself: the order they are drawn in does not show. */
    private fun List<PathNode>.strokes(): Set<List<PathNode>> =
        fold(emptyList<List<PathNode>>()) { found, node ->
            val starts = node is PathNode.MoveTo || node is PathNode.RelativeMoveTo
            if (starts || found.isEmpty()) found + listOf(listOf(node)) else found.dropLast(1) + listOf(found.last() + node)
        }.toSet()

    @Test
    fun theGlyphTurnsWhereTheIconDoes() {
        val differing =
            shared.filter { icon ->
                val name = icon.libraryGlyph!!.name
                val mirror = own[name]?.second ?: (library.getValue(name)["mirror"]?.jsonPrimitive?.boolean == true)
                icon.autoMirror != mirror
            }
        assertEquals(emptyList<String>(), differing.map { it.name })
    }

    @Test
    fun theAppsOwnGlyphsAreRegisteredLikeTheLibrarys() {
        registerOpenCodeGlyphs()
        assertEquals(
            own.keys + foreign,
            icons
                .mapNotNull { it.libraryGlyph }
                .filter { it !in DSGlyph.entries }
                .map { it.name }
                .toSet(),
        )
    }

    @Test
    fun anotherPictureHasNone() {
        assertNull(ImageVector.Builder("kotlin", 24.dp, 24.dp, 24f, 24f).build().libraryGlyph)
    }

    @Test
    fun aComponentThatNeedsAGlyphStopsADebugBuildAtAnotherPicture() {
        val other = ImageVector.Builder("later", 24.dp, 24.dp, 24f, 24f).build()
        assertThrows(IllegalStateException::class.java) { other.requiredGlyph }
    }

    /** What a release does in its place. */
    @Test
    fun anotherPictureKeepsAGlyphOfItsOwn() {
        val other = ImageVector.Builder("later", 24.dp, 24.dp, 24f, 24f).build()
        val glyph = other.strangeGlyph()
        assertEquals("app.other.later", glyph.name)
        assertEquals(glyph, other.strangeGlyph())
    }

    private fun JsonObject.nodes(): List<PathNode> =
        getValue("paths").jsonArray.flatMap { PathParser().parsePathString(it.jsonPrimitive.content).toNodes() }

    private fun ImageVector.nodes(): List<PathNode> = root.filterIsInstance<VectorPath>().flatMap { it.pathData }.withoutLastClose()

    /** `Cloud` closes a line that is back at its start already, which with round ends is the same picture. */
    private fun List<PathNode>.withoutLastClose() = if (lastOrNull() == PathNode.Close) dropLast(1) else this
}
