package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.aa.AaReconnectBus
import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.AppSettings.UiSize
import dev.caraalink.ui.theme.Dash

/** Interface size, smoothness and the speed meter. Android Auto reads them only when it starts, so each change restarts it. */
@Composable
fun CarScreenSettings() {
    val context = LocalContext.current
    var size by remember { mutableStateOf(AppSettings.uiSize(context)) }
    var fast by remember { mutableStateOf(AppSettings.frameRate(context) >= 60) }
    var sharp by remember { mutableStateOf(!AppSettings.videoDownscale720p(context)) }
    var direct by remember { mutableStateOf(AppSettings.directVideo(context)) }
    var name by remember { mutableStateOf(AppSettings.carName(context)) }
    var startApps by remember { mutableStateOf(AppSettings.startOnApps(context)) }
    var meter by remember { mutableStateOf(AppSettings.debugOverlay(context)) }
    val restart = { AaReconnectBus.onVideoSettingsChanged?.invoke() }

    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(name, { name = it; AppSettings.setCarName(context, it) }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.car_name)) }, singleLine = true)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.start_apps), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = startApps, onCheckedChange = { startApps = it; AppSettings.setStartOnApps(context, it) })
        }
        Text(stringResource(R.string.ui_size_title), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.ui_size_body), style = MaterialTheme.typography.bodyMedium, color = Dash.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((option, label) in listOf(UiSize.SMALL to R.string.ui_small, UiSize.MEDIUM to R.string.ui_medium, UiSize.LARGE to R.string.ui_large)) {
                FilterChip(selected = size == option, label = { Text(stringResource(label)) }, onClick = {
                    if (size != option) { size = option; AppSettings.setUiSize(context, option); restart() }
                })
            }
        }
        Text(stringResource(R.string.layout_title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
        Text(stringResource(R.string.layout_body), style = MaterialTheme.typography.bodyMedium, color = Dash.Muted)
        var layoutReset by remember { mutableStateOf(false) }
        androidx.compose.material3.OutlinedButton({ AppSettings.resetLayouts(context); layoutReset = true }) {
            Text(stringResource(if (layoutReset) R.string.layout_reset_done else R.string.layout_reset))
        }
        Text(stringResource(R.string.sharp_title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((option, label) in listOf(true to R.string.sharp_1080, false to R.string.sharp_720)) {
                FilterChip(selected = sharp == option, label = { Text(stringResource(label)) }, onClick = {
                    if (sharp != option) { sharp = option; AppSettings.setDownscale720p(context, !option); restart() }
                })
            }
        }
        Text(stringResource(R.string.speed_title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
        Text(stringResource(R.string.speed_body), style = MaterialTheme.typography.bodyMedium, color = Dash.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((option, label) in listOf(false to R.string.speed_normal, true to R.string.speed_fast)) {
                FilterChip(selected = fast == option, label = { Text(stringResource(label)) }, onClick = {
                    if (fast != option) { fast = option; AppSettings.setFrameRate(context, if (option) 60 else 30); restart() }
                })
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.direct_title), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.direct_body), style = MaterialTheme.typography.bodyMedium, color = Dash.Muted)
            }
            Switch(checked = direct, onCheckedChange = { direct = it; AppSettings.setDirectVideo(context, it); restart() })
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.speed_meter), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = meter, onCheckedChange = { meter = it; AppSettings.setDebugOverlay(context, it); restart() })
        }
    }
}
