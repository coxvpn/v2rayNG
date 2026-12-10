package com.v2ray.ang.handler

import android.content.Context
import android.content.Intent
import com.v2ray.ang.AppConfig

/**
 * Progress of the "connect to the best server" flow, written by AutoConnectService and shown by the
 * quick settings tile (they live in different processes, so it goes through storage plus a broadcast).
 */
object AutoConnectStatus {
    data class State(val running: Boolean, val text: String)

    /** A running flag that was not refreshed for this long is ignored (e.g. the service was killed). */
    private const val STALE_MS = 90_000L

    fun publish(context: Context, running: Boolean, text: String) {
        MmkvManager.encodeSettings(AppConfig.PREF_AUTO_CONNECT_STATUS_TEXT, text)
        MmkvManager.encodeSettings(AppConfig.PREF_AUTO_CONNECT_STATUS_RUNNING, running)
        MmkvManager.encodeSettings(AppConfig.PREF_AUTO_CONNECT_STATUS_TIME, System.currentTimeMillis().toString())
        try {
            context.sendBroadcast(Intent(AppConfig.BROADCAST_ACTION_AUTO_CONNECT).setPackage(AppConfig.ANG_PACKAGE))
        } catch (_: Exception) {
            // the tile reads the stored status the next time it is shown
        }
    }

    fun read(): State {
        val text = MmkvManager.decodeSettingsString(AppConfig.PREF_AUTO_CONNECT_STATUS_TEXT, "").orEmpty()
        val savedRunning = MmkvManager.decodeSettingsBool(AppConfig.PREF_AUTO_CONNECT_STATUS_RUNNING, false)
        val time = MmkvManager.decodeSettingsString(AppConfig.PREF_AUTO_CONNECT_STATUS_TIME, "0")?.toLongOrNull() ?: 0L
        val fresh = System.currentTimeMillis() - time < STALE_MS
        return State(running = savedRunning && fresh, text = text)
    }
}
