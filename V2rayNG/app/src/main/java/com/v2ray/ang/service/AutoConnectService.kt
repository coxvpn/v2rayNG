package com.v2ray.ang.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.CoreNativeManager
import com.v2ray.ang.core.LauncherManager
import com.v2ray.ang.dto.RealPingEvent
import com.v2ray.ang.dto.entities.SubscriptionCache
import com.v2ray.ang.enums.NotificationChannelType
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.handler.AppLocaleManager
import com.v2ray.ang.handler.AutoConnectPrefs
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.helper.NotificationHelper
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.RegionUtil
import com.v2ray.ang.util.Utils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/**
 * Headless version of the "connect to the best server" button, started from the quick settings tile:
 * disconnect -> update subscription -> real delay test -> sort -> remove invalid -> connect to the fastest.
 * Starting it again while it is running cancels it.
 */
class AutoConnectService : Service() {

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(newBase?.let(AppLocaleManager::localizedContext))
    }

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    @Volatile
    private var runJob: Job? = null

    @Volatile
    private var worker: RealPingWorkerService? = null

    /** Set when the flow ended with a problem; its notification then stays visible. */
    @Volatile
    private var failed = false

    override fun onCreate() {
        super.onCreate()
        CoreNativeManager.initCoreEnv(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        worker?.cancel()
        serviceJob.cancel()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationHelper.startForeground(
            this,
            NotificationChannelType.CORE_TEST,
            getString(R.string.app_name),
            getString(R.string.acc_auto_connect)
        )
        if (runJob?.isActive == true) {
            // Tapping the tile again cancels the running flow.
            stopSelf()
            return START_NOT_STICKY
        }

        val wasRunning = intent?.getBooleanExtra(EXTRA_WAS_RUNNING, false) == true
        failed = false
        runJob = serviceScope.launch {
            try {
                runFlow(wasRunning)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "AutoConnectService failed", e)
                fail(getString(R.string.toast_failure))
            } finally {
                if (failed) stopForeground(STOP_FOREGROUND_DETACH) // keep the problem notification
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runFlow(wasRunning: Boolean) {
        val settings = AutoConnectPrefs.load()
        val groupId = MmkvManager.decodeSettingsString(AppConfig.CACHE_SUBSCRIPTION_ID, "").orEmpty()

        // 1) Disconnect, so that every following network request goes out directly.
        if (wasRunning && !stopCore()) {
            fail(getString(R.string.toast_failure))
            return
        }

        // 2) Update subscriptions (optional); a slow server must not block the flow.
        if (settings.updateSubscription) updateSubscriptions(groupId)

        // 3) Servers of the chosen regions (all of them when none is chosen).
        val allGuids = if (groupId.isNotEmpty()) MmkvManager.decodeServerList(groupId) else MmkvManager.decodeAllServerList()
        val candidates = allGuids.filter { guid ->
            settings.regions.isEmpty() || regionOf(guid) in settings.regions
        }
        if (candidates.isEmpty()) {
            fail(getString(if (settings.regions.isEmpty()) R.string.auto_no_valid_server else R.string.auto_no_servers_in_region))
            return
        }

        // 4) Real delay test; stops as soon as the first N working servers have answered.
        runTest(candidates, settings.targetCount)

        // 5) Sort by test result, then remove the invalid ones among the servers we tested.
        notifyStep(R.string.auto_step_sort)
        val subs = if (groupId.isEmpty()) MmkvManager.decodeSubsList() else listOf(groupId)
        subs.forEach { AngConfigManager.sortByTestResultsForSub(it) }
        notifyStep(R.string.auto_step_remove_invalid)
        candidates.forEach { MmkvManager.removeInvalidServer(it) }

        // 6) Connect to the lowest positive delay.
        val bestGuid = candidates
            .mapNotNull { guid ->
                MmkvManager.decodeServerAffiliationInfo(guid)?.testDelayMillis?.takeIf { it > 0L }?.let { guid to it }
            }
            .minByOrNull { it.second }
            ?.first
        if (bestGuid == null) {
            fail(getString(R.string.auto_no_valid_server))
            return
        }
        notifyStep(R.string.auto_step_connect)
        LauncherManager.startService(this, bestGuid)
    }

    private fun regionOf(guid: String): String =
        RegionUtil.countryCodeOf(MmkvManager.decodeServerConfig(guid)?.remarks.orEmpty()).orEmpty()

    /** @return false if the core did not confirm that it stopped in time. */
    private suspend fun stopCore(): Boolean {
        notifyStep(R.string.auto_step_disconnect)
        val stopped = CompletableDeferred<Unit>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.getIntExtra("key", 0) == AppConfig.MSG_STATE_STOP_SUCCESS) stopped.complete(Unit)
            }
        }
        ContextCompat.registerReceiver(
            this, receiver, IntentFilter(AppConfig.BROADCAST_ACTION_ACTIVITY), Utils.receiverFlags()
        )
        val confirmed = try {
            LauncherManager.stopService(this)
            withTimeoutOrNull(STOP_TIMEOUT_MS) { stopped.await() } != null
        } finally {
            try {
                unregisterReceiver(receiver)
            } catch (_: Exception) {
                // already unregistered
            }
        }
        if (confirmed) delay(AFTER_STOP_DELAY_MS) // let the VPN interface go away
        return confirmed
    }

    private suspend fun updateSubscriptions(groupId: String) {
        notifyStep(R.string.auto_step_update_sub)
        val updated = CompletableDeferred<Unit>()
        // The update call blocks, so it runs on its own coroutine and we only wait for it with a limit.
        serviceScope.launch {
            try {
                if (groupId.isNotEmpty()) {
                    MmkvManager.decodeSubscription(groupId)?.let {
                        AngConfigManager.updateConfigViaSub(SubscriptionCache(groupId, it))
                    }
                } else {
                    AngConfigManager.updateConfigViaSubAll()
                }
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "AutoConnectService: subscription update failed", e)
            } finally {
                updated.complete(Unit)
            }
        }
        withTimeoutOrNull(UPDATE_TIMEOUT_MS) { updated.await() }
    }

    private suspend fun runTest(guids: List<String>, targetCount: Int) {
        notifyStep(R.string.auto_step_test)
        guids.forEach { MmkvManager.encodeServerTestDelayMillis(it, 0L) } // forget stale results
        val done = CompletableDeferred<Unit>()
        val healthy = AtomicInteger(0)
        val testWorker = RealPingWorkerService(
            context = this,
            guids = guids,
            onEvent = { event ->
                when (event) {
                    is RealPingEvent.Progress -> NotificationHelper.notify(
                        NotificationChannelType.CORE_TEST,
                        this@AutoConnectService,
                        getString(R.string.auto_step_test),
                        event.text
                    )

                    is RealPingEvent.Result -> {
                        MmkvManager.encodeServerTestDelayMillis(event.guid, event.delayMillis)
                        if (event.delayMillis > 0L && targetCount > 0 && healthy.incrementAndGet() >= targetCount) {
                            done.complete(Unit)
                        }
                    }

                    is RealPingEvent.Finish -> done.complete(Unit)
                }
            }
        )
        worker = testWorker
        try {
            testWorker.start()
            withTimeoutOrNull(TEST_TIMEOUT_MS) { done.await() }
        } finally {
            testWorker.cancel() // also stops the rest of the tests once enough servers answered
            worker = null
        }
    }

    private fun notifyStep(resId: Int) {
        NotificationHelper.notify(
            NotificationChannelType.CORE_TEST,
            this,
            getString(R.string.app_name),
            getString(resId)
        )
    }

    private fun fail(message: String) {
        failed = true
        NotificationHelper.notify(
            NotificationChannelType.CORE_TEST,
            this,
            getString(R.string.acc_auto_connect),
            message
        )
    }

    companion object {
        const val EXTRA_WAS_RUNNING = "wasRunning"
        private const val STOP_TIMEOUT_MS = 8_000L
        private const val AFTER_STOP_DELAY_MS = 800L
        private const val UPDATE_TIMEOUT_MS = 25_000L
        private const val TEST_TIMEOUT_MS = 5 * 60_000L
    }
}
