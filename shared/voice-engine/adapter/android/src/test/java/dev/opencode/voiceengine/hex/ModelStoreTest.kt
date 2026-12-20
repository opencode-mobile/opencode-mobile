package dev.opencode.voiceengine.hex

import java.io.File
import java.io.FileOutputStream
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Delete download while a transfer runs: a download asked for at once starts, and the stopped transfer, still unwinding,
 * never touches the new one's part file or state. No network: the transfers are their start, file access and end. */
class ModelStoreTest {
    // opencode: Hex's ModelStore.english, made here since the fixed models live in models.json.
    private val store = ModelStore("parakeet-tdt_ctc-110m", 135373280L, "7dd44c74a331d788a4e5f8b16913b3feb29ced22cf5613aad0e0f6cd30516296",
        "https://huggingface.co/handy-computer/parakeet-tdt_ctc-110m-gguf/resolve/1c3f0d5378fdd358905cc410a93ed9e64f52d170/parakeet-tdt_ctc-110m-Q8_0.gguf",
        "gguf", wifiFirst = true)
    private fun part(dir: File) = File(dir, store.fileName.substringBeforeLast('.') + ".part")

    @Test fun aDownloadAskedForRightAfterADeleteStartsAndTheStoppedOneLeavesItsFileAlone() {
        val dir = createTempDirectory().toFile()
        val part = part(dir)
        val old = store.begin()
        store.owned(old) { part.writeBytes(byteArrayOf(9, 9)) }
        assertTrue(store.downloading)
        store.deleteIn(dir)
        assertFalse("a delete frees the store at once", store.downloading)
        assertFalse(part.exists())
        val new = store.begin()
        store.owned(new) { part.writeBytes(byteArrayOf(1, 2, 3)) }
        // The stopped transfer can't delete, truncate or write the new one's part file.
        assertThrows(ModelStore.Deleted::class.java) { store.owned(old) { part.delete() } }
        assertThrows(ModelStore.Deleted::class.java) { store.owned(old) { FileOutputStream(part, false).close() } }
        assertEquals(3L, part.length())
        // Its end leaves the new download's file and state alone; the new one's own end frees the store.
        assertTrue(store.endedStopped(old, dir))
        assertTrue(part.exists())
        assertTrue(store.downloading)
        assertFalse(store.endedStopped(new, dir))
        assertFalse(store.downloading)
        store.deleteIn(dir)
    }

    @Test fun aStoppedTransferWithNothingAfterItClearsWhatItWroteLast() {
        val dir = createTempDirectory().toFile()
        val part = part(dir)
        val old = store.begin()
        store.deleteIn(dir)
        part.writeBytes(byteArrayOf(1)) // a last write already under way when the delete came
        assertTrue(store.endedStopped(old, dir))
        assertFalse(part.exists())
        assertEquals(ModelStore.State.Available, store.state.value)
        assertFalse(store.downloading)
    }
}
