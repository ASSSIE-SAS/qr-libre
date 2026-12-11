package co.asssie.qrlibre.data.preferences
import android.content.Context

/** Persists whether the first-run onboarding was completed or skipped. */
class OnboardingStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun seen(): Boolean = preferences.getBoolean(KEY_SEEN, false)

    fun markSeen() {
        preferences.edit().putBoolean(KEY_SEEN, true).apply()
    }

    private companion object {
        const val PREFS_NAME = "onboarding"
        const val KEY_SEEN = "seen"
    }
}
