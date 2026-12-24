package dev.caraalink.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.ui.theme.Dash
import dev.caraalink.web.CarWeb
import kotlinx.coroutines.delay

/** Remote control for the web pages on the car screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsScreen(onBack: () -> Unit) {
    var car by remember { mutableStateOf(CarWeb.car) }
    LaunchedEffect(Unit) { while (true) { car = CarWeb.car; delay(1_000) } }
    var text by remember { mutableStateOf("") }
    val connected = car != null
    SubScreen(stringResource(R.string.web_title), onBack) {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(if (connected) R.string.web_intro else R.string.web_no_car),
                style = MaterialTheme.typography.bodyLarge, color = if (connected) Dash.Muted else Dash.Amber)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (site in CarWeb.Site.values()) FilledTonalButton(onClick = { car?.openPage(site.url) }, enabled = connected) { Text(site.label) }
            }
            // Not saved anywhere: it may be a password.
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.web_field)) }, singleLine = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { car?.openPage(CarWeb.addressFor(text)); text = "" }, enabled = connected && text.isNotBlank()) { Text(stringResource(R.string.web_search)) }
                FilledTonalButton(onClick = { car?.typeText(text); text = "" }, enabled = connected && text.isNotEmpty()) { Text(stringResource(R.string.web_type)) }
            }
            Text(stringResource(R.string.web_type_hint), style = MaterialTheme.typography.bodyMedium, color = Dash.Muted)
            Button(onClick = { car?.openAndroidAuto() }, enabled = connected, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.web_return)) }
        }
    }
}
