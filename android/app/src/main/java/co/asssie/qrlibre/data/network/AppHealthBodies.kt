package co.asssie.qrlibre.data.network

import co.asssie.qrlibre.domain.AppHealthState
import org.json.JSONObject

/** Body of `PUT /v1/me/app-state` (#16): fixed values only. */
internal fun appStateBody(state: AppHealthState): String =
    JSONObject()
        .put("notification_access", state.notificationAccess)
        .put("post_notifications", state.postNotifications)
        .put("battery_unrestricted", state.batteryUnrestricted)
        .put("speaker", state.speaker.wire)
        .toString()
