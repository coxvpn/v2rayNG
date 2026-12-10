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
import com.v2ray.ang.handler.AutoConnectStatus
import com.v2ray.ang.handler.BestServerPicker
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
import java.util.concurrent.ConcurrentHashMap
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
        if (!failed) AutoConnectStatus.publish(this, false, "") // idle again (cancelled or finished)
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
        val skipUpdate = intent?.getBooleanExtra(EXTRA_SKIP_UPDATE, false) == true
        failed = false
        AutoConnectStatus.publish(this, true, getString(R.string.auto_step_starting))
        runJob = serviceScope.launch {
            try {
                runFlow(wasRunning, skipUpdate)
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

    private suspend fun runFlow(wasRunning: Boolean, skipUpdate: Boolean) {
        val settings = AutoConnectPrefs.load()
        val groupId = MmkvManager.decodeSettingsString(AppConfig.CACHE_SUBSCRIPTION_ID, "").orEmpty()

        // 1) Disconnect, so that every following network request goes out directly.
        if (wasRunning && !stopCore()) {
            fail(getString(R.string.toast_failure))
            return
        }

        // 2) Update subscriptions (optional); a slow server must not block the flow.
        if (settings.updateSubscription && !skipUpdate) updateSubscriptions(groupId)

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
        val firstResults = runTest(candidates, settings.targetCount)

        // 4b) Optional: test the best three twice more and prefer the steadiest of them.
        var verifiedGuid: String? = null
        if (settings.verifyTop) {
            val top = firstResults.filterValues { it > 0L }.entries
                .sortedBy { it.value }
                .take(BestServerPicker.VERIFY_TOP)
                .map { it.key }
            if (top.size > 1) {
                notifyStep(R.string.auto_step_verify)
                val samples = top.associateWith { mutableListOf(firstResults.getValue(it)) }
                repeat(BestServerPicker.VERIFY_ROUNDS) {
                    val round = runTest(top, 0, announce = false)
                    top.forEach { guid -> samples.getValue(guid).add(round[guid] ?: -1L) }
                }
                verifiedGuid = BestServerPicker.pick(samples)
                BestServerPicker.restoreDelays(samples)
            }
        }

        // 5) Sort by test result, then remove the invalid ones among the servers we tested.
        notifyStep(R.string.auto_step_sort)
        val subs = if (groupId.isEmpty()) MmkvManager.decodeSubsList() else listOf(groupId)
        subs.forEach { AngConfigManager.sortByTestResultsForSub(it) }
        notifyStep(R.string.auto_step_remove_invalid)
        candidates.forEach { MmkvManager.removeInvalidServer(it) }

        // 6) Connect to the lowest positive delay.
        val bestGuid = verifiedGuid ?: candidates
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

    /** @return the delay of every server that answered (a value <= 0 means it failed). */
    private suspend fun runTest(guids: List<String>, targetCount: Int, announce: Boolean = true): Map<String, Long> {
        if (announce) notifyStep(R.string.auto_step_test)
        guids.forEach { MmkvManager.encodeServerTestDelayMillis(it, 0L) } // forget stale results
        val results = ConcurrentHashMap<String, Long>()
        val done = CompletableDeferred<Unit>()
        val healthy = AtomicInteger(0)
        val testWorker = RealPingWorkerService(
            context = this,
            guids = guids,
            onEvent = { event ->
                when (event) {
                    is RealPingEvent.Progress -> {
                        if (announce) {
                            NotificationHelper.notify(
                                NotificationChannelType.CORE_TEST,
                                this@AutoConnectService,
                                getString(R.string.auto_step_test),
                                event.text
                            )
                            AutoConnectStatus.publish(
                                this@AutoConnectService, true,
                                "${getString(R.string.auto_step_test)} ${event.text}"
                            )
                        }
                    }

                    is RealPingEvent.Result -> {
                        MmkvManager.encodeServerTestDelayMillis(event.guid, event.delayMillis)
                        results[event.guid] = event.delayMillis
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
        return results
    }

    private fun notifyStep(resId: Int) {
        AutoConnectStatus.publish(this, true, getString(resId))
        NotificationHelper.notify(
            NotificationChannelType.CORE_TEST,
            this,
            getString(R.string.app_name),
            getString(resId)
        )
    }

    private fun fail(message: String) {
        failed = true
        AutoConnectStatus.publish(this, false, message)
        NotificationHelper.notify(
            NotificationChannelType.CORE_TEST,
            this,
            getString(R.string.acc_auto_connect),
            message
        )
    }

    companion object {
        const val EXTRA_WAS_RUNNING = "wasRunning"
        const val EXTRA_SKIP_UPDATE = "skipUpdate"

        /** Starts the flow. Call it from the :daemon process (tile, shortcut), where the core state is known. */
        fun start(context: Context) {
            if (!AutoConnectStatus.read().running) {
                AutoConnectStatus.publish(context, true, context.getString(R.string.auto_step_starting))
            }
            val intent = Intent(context, AutoConnectService::class.java)
                .putExtra(EXTRA_WAS_RUNNING, com.v2ray.ang.core.CoreServiceManager.isRunning())
            ContextCompat.startForegroundService(context, intent)
        }
        private const val STOP_TIMEOUT_MS = 8_000L
        private const val AFTER_STOP_DELAY_MS = 800L
        private const val UPDATE_TIMEOUT_MS = 25_000L
        private const val TEST_TIMEOUT_MS = 5 * 60_000L
    }
}
