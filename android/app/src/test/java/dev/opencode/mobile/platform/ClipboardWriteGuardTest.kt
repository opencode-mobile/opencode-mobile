package dev.opencode.mobile.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ClipboardWriteGuardTest {
    /** Stands in for android.os.TransactionTooLargeException, which a JVM test cannot construct. */
    private class FakeTooLarge : Exception()

    private val isSizeFailure: (RuntimeException) -> Boolean = { it.hasCauseOfType(FakeTooLarge::class.java) }

    @Test
    fun `writes a clip that fits`() {
        var writes = 0
        val result = ClipboardWriteGuard.write(chars = 12, isSizeFailure = isSizeFailure) { writes++ }

        assertEquals(ClipboardWriteResult.Copied, result)
        assertEquals(1, writes)
    }

    @Test
    fun `writes a clip of exactly the cap`() {
        var writes = 0
        val result =
            ClipboardWriteGuard.write(chars = ClipboardWriteGuard.MAX_CLIP_CHARS.toLong(), isSizeFailure = isSizeFailure) {
                writes++
            }

        assertEquals(ClipboardWriteResult.Copied, result)
        assertEquals(1, writes)
    }

    @Test
    fun `refuses a clip over the cap without calling the system`() {
        var writes = 0
        val result =
            ClipboardWriteGuard.write(chars = ClipboardWriteGuard.MAX_CLIP_CHARS + 1L, isSizeFailure = isSizeFailure) {
                writes++
            }

        assertEquals(ClipboardWriteResult.TooLarge, result)
        assertEquals(0, writes)
    }

    @Test
    fun `refuses the clip size that crashed in 1223`() {
        // The crash was a 1,044,416-byte parcel: about 520,000 UTF-16 chars.
        assertFalse(ClipboardWriteGuard.fits(520_000))
    }

    @Test
    fun `cap keeps the UTF-16 text under half the Binder buffer`() {
        val binderBufferBytes = 1024 * 1024
        assertTrue(ClipboardWriteGuard.MAX_CLIP_CHARS * 2 <= binderBufferBytes / 2)
    }

    @Test
    fun `turns a wrapped transaction-size failure into TooLarge`() {
        val result =
            ClipboardWriteGuard.write(chars = 10, isSizeFailure = isSizeFailure) {
                // ClipboardManager.setPrimaryClip rethrows the Binder failure wrapped like this.
                throw RuntimeException(FakeTooLarge())
            }

        assertEquals(ClipboardWriteResult.TooLarge, result)
    }

    @Test
    fun `rethrows a failure that is not about size`() {
        val failure = SecurityException("not allowed")
        try {
            ClipboardWriteGuard.write(chars = 10, isSizeFailure = isSizeFailure) { throw failure }
            fail("expected the failure to propagate")
        } catch (error: SecurityException) {
            assertSame(failure, error)
        }
    }

    @Test
    fun `finds a cause deep in the chain`() {
        val error = RuntimeException(IllegalStateException(FakeTooLarge()))

        assertTrue(error.hasCauseOfType(FakeTooLarge::class.java))
        assertFalse(error.hasCauseOfType(IllegalArgumentException::class.java))
    }

    @Test
    fun `stops on a cause cycle`() {
        val first = RuntimeException("first")
        val second = IllegalStateException("second", first)
        first.initCause(second)

        assertFalse(first.hasCauseOfType(FakeTooLarge::class.java))
    }
}
