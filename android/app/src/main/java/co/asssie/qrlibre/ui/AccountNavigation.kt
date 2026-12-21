package co.asssie.qrlibre.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalOpenAccount = staticCompositionLocalOf<() -> Unit> { {} }

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
internal fun ProvideOpenAccount(
    onOpenAccount: () -> Unit,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalOpenAccount provides onOpenAccount, content = content)
}
