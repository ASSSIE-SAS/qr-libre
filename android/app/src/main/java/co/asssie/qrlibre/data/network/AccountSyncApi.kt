package co.asssie.qrlibre.data.network

import co.asssie.qrlibre.domain.AccountPreferences
import org.json.JSONException
import org.json.JSONObject
import java.util.Base64

private const val HTTP_OK = 200
private const val HTTP_NO_CONTENT = 204

/** What the account has stored; a null value was never uploaded. */
internal data class AccountSyncState(
    val avatarVersion: String?,
    val preferences: AccountPreferences?,
)

/** Null when it cannot be read, also on a backend without the route. */
internal fun BackendClient.accountSyncState(token: String): AccountSyncState? {
    val response = send("GET", "/v1/account/sync", token)
    if (response.code != HTTP_OK) return null
    return try {
        val json = JSONObject(response.body)
        AccountSyncState(
            avatarVersion = json.string("avatar_version").takeIf { it.isNotEmpty() },
            preferences =
                json.optJSONObject("preferences")?.let {
                    AccountPreferences(
                        darkTheme = it.getBoolean("dark_theme"),
                        dayStartHour = it.getInt("day_start_hour"),
                        dayEndHour = it.getInt("day_end_hour"),
                        hideBalance = it.getBoolean("hide_balance"),
                    )
                },
        )
    } catch (_: JSONException) {
        null
    }
}

internal fun BackendClient.downloadAvatar(token: String): ByteArray? {
    val response = send("GET", "/v1/account/avatar", token)
    if (response.code != HTTP_OK) return null
    return try {
        Base64.getDecoder().decode(JSONObject(response.body).getString("image"))
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

internal fun BackendClient.uploadAvatar(
    token: String,
    image: ByteArray,
): Boolean {
    val body = JSONObject().put("image", Base64.getEncoder().encodeToString(image)).toString()
    return send("PUT", "/v1/account/avatar", token, body).code == HTTP_OK
}

internal fun BackendClient.uploadPreferences(
    token: String,
    preferences: AccountPreferences,
): Boolean {
    val body =
        JSONObject()
            .put("dark_theme", preferences.darkTheme)
            .put("day_start_hour", preferences.dayStartHour)
            .put("day_end_hour", preferences.dayEndHour)
            .put("hide_balance", preferences.hideBalance)
            .toString()
    return send("PUT", "/v1/account/preferences", token, body).code == HTTP_NO_CONTENT
}
