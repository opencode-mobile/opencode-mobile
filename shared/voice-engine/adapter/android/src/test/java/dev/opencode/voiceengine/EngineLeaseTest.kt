package dev.opencode.voiceengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class EngineLeaseTest {
    private val closed = mutableListOf<String>()
    private val lease = EngineLease<String> { closed += it }

    @Test
    fun replacingAnIdleEngineClosesItAtOnce() {
        lease.replace("a")
        lease.replace("b")

        assertEquals(listOf("a"), closed)
        assertSame("b", lease.peek())
    }

    @Test
    fun anEngineInUseClosesWhenItsLastBorrowerFinishes() {
        lease.replace("a")
        lease.use { outer ->
            lease.use { inner ->
                lease.replace(null)
                assertEquals("a", inner)
                assertEquals(emptyList<String>(), closed)
            }
            assertEquals(emptyList<String>(), closed)
            assertEquals("a", outer)
        }

        assertEquals(listOf("a"), closed)
        assertNull(lease.peek())
    }

    @Test
    fun closingTwiceFreesTheEngineOnce() {
        lease.replace("a")
        lease.replace(null)
        lease.replace(null)

        assertEquals(listOf("a"), closed)
    }

    @Test
    fun aBorrowerThatThrowsStillGivesTheEngineBack() {
        lease.replace("a")
        runCatching { lease.use { lease.replace(null).also { error("boom") } } }

        assertEquals(listOf("a"), closed)
    }

    @Test
    fun withNoEngineUseReturnsNull() {
        assertNull(lease.use { it })
    }

    @Test
    fun anEngineSetAgainIsNotClosed() {
        lease.replace("a")
        lease.replace("a")

        assertEquals(emptyList<String>(), closed)
    }
}
