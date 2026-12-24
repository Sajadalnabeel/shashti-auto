package dev.caraalink.ui

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import dev.caraalink.ui.theme.Dash
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.BuildConfig
import dev.caraalink.R


@Composable
fun AboutScreen(onBack: () -> Unit) {
    var showLicenses by remember { mutableStateOf(false) }
    if (showLicenses) LicensesDialog { showLicenses = false }
    SubScreen(stringResource(R.string.settings_about), onBack) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Dash.Tile),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(72.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, color = Dash.Text)
            Text(BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodyLarge, color = Dash.Muted)
            Spacer(Modifier.height(20.dp))
            FreeNote()
            Spacer(Modifier.height(12.dp))
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.unofficial), style = MaterialTheme.typography.bodyMedium, color = Dash.Muted)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.about_licenses),
                style = MaterialTheme.typography.bodySmall, color = Dash.Muted,
                modifier = Modifier.clickable { showLicenses = true }.padding(vertical = 8.dp),
            )
        }
    }
}

/** Copyright and license notices of the open source code this app is built on (GPL-3.0 requires them). */
@Composable
private fun LicensesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val text = remember { context.assets.open("LICENSES.txt").bufferedReader().use { it.readText() } }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(android.R.string.ok)) } },
        title = { Text(stringResource(R.string.about_licenses)) },
        text = {
            // The license is English on every phone.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.verticalScroll(rememberScrollState()))
            }
        },
    )
}
