package com.v2ray.ang.ui.shortcut

import android.app.Activity
import android.os.Bundle
import com.v2ray.ang.AppConfig
import com.v2ray.ang.service.AutoConnectService
import com.v2ray.ang.util.LogUtil

/** Invisible activity behind the app icon shortcut and the home screen widget: starts the best-server flow. */
class ScAutoConnectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            AutoConnectService.start(applicationContext)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "ScAutoConnectActivity: failed to start the flow", e)
        }
        finish()
    }
}
