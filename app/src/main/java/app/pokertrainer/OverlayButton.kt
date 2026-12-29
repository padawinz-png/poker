package app.pokertrainer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION
import android.provider.Settings.canDrawOverlays
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

/** Turns the floating chart on and off, and asks for Android's permission the first time. */
@Composable
fun OverlayButton() {
    val context = LocalContext.current
    var askPermission by rememberSaveable { mutableStateOf(false) }
    val permissionScreen = rememberLauncherForActivityResult(StartActivityForResult()) {
        if (canDrawOverlays(context)) OverlayService.start(context)
    }
    FilterChip(
        selected = OverlayService.isOn,
        onClick = {
            when {
                OverlayService.isOn -> OverlayService.stop(context)
                canDrawOverlays(context) -> OverlayService.start(context)
                else -> askPermission = true
            }
        },
        label = { Text("Overlay") },
        leadingIcon = { Icon(painterResource(R.drawable.ic_overlay), null, Modifier.size(18.dp)) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
        ),
    )
    if (askPermission) {
        AlertDialog(
            onDismissRequest = { askPermission = false },
            title = { Text("Show the chart over other apps") },
            text = {
                Text(
                    "Android needs your permission first. On the next screen, find PokerTrainer and turn on " +
                        "\"Allow display over other apps\", then come back.\n\n" +
                        "If the switch is greyed out, open Android's App info page for PokerTrainer, tap ⋮ and " +
                        "choose \"Allow restricted settings\".",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askPermission = false
                    val page = Intent(ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
                    try {
                        permissionScreen.launch(page)
                    } catch (_: ActivityNotFoundException) {
                        permissionScreen.launch(Intent(ACTION_MANAGE_OVERLAY_PERMISSION))
                    }
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { askPermission = false }) { Text("Cancel") } },
        )
    }
}
