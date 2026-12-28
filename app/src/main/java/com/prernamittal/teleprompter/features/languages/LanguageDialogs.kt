package com.prernamittal.teleprompter.features.languages

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.core.common.appContainer
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.ButtonFill
import com.prernamittal.teleprompter.core.theme.DangerSoft
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.IconBadge
import com.prernamittal.teleprompter.core.theme.OutlineSubtle
import com.prernamittal.teleprompter.core.theme.PercentProgressBar
import com.prernamittal.teleprompter.core.theme.PrimaryButton
import com.prernamittal.teleprompter.core.theme.SecondaryButton
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioConfirmDialog
import com.prernamittal.teleprompter.core.theme.StudioDialog
import com.prernamittal.teleprompter.core.theme.SuccessGreen
import com.prernamittal.teleprompter.core.theme.SurfaceRaised
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextFaint
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.speech.PackDownload
import com.prernamittal.teleprompter.speech.SpeechPack
import com.prernamittal.teleprompter.speech.SpeechPacks
import java.util.Locale

/** Asks before a language pack is downloaded, and says how large it is. */
@Composable
fun PackDownloadConfirmDialog(pack: SpeechPack, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    StudioConfirmDialog(
        title = "Download ${pack.name}?",
        message = "${pack.sizeLabel}, downloaded once. After that, Follow my voice works for ${pack.name} without internet.",
        confirmLabel = "Download",
        icon = AppIcons.Download,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

/**
 * Shows the running language pack download, then its result. It reads the app-wide downloader, so
 * it can be placed on any screen. Back does not close a running download.
 */
@Composable
fun PackDownloadDialog(onCompleted: (SpeechPack) -> Unit = {}) {
    val downloader = appContainer().packDownloader
    val active by downloader.active.collectAsState()
    val current = active ?: return
    val state = current.state
    val pack = current.pack
    val running = state is PackDownload.Connecting || state is PackDownload.Downloading

    StudioDialog(
        onDismiss = { if (!running) downloader.dismiss() },
        dismissOnBack = !running,
        dismissOnOutside = false
    ) {
        val accent = when (state) {
            is PackDownload.Completed -> SuccessGreen
            is PackDownload.Failed -> DangerSoft
            else -> ButtonFill
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                icon = when (state) {
                    is PackDownload.Completed -> AppIcons.Check
                    is PackDownload.Failed -> AppIcons.CircleAlert
                    else -> AppIcons.Download
                },
                accent = accent
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (state) {
                        is PackDownload.Completed -> "Download complete"
                        is PackDownload.Failed -> "Download failed"
                        else -> "Downloading ${pack.name}"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextAndIconWhite
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when (state) {
                        is PackDownload.Connecting -> "Connecting"
                        is PackDownload.Downloading -> "${pack.sizeLabel}, keep the app open"
                        is PackDownload.Completed -> "Follow my voice now works for ${pack.name} without internet."
                        is PackDownload.Failed -> state.message
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }

        when (state) {
            is PackDownload.Connecting -> {
                Spacer(modifier = Modifier.height(20.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = ButtonFill,
                    trackColor = SurfaceRaised
                )
            }

            is PackDownload.Downloading -> {
                val shown by animateFloatAsState(state.progress, tween(150), label = "DownloadProgress")
                Spacer(modifier = Modifier.height(14.dp))
                PercentProgressBar(progress = shown, activeColor = ButtonFill)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = String.format(
                            Locale.US, "%.1f of %.1f MB",
                            state.bytesDone / 1_000_000f, state.bytesTotal / 1_000_000f
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.bytesPerSecond > 0) {
                        val kilobytes = state.bytesPerSecond / 1000f
                        Text(
                            text = if (kilobytes >= 1000) {
                                String.format(Locale.US, "%.1f MB/s", kilobytes / 1000f)
                            } else {
                                String.format(Locale.US, "%.0f KB/s", kilobytes)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }

            else -> Unit
        }

        Spacer(modifier = Modifier.height(20.dp))
        when (state) {
            is PackDownload.Completed -> PrimaryButton(
                text = "Done",
                onClick = {
                    downloader.dismiss()
                    onCompleted(pack)
                },
                modifier = Modifier.fillMaxWidth()
            )

            is PackDownload.Failed -> Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Close", onClick = { downloader.dismiss() }, modifier = Modifier.weight(1f))
                PrimaryButton(
                    text = "Try again",
                    onClick = {
                        downloader.dismiss()
                        downloader.start(pack)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            else -> SecondaryButton("Cancel download", onClick = { downloader.cancel() }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * Bottom sheet to pick the spoken language for Follow my voice. A language that is not on the
 * phone yet is downloaded first; [onPicked] is called once the language is ready to use.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSheet(selectedCode: String?, onPicked: (SpeechPack) -> Unit, onDismiss: () -> Unit) {
    val container = appContainer()
    val installed by container.speechPacks.installed.collectAsState()
    var toDownload by remember { mutableStateOf<SpeechPack?>(null) }

    toDownload?.let { pack ->
        PackDownloadConfirmDialog(
            pack = pack,
            onConfirm = {
                toDownload = null
                container.packDownloader.start(pack)
            },
            onDismiss = { toDownload = null }
        )
    }
    PackDownloadDialog(onCompleted = onPicked)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GlobalBackground,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(TextFaint)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = "Which language do you speak?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextAndIconWhite
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "The script follows your voice in this language. Speech is recognised on your phone and never leaves it.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(14.dp))
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SpeechPacks.all.forEachIndexed { index, pack ->
                        if (index > 0) HorizontalDivider(color = OutlineSubtle)
                        val ready = pack.code in installed
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button) { if (ready) onPicked(pack) else toDownload = pack }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pack.name, style = MaterialTheme.typography.bodyLarge, color = TextAndIconWhite)
                                Text(
                                    text = when {
                                        ready -> "On this phone"
                                        pack.nativeName == pack.name -> "${pack.sizeLabel} download"
                                        else -> "${pack.nativeName}  ·  ${pack.sizeLabel} download"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            when {
                                pack.code == selectedCode && ready ->
                                    Icon(AppIcons.Check, contentDescription = "Selected", tint = ButtonFill, modifier = Modifier.size(20.dp))
                                !ready ->
                                    Icon(AppIcons.Download, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
