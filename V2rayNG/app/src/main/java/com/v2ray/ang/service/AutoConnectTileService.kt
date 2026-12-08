package com.v2ray.ang.service

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.handler.AppLocaleManager
import com.v2ray.ang.util.LogUtil

/** Quick settings tile that runs the "connect to the best server" flow without opening the app. */
class AutoConnectTileService : TileService() {

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(newBase?.let(AppLocaleManager::localizedContext))
    }

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            icon = Icon.createWithResource(applicationContext, R.drawable.ic_flash_on_24dp)
            label = getString(R.string.auto_tile_name)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(applicationContext, AutoConnectService::class.java)
            .putExtra(AutoConnectService.EXTRA_WAS_RUNNING, CoreServiceManager.isRunning())
        try {
            ContextCompat.startForegroundService(applicationContext, intent)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "AutoConnectTileService: failed to start the flow", e)
        }
    }
}
