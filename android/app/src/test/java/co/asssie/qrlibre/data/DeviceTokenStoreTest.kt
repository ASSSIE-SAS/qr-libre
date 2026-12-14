package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.preferences.isUnreadableToken
import java.io.IOException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only a token that can never be read again unlinks the phone. */
class DeviceTokenStoreTest {

    @Test
    fun aDamagedTokenEndsThePairing() {
        assertTrue(isUnreadableToken(AEADBadTagException()))
        assertTrue(isUnreadableToken(IllegalArgumentException("bad base64")))
    }

    @Test
    fun aKeystoreThatDoesNotAnswerKeepsThePairing() {
        listOf(KeyStoreException(), InvalidKeyException(), IOException(), IllegalStateException())
            .forEach { error -> assertFalse(error.toString(), isUnreadableToken(error)) }
    }
}
