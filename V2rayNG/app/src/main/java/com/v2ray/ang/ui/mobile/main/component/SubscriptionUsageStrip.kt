package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.dto.entities.SubscriptionUsageInfo
import com.v2ray.ang.extension.toTrafficString

/**
 * One slim line above the list of configs: remaining traffic and time left of the subscription,
 * with a thin usage bar below it. It turns red when little traffic or time is left.
 * Tap it to update the subscription (and so refresh the numbers).
 */
@Composable
fun SubscriptionUsageStrip(
    usage: SubscriptionUsageInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = System.currentTimeMillis()
    val hasQuota = usage.total > 0L
    val remaining = (usage.total - usage.used).coerceAtLeast(0L)
    val fractionUsed = if (hasQuota) (usage.used.toFloat() / usage.total.toFloat()).coerceIn(0f, 1f) else 0f

    val hasExpiry = usage.expire > 0L
    val expired = hasExpiry && usage.expire * 1000L <= now
    val daysLeft = if (hasExpiry) ((usage.expire * 1000L - now) / DAY_MILLIS).toInt() else 0

    val lowTraffic = hasQuota && remaining * 10L < usage.total
    val lowTime = hasExpiry && daysLeft < 3
    val warn = expired || lowTraffic || lowTime
    val contentColor = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

    val trafficText = if (hasQuota) {
        stringResource(R.string.usage_strip_traffic, remaining.toTrafficString(), usage.total.toTrafficString())
    } else {
        stringResource(R.string.sub_info_unlimited)
    }
    val timeText = when {
        !hasExpiry -> null
        expired -> stringResource(R.string.usage_strip_expired)
        daysLeft <= 0 -> stringResource(R.string.usage_strip_today)
        else -> stringResource(R.string.usage_strip_days, daysLeft)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Text(
            text = listOfNotNull(trafficText, timeText).joinToString("  ·  "),
            style = MaterialTheme.typography.bodySmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (hasQuota) {
            LinearProgressIndicator(
                progress = { fractionUsed },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.dp)
                    .height(3.dp),
                color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
