package dev.caraalink.ui

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.Lang

@Composable
fun LanguagePicker(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val current = Lang.current(context)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (lang in Lang.values()) FilterChip(selected = lang == current, label = { Text(lang.label) }, onClick = {
            AppSettings.setLanguage(context, lang)
            (context as? Activity)?.recreate()
        })
    }
}
