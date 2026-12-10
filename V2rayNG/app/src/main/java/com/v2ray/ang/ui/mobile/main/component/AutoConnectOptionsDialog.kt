package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import com.v2ray.ang.ui.mobile.main.AutoConnectSettings
import com.v2ray.ang.ui.mobile.main.AutoOptionsDialogState

/** Options of the "connect to the best server" button (opened by long-pressing it). */
@Composable
fun AutoConnectOptionsDialog(
    state: AutoOptionsDialogState,
    onDismiss: () -> Unit,
    onSave: (AutoConnectSettings) -> Unit,
) {
    var regions by remember { mutableStateOf(state.settings.regions) }
    var count by remember { mutableIntStateOf(state.settings.targetCount) }
    var updateSub by remember { mutableStateOf(state.settings.updateSubscription) }
    var autoSwitch by remember { mutableStateOf(state.settings.autoSwitch) }
    var verifyTop by remember { mutableStateOf(state.settings.verifyTop) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.auto_options_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.auto_options_count),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 5, 10, 20, 0).forEach { n ->
                        FilterChip(
                            selected = count == n,
                            onClick = { count = n },
                            label = {
                                Text(if (n == 0) stringResource(R.string.auto_options_all) else n.toString())
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { updateSub = !updateSub }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.auto_options_update_sub),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = updateSub, onCheckedChange = null)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { verifyTop = !verifyTop }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.auto_options_verify),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = verifyTop, onCheckedChange = null)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { autoSwitch = !autoSwitch }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.auto_options_auto_switch),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = autoSwitch, onCheckedChange = null)
                }

                Text(
                    text = stringResource(R.string.auto_options_regions),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                state.regions.forEach { option ->
                    val checked = option.code in regions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { regions = if (checked) regions - option.code else regions + option.code }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = option.name.ifEmpty { stringResource(R.string.auto_region_other) },
                            modifier = Modifier.weight(1f)
                        )
                        Text(text = option.count.toString(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(AutoConnectSettings(regions, count, updateSub, autoSwitch, verifyTop)) }) {
                Text(stringResource(R.string.auto_options_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
