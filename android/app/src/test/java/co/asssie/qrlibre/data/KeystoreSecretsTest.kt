package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.persistence.KeystoreSecrets

class KeystoreSecretsTest {

    @Test
    fun legacyPlaintextIsReturnedUnchanged() {
        // A value written before sealing existed must still be readable so the
        // upgrade does not unpair a phone.
        assertEquals("abc123DEF", KeystoreSecrets.open("abc123DEF"))
    }

    @Test
    fun onlyPrefixedValuesAreSealed() {
        assertTrue(KeystoreSecrets.isSealed("v2:AAAA"))
        assertFalse(KeystoreSecrets.isSealed("plain-base64url"))
    }
}
