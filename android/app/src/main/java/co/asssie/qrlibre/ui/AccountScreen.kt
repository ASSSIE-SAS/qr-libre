@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R

@Composable
private fun ActiveAccountBody(
    modifier: Modifier,
    state: AccountScreenState,
    onOpenValidation: () -> Unit,
) {
    val fallbackName = stringResource(R.string.profile_default_name)
    var showUnlinkDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        AccountSectionLabel(stringResource(R.string.account_profile_section))
        AccountHeaderCard(state = state, fallbackName = fallbackName)
        Spacer(Modifier.height(18.dp))
        AccountSyncCard()
        Spacer(Modifier.height(18.dp))
        AccountValidationCard(
            state = state,
            onOpenValidation = onOpenValidation,
            onUnlink = { showUnlinkDialog = true },
        )
        Spacer(Modifier.height(22.dp))
        AccountLogoutButton(
            busy = state.busy,
            onClick = { showLogoutDialog = true },
        )
        Spacer(Modifier.height(8.dp))
        AccountDeleteButton(
            enabled = !state.busy && !state.deletion.busy,
            onClick = state.deletion::open,
        )
    }
    if (state.editingName) {
        AccountNameDialog(state = state)
    }
    AccountDeletionDialog(state = state.deletion, email = state.accountEmail)
    if (showUnlinkDialog) {
        UnlinkMerchantDialog(
            onDismiss = { showUnlinkDialog = false },
            onConfirm = {
                showUnlinkDialog = false
                state.unlinkMerchant()
            },
        )
    }
    if (showLogoutDialog) {
        LogoutAccountDialog(
            onDismiss = { showLogoutDialog = false },
            onConfirm = {
                showLogoutDialog = false
                state.logout()
            },
        )
    }
}

@Composable
private fun AccountBody(
    modifier: Modifier,
    onOpenValidation: () -> Unit,
    onOpenRegister: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(context) { AccountScreenState(context, scope) }
    val session = state.session
    LaunchedEffect(session?.token) {
        state.loadProfile()
    }
    if (session == null) {
        Column(modifier = modifier) {
            LockedAccountContent(
                state = state,
                onOpenRegister = onOpenRegister,
            )
        }
    } else {
        ActiveAccountBody(
            modifier = modifier,
            state = state,
            onOpenValidation = onOpenValidation,
        )
    }
}

/** Dedicated Mi cuenta screen: locked until an account session exists. */
@Composable
internal fun AccountScreen(
    onBack: () -> Unit,
    onOpenValidation: () -> Unit,
    onOpenRegister: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.settings_section_account),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        AccountBody(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            onOpenValidation = onOpenValidation,
            onOpenRegister = onOpenRegister,
        )
    }
}
