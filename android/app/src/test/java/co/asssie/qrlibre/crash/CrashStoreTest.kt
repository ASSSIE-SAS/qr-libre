package co.asssie.qrlibre.crash

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrashStoreTest {
    @Test
    fun write_read_and_clear_round_trip() {
        val dir = Files.createTempDirectory("qr-libre-crash").toFile()
        val store = CrashStore(crashFile(dir))
        assertNull(store.read())
        store.write("report")
        assertEquals("report", store.read())
        store.clear()
        assertNull(store.read())
        dir.deleteRecursively()
    }
}
