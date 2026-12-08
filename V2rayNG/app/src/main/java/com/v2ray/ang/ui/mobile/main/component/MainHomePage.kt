package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.extension.toTrafficString
import com.v2ray.ang.ui.mobile.compose.colorFabActive
import com.v2ray.ang.ui.mobile.compose.colorFabInactiveDark
import com.v2ray.ang.ui.mobile.compose.colorFabInactiveLight
import com.v2ray.ang.ui.mobile.main.MainAction

/** Account information of the subscription shown on the home page. */
data class HomeUsage(
    val title: String,
    val used: Long,
    val total: Long, // 0 = unlimited
    val expireEpochSeconds: Long, // 0 = no expiry
)

private val CONNECT_BUTTON_SIZE = 120.dp
private val AUTO_BUTTON_SIZE = 88.dp

/** Slim top bar of the home page: only the drawer button and the title. */
@Composable
fun MainHomeTopBar(onMenuClick: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onMenuClick) {
                Icon(painterResource(R.drawable.ic_menu_24dp), stringResource(R.string.app_name))
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge
            )
        }
    }
}

/**
 * Home page: remaining traffic of the subscription, the connection status and two big buttons
 * (best server and connect).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainHomePage(
    displayText: String,
    serverName: String?,
    usage: HomeUsage?,
    isRunning: Boolean,
    isAutoConnecting: Boolean,
    isDarkTheme: Boolean,
    onAction: (MainAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        UsageCard(usage)

        // Status card: the selected server and the last status/test message; tap to test the server.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            onClick = { onAction(MainAction.TestCurrentServer) }
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = serverName ?: stringResource(R.string.home_no_server),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1
                )
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }

        Row(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Best server button: tap to run, long-press for its options.
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(AUTO_BUTTON_SIZE)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .combinedClickable(
                            onClick = { onAction(MainAction.AutoConnectBest) },
                            onLongClick = { onAction(MainAction.OpenAutoConnectOptions) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isAutoConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(40.dp),
                            strokeWidth = 4.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_flash_on_24dp),
                            contentDescription = stringResource(R.string.acc_auto_connect),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.acc_auto_connect),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.size(width = AUTO_BUTTON_SIZE + 24.dp, height = 36.dp)
                )
            }

            // Connect / disconnect button.
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FloatingActionButton(
                    onClick = { onAction(MainAction.ToggleService) },
                    modifier = Modifier.size(CONNECT_BUTTON_SIZE),
                    shape = CircleShape,
                    containerColor = if (isRunning) colorFabActive
                    else if (isDarkTheme) colorFabInactiveDark
                    else colorFabInactiveLight
                ) {
                    Icon(
                        painter = painterResource(if (isRunning) R.drawable.ic_stop_24dp else R.drawable.ic_play_24dp),
                        contentDescription = stringResource(if (isRunning) R.string.acc_stop else R.string.acc_start),
                        tint = Color.White,
                        modifier = Modifier.size(52.dp)
                    )
                }
                Text(
                    text = stringResource(if (isRunning) R.string.acc_stop else R.string.acc_start),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.size(width = CONNECT_BUTTON_SIZE, height = 36.dp)
                )
            }
        }

        Text(
            text = stringResource(R.string.home_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun UsageCard(usage: HomeUsage?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (usage == null) {
                Text(
                    text = stringResource(R.string.home_no_usage),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                return@Column
            }

            Text(
                text = usage.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
            if (usage.total > 0L) {
                val remaining = (usage.total - usage.used).coerceAtLeast(0L)
                Text(
                    text = stringResource(R.string.home_remaining),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = remaining.toTrafficString(),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                LinearProgressIndicator(
                    progress = { (usage.used.toFloat() / usage.total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Text(
                    text = stringResource(R.string.home_used_of, usage.used.toTrafficString(), usage.total.toTrafficString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            } else {
                Text(
                    text = stringResource(R.string.sub_info_unlimited),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = usage.used.toTrafficString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            if (usage.expireEpochSeconds > 0L) {
                val daysLeft = ((usage.expireEpochSeconds * 1000L - System.currentTimeMillis()) / DAY_MILLIS).toInt()
                Text(
                    text = when {
                        usage.expireEpochSeconds * 1000L <= System.currentTimeMillis() -> stringResource(R.string.home_expired)
                        daysLeft <= 0 -> stringResource(R.string.home_expires_today)
                        else -> stringResource(R.string.home_expire_days, daysLeft)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
