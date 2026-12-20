package dev.opencode.voiceengine

import org.junit.Assert.assertEquals
import org.junit.Test

class CoresTest {
    @Test
    fun pixel9PicksItsFourBigCores() {
        val cores = Cores(listOf(191, 191, 191, 191, 741, 741, 741, 1024))
        assertEquals(0xf0L, cores.runMask)
        assertEquals(4, cores.runCount)
    }

    @Test
    fun twoBigAndSixLittlePicksAllEight() {
        val cores = Cores(listOf(348, 348, 348, 348, 348, 348, 1024, 1024))
        assertEquals(0xffL, cores.runMask)
        assertEquals(8, cores.runCount)
    }

    @Test
    fun fourBigAndFourMuchSlowerPicksTheBigOnes() {
        val cores = Cores(listOf(1024, 1024, 1024, 1024, 400, 400, 400, 400))
        assertEquals(0x0fL, cores.runMask)
        assertEquals(4, cores.runCount)
    }

    @Test
    fun equalCoresUseAtMostEight() {
        assertEquals(0xffL, Cores(List(8) { 1024 }).runMask)
        val ten = Cores(List(10) { 1024 })
        assertEquals(Cores.MAX_THREADS, ten.runCount)
        assertEquals(0xffL, ten.runMask)
    }

    @Test
    fun aPixel9OffItsPrimeCorePicksTheOtherThree() {
        // Its foreground cpuset: CPUs 0 to 6.
        val cores = Cores(listOf(191, 191, 191, 191, 741, 741, 741, 1024), allowed = (0..6).toSet())
        assertEquals(0x70L, cores.runMask)
        assertEquals(3, cores.runCount)
    }

    @Test
    fun noAllowedCoreFallsBackToAll() {
        assertEquals(0xf0L, Cores(listOf(191, 191, 191, 191, 741, 741, 741, 1024), allowed = emptySet()).runMask)
    }

    @Test
    fun readsTheKernelsCpuLists() {
        assertEquals(setOf(0, 1, 2, 3, 6), Cores.cpuList(" 0-3,6\n"))
        assertEquals(setOf(5), Cores.cpuList("5"))
        assertEquals(null, Cores.cpuList("x"))
    }

    @Test
    fun aSingleCoreRunsOne() {
        assertEquals(1, Cores(listOf(1024)).runCount)
        assertEquals(1, Cores(emptyList()).runCount)
        assertEquals(0L, Cores(emptyList()).runMask)
    }
}
