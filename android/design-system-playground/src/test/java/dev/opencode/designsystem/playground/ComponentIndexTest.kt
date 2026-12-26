package dev.opencode.designsystem.playground

import dev.opencode.designsystem.playground.pages.sampleFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentIndexTest {
    private val catalog = bundledLibrary().catalog

    private fun index(query: String) = componentIndex(catalog, query) { it.id != "searchField" }

    private fun found(query: String) = index(query).groups.flatMap { it.second }.map { it.id }

    @Test
    fun `nothing typed lists every component, the planned ones apart`() {
        val index = index("")
        assertEquals(listOf("searchField"), index.planned.map { it.id })
        assertEquals(catalog.components.size - 1, index.groups.sumOf { it.second.size })
        assertEquals(catalog.groups.map { it.id }, index.groups.map { it.first.id })
    }

    @Test
    fun `a search finds part of a title in any case`() {
        assertEquals(listOf("button", "iconButton", "buttonGroup", "splitButton", "fab").sorted(), found(" bUTTon ").sorted())
    }

    @Test
    fun `a search leaves out planned components and empty groups`() {
        val index = index("search")
        assertTrue(index.groups.isEmpty())
        assertTrue(index.planned.isEmpty())
    }

    @Test
    fun `every sample belongs to a component`() {
        val built = catalog.components.filter { sampleFor(it) != null }
        assertTrue(built.isNotEmpty())
        // Each specimen's variants come from the catalogue, so a new value there needs no change here.
        built.forEach { spec ->
            val sample = sampleFor(spec)!!
            assertEquals(spec.variants.mapValues { it.value.first() }, spec.specimenProps(sample).variants)
            sample.state?.let { assertTrue("${spec.id} has no state $it", it in spec.states) }
        }
    }
}
