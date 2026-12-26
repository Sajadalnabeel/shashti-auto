package dev.caraalink.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.caraalink.R
import dev.caraalink.ui.theme.Dash
import kotlinx.coroutines.delay

/** The maker's own accounts, published at their request. */
private const val SUPERQI_ACCOUNT = "5803269025"
private const val ZAINCASH_ACCOUNT = "07718231876"

/** Optional support, under the note that the app is free. */
@Composable
fun SupportButton(modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) SupportDialog { open = false }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(Dash.Teal.copy(alpha = 0.10f)).border(1.dp, Dash.Teal.copy(alpha = 0.6f), shape)
            .clickable { open = true }.padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_heart), contentDescription = null, tint = Dash.Teal, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.support_title), color = Dash.Teal, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SupportDialog(onClose: () -> Unit) {
    // Only the number that is on the clipboard now says so.
    var copied by remember { mutableStateOf("") }
    LaunchedEffect(copied) {
        if (copied.isEmpty()) return@LaunchedEffect
        delay(2500)
        copied = ""
    }
    Dialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Dash.Tile).border(1.dp, Dash.TileBorder, shape)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(R.drawable.ic_heart), contentDescription = null, tint = Dash.Teal, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.support_title), color = Dash.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.support_body), color = Dash.Muted, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            Account(R.drawable.superqi_logo, stringResource(R.string.support_superqi), SUPERQI_ACCOUNT, copied == SUPERQI_ACCOUNT) { copied = SUPERQI_ACCOUNT }
            Spacer(Modifier.height(10.dp))
            Account(R.drawable.zaincash_logo, stringResource(R.string.support_zaincash), ZAINCASH_ACCOUNT, copied == ZAINCASH_ACCOUNT) { copied = ZAINCASH_ACCOUNT }
            Spacer(Modifier.height(8.dp))
            DashLink(stringResource(R.string.support_close), onClose)
        }
    }
}

/** One way to pay: its logo, its name over the number, and a button that copies the number. */
@Composable
private fun Account(@DrawableRes logo: Int, name: String, number: String, copied: Boolean, onCopied: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Dash.TileBorder).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(logo), contentDescription = null, modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = Dash.Muted, fontSize = 13.sp)
            Text(
                number, color = Dash.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                style = TextStyle(textDirection = TextDirection.Ltr),
            )
        }
        Spacer(Modifier.width(6.dp))
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(if (copied) Color(0xFF15803D) else Color(0xFF2563EB)).clickable {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(name, number))
                onCopied()
            }.padding(horizontal = 11.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!copied) {
                Icon(painterResource(R.drawable.ic_copy), contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(stringResource(if (copied) R.string.support_copied else R.string.support_copy), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
