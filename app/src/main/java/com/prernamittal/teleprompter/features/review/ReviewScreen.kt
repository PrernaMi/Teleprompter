package com.prernamittal.teleprompter.features.review

import androidx.media3.common.util.UnstableApi
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.prernamittal.teleprompter.billing.RecordingLimits
import com.prernamittal.teleprompter.core.common.appContainer
import com.prernamittal.teleprompter.core.navigation.StopReason
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.DangerButton
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.PremiumGold
import com.prernamittal.teleprompter.core.theme.PrimaryButton
import com.prernamittal.teleprompter.core.theme.PrimaryButtonColor
import com.prernamittal.teleprompter.core.theme.ScreenPadding
import com.prernamittal.teleprompter.core.theme.SecondaryButton
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioConfirmDialog
import com.prernamittal.teleprompter.core.theme.StudioMessageDialog
import com.prernamittal.teleprompter.core.theme.StudioSlider
import com.prernamittal.teleprompter.core.theme.StudioTopBar
import com.prernamittal.teleprompter.core.theme.SurfaceRaised
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.core.ui.formatClock
import com.prernamittal.teleprompter.core.ui.formatMegabytes
import com.prernamittal.teleprompter.core.ui.shareVideo
import com.prernamittal.teleprompter.data.RecordingEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays a recording and offers what can be done with it: save to the gallery, share, record again,
 * delete. After saving it shows the "Your video is ready" state.
 */
@Composable
fun ReviewScreen(
    recordingId: Long,
    stopReason: StopReason,
    fresh: Boolean,
    onBack: () -> Unit,
    onRetake: (scriptId: Long?) -> Unit,
    onOpenPro: () -> Unit
) {
    val container = appContainer()
    val library = container.recordings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var recording by remember { mutableStateOf<RecordingEntity?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var playable by remember { mutableStateOf(true) }
    var fileBytes by remember { mutableLongStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var justSaved by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmRetake by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(recordingId) {
        val found = library.get(recordingId)
        recording = found
        if (found != null) {
            playable = library.exists(found)
            fileBytes = library.fileBytes(found)
        }
        loaded = true
    }

    val current = recording
    val inGallery = current != null && library.isInGallery(current)

    val save: () -> Unit = {
        scope.launch {
            saving = true
            val saved = library.saveToGallery(recordingId)
            saving = false
            if (saved == null) {
                message = "The video could not be saved to the gallery. Check that your phone has free space."
            } else {
                recording = saved
                justSaved = true
            }
        }
    }
    // Android 9 and older need the storage permission to write into Movies
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) save() else message = "Without the storage permission the video cannot be saved to the gallery."
    }
    val saveToGallery: () -> Unit = {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else save()
    }

    if (confirmDelete && current != null) {
        StudioConfirmDialog(
            title = "Delete this recording?",
            message = if (inGallery) {
                "The video will be deleted from this app and from your gallery."
            } else {
                "The video will be deleted. It was not saved to your gallery."
            },
            confirmLabel = "Delete",
            icon = AppIcons.Trash2,
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    library.delete(recordingId)
                    onBack()
                }
            },
            onDismiss = { confirmDelete = false },
            destructive = true
        )
    }

    if (confirmRetake && current != null) {
        StudioConfirmDialog(
            title = "Record again?",
            message = "This take was not saved to your gallery and will be deleted.",
            confirmLabel = "Retake",
            icon = AppIcons.RotateCcw,
            onConfirm = {
                confirmRetake = false
                scope.launch {
                    library.delete(recordingId)
                    onRetake(current.scriptId)
                }
            },
            onDismiss = { confirmRetake = false },
            destructive = true
        )
    }

    message?.let {
        StudioMessageDialog(title = "Recording", message = it, icon = AppIcons.CircleAlert, onDismiss = { message = null })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlobalBackground)
    ) {
        StudioTopBar(title = if (fresh) "Review" else "Recording", onBack = onBack)

        when {
            !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TextMuted, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
            }

            current == null || !playable -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(ScreenPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(AppIcons.Film, contentDescription = null, tint = TextMuted, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    "This video is no longer on your phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                SecondaryButton(
                    text = if (current != null) "Remove from the list" else "Back",
                    onClick = {
                        scope.launch {
                            if (current != null) library.delete(recordingId)
                            onBack()
                        }
                    }
                )
            }

            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = ScreenPadding)
                    .padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (fresh && stopReason != StopReason.USER) {
                    StopNotice(stopReason, onOpenPro)
                    Spacer(Modifier.height(12.dp))
                }

                // The tick sits half over the bottom edge of the picture once the video is saved
                Box(contentAlignment = Alignment.BottomCenter) {
                    VideoPlayer(
                        recording = current,
                        modifier = Modifier.padding(bottom = if (inGallery) 20.dp else 0.dp)
                    )
                    if (inGallery) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(PrimaryButtonColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.Check, contentDescription = null, tint = TextAndIconWhite, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                val details = buildString {
                    append("${formatClock(current.durationMs)}, ${current.width} × ${current.height}")
                    if (fileBytes > 0) append(", ${formatMegabytes(fileBytes)}")
                }
                if (inGallery) {
                    Text(
                        text = if (justSaved) "Your video is ready" else "Saved to gallery",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextAndIconWhite
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "In Movies/Teleprompter, $details",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(
                            text = "New take",
                            onClick = { onRetake(current.scriptId) },
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryButton(
                            text = "Share",
                            icon = AppIcons.Share,
                            onClick = { shareVideo(context, library.shareUri(current)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Text(text = details, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        text = if (saving) "Saving" else "Save to gallery",
                        icon = AppIcons.Download,
                        enabled = !saving,
                        onClick = saveToGallery,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(
                            text = "Share",
                            icon = AppIcons.Share,
                            onClick = { shareVideo(context, library.shareUri(current)) },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Retake",
                            icon = AppIcons.RotateCcw,
                            onClick = { confirmRetake = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                DangerButton(
                    text = "Delete",
                    icon = AppIcons.Trash2,
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** Tells why the recording ended when the creator did not stop it. */
@Composable
private fun StopNotice(reason: StopReason, onOpenPro: () -> Unit) {
    val text = when (reason) {
        StopReason.FREE_LIMIT ->
            "The recording stopped at ${formatClock(RecordingLimits.FREE_MAX_MS)}, the limit of the free version. Everything up to there is in this video."
        StopReason.WENT_TO_BACKGROUND ->
            "The recording stopped because the app was no longer on screen. Everything up to there is in this video."
        StopReason.LOW_STORAGE ->
            "The recording stopped because your phone is almost out of space. Everything up to there is in this video."
        StopReason.CAMERA_ERROR ->
            "The recording stopped because the camera stopped working. Everything up to there is in this video."
        StopReason.USER -> return
    }
    StudioCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(
                AppIcons.Info, contentDescription = null,
                tint = if (reason == StopReason.FREE_LIMIT) PremiumGold else TextMuted,
                modifier = Modifier.padding(top = 1.dp).size(18.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = TextAndIconWhite)
                if (reason == StopReason.FREE_LIMIT) {
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Record longer with Pro", icon = AppIcons.Crown, onClick = onOpenPro)
                }
            }
        }
    }
}

/** The video with play and pause on tap and a seek bar underneath. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoPlayer(recording: RecordingEntity, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val player = remember(recording.fileUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(recording.fileUri))
            prepare()
        }
    }
    var playing by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(recording.durationMs) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && player.duration > 0) durationMs = player.duration
                if (state == Player.STATE_ENDED) {
                    player.pause()
                    player.seekTo(0)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    LaunchedEffect(player, playing) {
        while (true) {
            if (!dragging) positionMs = player.currentPosition
            delay(if (playing) 100 else 400)
        }
    }

    val aspect = recording.width.toFloat() / recording.height.coerceAtLeast(1)
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(
                    if (aspect < 1f) Modifier.height(400.dp).aspectRatio(aspect, matchHeightConstraintsFirst = true)
                    else Modifier.fillMaxWidth().aspectRatio(aspect)
                )
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceRaised)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (player.isPlaying) player.pause() else player.play() }
                )
                .semantics { contentDescription = if (playing) "Pause video" else "Play video" }
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        this.player = player
                    }
                }
            )
            if (!playing) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0x73000000))
                ) {
                    Icon(AppIcons.Play, contentDescription = null, tint = TextAndIconWhite, modifier = Modifier.size(26.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            val shownMs = if (dragging) (dragFraction * durationMs).toLong() else positionMs
            Text(
                formatClock(shownMs), style = MaterialTheme.typography.bodySmall, color = TextMuted,
                modifier = Modifier.width(44.dp)
            )
            StudioSlider(
                value = if (dragging) dragFraction else (positionMs.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f),
                onValueChange = {
                    dragging = true
                    dragFraction = it
                    player.seekTo((it * durationMs).toLong())
                    positionMs = (it * durationMs).toLong()
                    dragging = false
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Position in the video" }
            )
            Text(
                formatClock(durationMs), style = MaterialTheme.typography.bodySmall, color = TextMuted,
                textAlign = TextAlign.End, modifier = Modifier.width(44.dp)
            )
        }
    }
}
