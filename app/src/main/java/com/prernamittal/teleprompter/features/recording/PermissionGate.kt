package com.prernamittal.teleprompter.features.recording

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.IconBadge
import com.prernamittal.teleprompter.core.theme.PrimaryButton
import com.prernamittal.teleprompter.core.theme.ScreenPadding
import com.prernamittal.teleprompter.core.theme.SecondaryButton
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioTopBar
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted

private val NEEDED = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

private fun allGranted(context: Context): Boolean =
    NEEDED.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

/**
 * Shows [content] once the camera and microphone may be used. Before that it explains why they are
 * needed and asks; after a refusal it shows how to turn them on in the phone's settings.
 */
@Composable
fun PermissionGate(onBack: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(allGranted(context)) }
    var refused by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = allGranted(context)
        refused = !granted
    }
    // Coming back from the phone's settings: look again
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = allGranted(context)
        if (granted) refused = false
    }

    if (granted) {
        content()
        return
    }

    val activity = context.findActivity()
    // After "Don't ask again" Android no longer shows its dialog, so only the settings can help
    val canAskAgain = !refused || NEEDED.any {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED &&
            activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlobalBackground)
    ) {
        StudioTopBar(title = "Recording", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(ScreenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            StudioCard(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    IconBadge(if (refused) AppIcons.Lock else AppIcons.Camera)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (refused) "Camera and microphone are turned off" else "Allow camera and microphone",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextAndIconWhite
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (refused) {
                            "Without them the app cannot record you. Turn both on under Permissions in the app's settings, then come back."
                        } else {
                            "The app needs both to record your video."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(14.dp))
                    Reason(AppIcons.Camera, "Camera", "Records the picture and shows it behind your script.")
                    Spacer(Modifier.height(10.dp))
                    Reason(
                        AppIcons.Mic, "Microphone",
                        "Records your voice. With Follow my voice it also moves the script as you speak. Sound is processed on this phone only."
                    )
                    Spacer(Modifier.height(20.dp))
                    if (refused) {
                        PrimaryButton(
                            text = "Open settings",
                            icon = AppIcons.Settings,
                            onClick = { openAppSettings(context) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (canAskAgain) {
                            Spacer(Modifier.height(8.dp))
                            SecondaryButton("Ask again", onClick = { launcher.launch(NEEDED) }, modifier = Modifier.fillMaxWidth())
                        }
                    } else {
                        PrimaryButton("Allow access", onClick = { launcher.launch(NEEDED) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Nothing is uploaded. Videos stay on your phone.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun Reason(icon: ImageVector, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = TextMuted, modifier = Modifier.padding(top = 2.dp).size(18.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextAndIconWhite)
            Text(text, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
