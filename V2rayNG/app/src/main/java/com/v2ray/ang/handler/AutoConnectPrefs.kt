package com.v2ray.ang.handler

import com.v2ray.ang.AppConfig
import com.v2ray.ang.ui.mobile.main.AutoConnectSettings

/** Persistent options of the "connect to the best server" flow (shared by the app button and the tile). */
object AutoConnectPrefs {
    fun load() = AutoConnectSettings(
        regions = MmkvManager.decodeSettingsStringSet(AppConfig.PREF_AUTO_CONNECT_REGIONS)?.toSet().orEmpty(),
        targetCount = MmkvManager.decodeSettingsInt(AppConfig.PREF_AUTO_CONNECT_COUNT, 5),
        updateSubscription = MmkvManager.decodeSettingsBool(AppConfig.PREF_AUTO_CONNECT_UPDATE_SUB, true),
    )

    fun save(settings: AutoConnectSettings) {
        MmkvManager.encodeSettings(AppConfig.PREF_AUTO_CONNECT_REGIONS, settings.regions.toMutableSet())
        MmkvManager.encodeSettings(AppConfig.PREF_AUTO_CONNECT_COUNT, settings.targetCount)
        MmkvManager.encodeSettings(AppConfig.PREF_AUTO_CONNECT_UPDATE_SUB, settings.updateSubscription)
    }
}
