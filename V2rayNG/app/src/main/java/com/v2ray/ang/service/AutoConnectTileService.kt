package com.v2ray.ang.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.handler.AppLocaleManager
import com.v2ray.ang.handler.AutoConnectStatus
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils

/**
 * Quick settings tile that runs the "connect to the best server" flow without opening the app.
 * While the flow runs the tile is active and shows the current step under its name.
 */
class AutoConnectTileService : TileService() {

    private var receiver: BroadcastReceiver? = null

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(newBase?.let(AppLocaleManager::localizedContext))
    }

    override fun onStartListening() {
        super.onStartListening()
        render()
        val newReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = render()
        }
        receiver = newReceiver
        ContextCompat.registerReceiver(
            applicationContext, newReceiver, IntentFilter(AppConfig.BROADCAST_ACTION_AUTO_CONNECT), Utils.receiverFlags()
        )
    }

    override fun onStopListening() {
        super.onStopListening()
        try {
            receiver?.let { applicationContext.unregisterReceiver(it) }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "AutoConnectTileService: failed to unregister receiver", e)
        }
        receiver = null
    }

    private fun render() {
        val tile = qsTile ?: return
        val status = AutoConnectStatus.read()
        val name = getString(R.string.auto_tile_name)
        tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_flash_on_24dp)
        tile.state = if (status.running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val text = status.text.ifEmpty { null }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = name
            tile.subtitle = text
        } else {
            tile.label = if (text != null) "$name: $text" else name
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        // A tap while the flow is running cancels it (the service handles that); otherwise it starts.
        try {
            AutoConnectService.start(applicationContext)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "AutoConnectTileService: failed to start the flow", e)
            AutoConnectStatus.publish(applicationContext, false, getString(R.string.toast_failure))
        }
    }
}
