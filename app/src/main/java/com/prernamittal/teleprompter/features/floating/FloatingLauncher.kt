package com.prernamittal.teleprompter.features.floating

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.StudioConfirmDialog
import com.prernamittal.teleprompter.features.recording.findActivity

/**
 * Returns the action "float this script over other apps". It asks for the "display over other
 * apps" permission when it is missing, and for the notification permission on Android 13 and up,
 * then shows the box and sends this app to the background so the creator can open their camera app.
 */
@Composable
fun rememberFloatingLauncher(): (scriptId: Long) -> Unit {
    val context = LocalContext.current
    var askOverlay by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf<Long?>(null) }

    fun show(scriptId: Long) {
        FloatingPrompterService.start(context, scriptId)
        context.findActivity()?.moveTaskToBack(true)
    }

    // The box works without the notification too, so a "no" does not stop it
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        waiting?.let(::show)
        waiting = null
    }

    if (askOverlay) {
        StudioConfirmDialog(
            title = "Show the script over other apps",
            message = "To float your script on a camera or meeting app, turn on \"Display over other apps\" for Teleprompter on the next screen. Then come back and press Float again.",
            confirmLabel = "Open settings",
            icon = AppIcons.Layers,
            onConfirm = {
                askOverlay = false
                openOverlaySettings(context)
            },
            onDismiss = { askOverlay = false }
        )
    }

    return { scriptId ->
        val needsNotificationAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        when {
            !Settings.canDrawOverlays(context) -> askOverlay = true
            needsNotificationAsk -> {
                waiting = scriptId
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> show(scriptId)
        }
    }
}

private fun openOverlaySettings(context: Context) {
    val forThisApp = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
    runCatching { context.startActivity(forThisApp) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) } }
}
