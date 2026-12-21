package co.asssie.qrlibre.ui

/**
 * Every surface the app can show. Historial is the shell's root surface: the
 * bottom bar's [RootTab] decides whether that root paints Inicio, QR or the
 * history list. Settings, Apps and Privacy are one level deep; Pairing, Display,
 * Legal and Validation live under Settings, so back there returns to Settings
 * instead of jumping home.
 */
internal enum class Dest {
    HISTORY,
    SETTINGS,
    ACCOUNT,
    ACCOUNT_REGISTER,
    PAIRING,
    DISPLAY,
    APPS,
    PRIVACY,
    VALIDATION,
    LEGAL,
    DATA,
}

/**
 * Destination reached by system back. A null result means the shell has
 * nothing older to show, so the activity is allowed to finish.
 */
internal fun backDestination(current: Dest): Dest? =
    when (current) {
        Dest.HISTORY -> null
        Dest.ACCOUNT_REGISTER -> Dest.ACCOUNT
        Dest.PAIRING, Dest.DISPLAY, Dest.VALIDATION, Dest.LEGAL, Dest.DATA, Dest.ACCOUNT -> Dest.SETTINGS
        Dest.SETTINGS, Dest.APPS, Dest.PRIVACY -> Dest.HISTORY
    }

/**
 * The gear is the single visible entry to Settings, so it always resolves to
 * that screen. Tapping it again cannot stack a second copy.
 */
internal fun gearDestination(current: Dest): Dest =
    when (current) {
        Dest.HISTORY, Dest.SETTINGS, Dest.ACCOUNT, Dest.ACCOUNT_REGISTER, Dest.PAIRING, Dest.DISPLAY,
        Dest.APPS, Dest.PRIVACY, Dest.VALIDATION, Dest.LEGAL, Dest.DATA,
        -> Dest.SETTINGS
    }
