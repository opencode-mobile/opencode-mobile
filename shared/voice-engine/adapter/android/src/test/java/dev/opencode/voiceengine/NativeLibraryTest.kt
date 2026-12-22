package dev.opencode.voiceengine

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which libvoiceengine variant a CPU gets, from the features its kernel reports (AT_HWCAP, AT_HWCAP2). */
class NativeLibraryTest {
    private fun bits(vararg n: Int) = n.fold(0L) { mask, bit -> mask or (1L shl bit) }

    // fp asimd evtstrm aes pmull sha1 sha2 crc32: a Cortex-A53 (ARMv8.0).
    private val armv80 = bits(0, 1, 2, 3, 4, 5, 6, 7)

    // ...atomics fphp asimdhp cpuid asimdrdm lrcpc dcpop asimddp: a Cortex-A55 or A76 (ARMv8.2 with dotprod).
    private val armv82 = armv80 or bits(8, 9, 10, 11, 12, 15, 16, 20)

    @Test
    fun anArmv80CpuGetsTheBaseline() = assertEquals("armv8", NativeLibrary.pick(armv80, 0).name)

    @Test
    fun aDotProductCpuGetsDotprod() = assertEquals("dotprod", NativeLibrary.pick(armv82, 0).name)

    @Test
    fun anI8mmCpuGetsDotprod() = assertEquals("dotprod", NativeLibrary.pick(armv82, bits(13)).name)

    @Test
    fun dotProductWithoutHalfPrecisionGetsTheBaseline() = assertEquals("armv8", NativeLibrary.pick(armv82 and bits(9, 10).inv(), 0).name)

    @Test
    fun dotProductWithoutCrc32GetsTheBaseline() = assertEquals("armv8", NativeLibrary.pick(armv82 and bits(7).inv(), 0).name)

    @Test
    fun theBaselineIsLastAndRunsAnywhere() {
        val baseline = NativeLibrary.variants.last()
        assertEquals("voiceengine", baseline.library)
        assertEquals(true, baseline.runsOn(0, 0))
    }
}
