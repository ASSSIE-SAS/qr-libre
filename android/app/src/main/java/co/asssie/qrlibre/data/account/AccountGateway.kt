package co.asssie.qrlibre.data.account

import android.content.Context
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.network.AccountActionResult
import co.asssie.qrlibre.data.network.AccountDeletionResult
import co.asssie.qrlibre.data.network.AccountProfileResult
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.confirmAccountDeletion
import co.asssie.qrlibre.data.network.requestAccountDeletion

/** Account server calls behind Mi cuenta; replaceable in tests. */
internal interface AccountGateway {
    fun accountMe(token: String): AccountProfileResult

    fun updateAccountName(
        token: String,
        displayName: String,
    ): AccountProfileResult

    fun unlinkMerchant(token: String): AccountActionResult

    fun logoutAccount(token: String): Boolean

    fun requestDeletion(token: String): AccountDeletionResult

    fun confirmDeletion(
        token: String,
        code: String,
    ): AccountDeletionResult
}

internal class BackendAccountGateway(
    context: Context,
) : AccountGateway {
    private val client = BackendClient(signer = DeviceAttestation(context.applicationContext))

    override fun accountMe(token: String): AccountProfileResult = client.accountMe(token)

    override fun updateAccountName(
        token: String,
        displayName: String,
    ): AccountProfileResult = client.updateAccountName(token, displayName)

    override fun unlinkMerchant(token: String): AccountActionResult = client.unlinkMerchant(token)

    override fun logoutAccount(token: String): Boolean = client.logoutAccount(token)

    override fun requestDeletion(token: String): AccountDeletionResult = client.requestAccountDeletion(token)

    override fun confirmDeletion(
        token: String,
        code: String,
    ): AccountDeletionResult = client.confirmAccountDeletion(token, code)
}
