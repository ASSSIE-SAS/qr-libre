package co.asssie.qrlibre.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderVerifierTest {

    @Test
    fun aPlayInstalledNonDebuggableAppIsTrusted() {
        assertTrue(
            ProviderVerifier.isTrustedInstallSource(
                installer = "com.android.vending",
                isSystem = false,
                isDebuggable = false,
            ),
        )
    }

    @Test
    fun aPreinstalledSystemAppIsTrustedWhenItHasNoInstaller() {
        assertTrue(
            ProviderVerifier.isTrustedInstallSource(
                installer = null,
                isSystem = true,
                isDebuggable = false,
            ),
        )
    }

    @Test
    fun aSideloadedAppIsRejected() {
        assertFalse(
            ProviderVerifier.isTrustedInstallSource(
                installer = null,
                isSystem = false,
                isDebuggable = false,
            ),
        )
        assertFalse(
            ProviderVerifier.isTrustedInstallSource(
                installer = "com.example.sideload",
                isSystem = false,
                isDebuggable = false,
            ),
        )
    }

    @Test
    fun aDebuggableBuildIsRejectedEvenFromPlay() {
        assertFalse(
            ProviderVerifier.isTrustedInstallSource(
                installer = "com.android.vending",
                isSystem = false,
                isDebuggable = true,
            ),
        )
    }
}
