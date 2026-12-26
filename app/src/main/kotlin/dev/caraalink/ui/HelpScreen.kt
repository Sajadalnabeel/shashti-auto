package dev.caraalink.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.settings.AppSettings

@Composable
fun HelpScreen(onBack: () -> Unit, onRunSetup: () -> Unit) {
    val context = LocalContext.current
    SubScreen(stringResource(R.string.help), onBack) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            GuideCard(R.string.guide_first_title, R.array.guide_first)
            GuideCard(R.string.guide_daily_title, R.array.guide_daily)
            GuideCard(R.string.guide_xiaomi_title, R.array.guide_xiaomi)
            GuideCard(R.string.guide_tips_title, R.array.guide_tips)
            Text(stringResource(R.string.guide_problems), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 10.dp))
            HelpCard(R.string.help_blank_q, R.string.help_blank_a, showMenu = true)
            HelpCard(R.string.help_tap_q, R.string.help_tap_a, showMenu = true)
            HelpCard(R.string.help_ask_q, R.string.help_ask_a, showMenu = false)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    AppSettings.setSetupComplete(context, false)
                    AppSettings.setDevModeConfirmed(context, false)
                    onRunSetup()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.help_setup_again)) }
            Spacer(Modifier.height(16.dp))
            FreeNote()
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Numbered steps, one string-array item each. */
@Composable
private fun GuideCard(title: Int, steps: Int) {
    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            stringArrayResource(steps).forEachIndexed { i, step ->
                Row(Modifier.padding(top = 10.dp)) {
                    Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp))
                    Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** The app is free; all it asks for is a kind prayer. */
@Composable
fun FreeNote() {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.free_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.free_body), style = MaterialTheme.typography.bodyMedium)
            Byline(Modifier.padding(top = 6.dp))
            SupportButton(Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun HelpCard(question: Int, answer: Int, showMenu: Boolean) {
    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(question), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(answer), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (showMenu) {
                Spacer(Modifier.height(12.dp))
                MenuHint(stringResource(R.string.menu_start_server))
            }
        }
    }
}
