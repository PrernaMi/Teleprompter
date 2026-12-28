package com.prernamittal.teleprompter.features.recording

import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.prernamittal.teleprompter.script.ScriptText
import com.prernamittal.teleprompter.data.RecordingSettings
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.prernamittal.teleprompter.billing.RecordingLimits
import com.prernamittal.teleprompter.core.common.appContainer
import com.prernamittal.teleprompter.core.common.screenViewModel
import com.prernamittal.teleprompter.core.navigation.StopReason
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.DangerRed
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.PremiumGold
import com.prernamittal.teleprompter.core.theme.PrimaryButton
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioMessageDialog
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.core.ui.formatClock
import com.prernamittal.teleprompter.data.ScrollMode
import com.prernamittal.teleprompter.features.languages.LanguageSheet
import com.prernamittal.teleprompter.features.languages.PackDownloadDialog
import com.prernamittal.teleprompter.speech.SpeechPacks

/** Dark see-through fill behind controls that float on the camera picture. */
private val FloatingFill = Color(0x73000000)

/** Room kept free at the end of a landscape screen for the record button. */
private val SideControlsWidth = 104.dp

@Composable
fun RecordingScreen(
    scriptId: Long,
    onBack: () -> Unit,
    onFinished: (recordingId: Long, reason: StopReason) -> Unit,
    onOpenPro: () -> Unit,
    onOpenLanguagePacks: () -> Unit
) {
    PermissionGate(onBack = onBack) {
        RecordingContent(scriptId, onBack, onFinished, onOpenPro, onOpenLanguagePacks)
    }
}

@Composable
private fun RecordingContent(
    scriptId: Long,
    onBack: () -> Unit,
    onFinished: (Long, StopReason) -> Unit,
    onOpenPro: () -> Unit,
    onOpenLanguagePacks: () -> Unit
) {
    val context = LocalContext.current
    val container = appContainer()
    val viewModel = screenViewModel(key = "recording-$scriptId") { RecordingViewModel(it, scriptId, context) }
    val isPro by viewModel.isPro.collectAsState()
    val installedPacks by container.speechPacks.installed.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var openTool by rememberSaveable { mutableStateOf<RecordingTool?>(null) }
    var cameraProblem by remember { mutableStateOf<String?>(null) }
    var cameraRetry by remember { mutableIntStateOf(0) }
    var pickLanguage by remember { mutableStateOf(false) }
    // The tools stay out of the way until asked for, so the picture is clear
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    val hintsSeen by container.settings.scriptHintsSeen.collectAsState(initial = true)
    val scope = rememberCoroutineScope()
    val dismissHints: () -> Unit = { scope.launch { container.settings.setScriptHintsSeen() } }

    RecordingWindowMode(lockRotation = viewModel.isBusy)

    val settings = viewModel.settings
    if (settings == null) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }

    val rotation = rememberScreenRotation()
    val outputSize = viewModel.outputSize(settings, isPro)
    val shownResolution = viewModel.effectiveResolution(settings, isPro)
    val shownFrameRate = viewModel.effectiveFrameRate(settings, isPro)
    LaunchedEffect(outputSize, rotation) {
        // While recording the screen is locked, so this cannot change the framing mid-take
        viewModel.recorder.setFrame(outputSize.width, outputSize.height, rotation)
    }

    // The microphone is open only while this screen is in front
    LifecycleStartEffect(viewModel) {
        viewModel.startMicrophone()
        onStopOrDispose {
            viewModel.onLeftScreen()
            viewModel.stopMicrophone()
        }
    }
    LaunchedEffect(settings.scrollMode, settings.speechLanguage, installedPacks, viewModel.scriptLoaded) {
        viewModel.refreshVoice()
    }

    val finished = viewModel.finished
    LaunchedEffect(finished) {
        if (finished != null) {
            // If the recording ended because the app went to the background, wait until it is back
            lifecycleOwner.lifecycle.withResumed {
                viewModel.onFinishedHandled()
                onFinished(finished.id, finished.reason)
            }
        }
    }

    BackHandler(enabled = toolsOpen || viewModel.isBusy) {
        when {
            viewModel.phase is RecordingPhase.Countdown -> viewModel.cancelCountdown()
            viewModel.isRecordingOrPaused -> viewModel.stop(StopReason.USER)
            viewModel.phase == RecordingPhase.Saving -> Unit
            openTool != null -> openTool = null
            else -> toolsOpen = false
        }
    }

    CameraBinding(
        recorder = viewModel.recorder,
        frontCamera = settings.frontCamera,
        resolution = shownResolution,
        frameRate = shownFrameRate,
        retryKey = cameraRetry,
        onAbilities = viewModel::onCameraAbilities,
        onProblem = { cameraProblem = it },
        onCameraLost = viewModel::onCameraLost
    )

    viewModel.problem?.let { message ->
        StudioMessageDialog(
            title = "Recording",
            message = message,
            icon = AppIcons.CircleAlert,
            onDismiss = { viewModel.problem = null }
        )
    }

    val language = SpeechPacks.byCode(settings.speechLanguage)
    val languageReady = language != null && language.code in installedPacks
    val pickMode: (ScrollMode) -> Unit = { mode ->
        val onPhone = SpeechPacks.all.firstOrNull { it.code in installedPacks }
        if (mode == ScrollMode.VOICE && !languageReady && onPhone != null) {
            // A language is on the phone already: use it. "Change" in the panel picks another.
            viewModel.update { it.copy(speechLanguage = onPhone.code, scrollMode = ScrollMode.VOICE) }
        } else if (mode == ScrollMode.VOICE && !languageReady) {
            pickLanguage = true
        } else {
            viewModel.update { it.copy(scrollMode = mode) }
        }
    }

    if (pickLanguage) {
        LanguageSheet(
            selectedCode = settings.speechLanguage,
            onPicked = { pack ->
                pickLanguage = false
                viewModel.update { it.copy(speechLanguage = pack.code, scrollMode = ScrollMode.VOICE) }
            },
            onDismiss = { pickLanguage = false }
        )
    }

    if (!pickLanguage) {
        // A download that was started from the sheet keeps showing after the sheet is closed
        PackDownloadDialog(
            onCompleted = { pack ->
                viewModel.update { it.copy(speechLanguage = pack.code, scrollMode = ScrollMode.VOICE) }
            }
        )
    }

    val phase = viewModel.phase
    val controlsVisible = phase !is RecordingPhase.Countdown
    val showHints = !hintsSeen && phase == RecordingPhase.Idle && viewModel.words.isNotEmpty() && !toolsOpen

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        CameraPreview(recorder = viewModel.recorder, modifier = Modifier.fillMaxSize())

        // ---- Script: a box that floats on the picture and starts next to the lens ----
        val onBackPressed = {
            when {
                viewModel.phase is RecordingPhase.Countdown -> viewModel.cancelCountdown()
                viewModel.isRecordingOrPaused -> viewModel.stop(StopReason.USER)
                viewModel.phase == RecordingPhase.Saving -> Unit
                else -> onBack()
            }
        }
        if (viewModel.scriptLoaded) {
            ScriptBox(
                viewModel = viewModel,
                settings = settings,
                languageReady = languageReady,
                onChooseLanguage = { pickLanguage = true },
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    // Below the top buttons; in landscape also clear of the record button at the side
                    .padding(top = 52.dp, end = if (landscape) SideControlsWidth else 0.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            TopRow(
                phase = phase,
                elapsedMs = viewModel.elapsedMs,
                isPro = isPro,
                title = "",
                canSwitchCamera = !viewModel.isBusy,
                onBack = onBackPressed,
                onSwitchCamera = { viewModel.update { it.copy(frontCamera = !it.frontCamera) } }
            )
        }

        // ---- Camera trouble ----
        cameraProblem?.let { message ->
            StudioCard(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 420.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Camera not available", style = MaterialTheme.typography.titleMedium, color = TextAndIconWhite)
                    Spacer(Modifier.height(8.dp))
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        text = "Try again",
                        icon = AppIcons.RefreshCw,
                        onClick = {
                            cameraProblem = null
                            cameraRetry++
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // ---- Controls ----
        val recordControls: @Composable () -> Unit = {
            RecordControls(
                phase = phase,
                vertical = landscape,
                enabled = cameraProblem == null,
                onRecord = {
                    if (phase == RecordingPhase.Idle) {
                        openTool = null
                        toolsOpen = false
                    }
                    viewModel.onRecordButton()
                },
                onPause = viewModel::togglePause,
                tools = {
                    ToolsButton(open = toolsOpen) {
                        toolsOpen = !toolsOpen
                        if (!toolsOpen) openTool = null
                    }
                }
            )
        }
        val toolsAndPanel: @Composable () -> Unit = {
            Column {
                AnimatedVisibility(visible = openTool != null) {
                    val tool = openTool
                    if (tool != null) {
                        RecordingPanel(
                            tool = tool,
                            settings = settings,
                            isPro = isPro,
                            abilities = viewModel.abilities,
                            wordCount = viewModel.words.size,
                            voiceState = viewModel.voiceState,
                            languageReady = languageReady,
                            heard = viewModel.heardWords,
                            shownResolution = shownResolution,
                            shownFrameRate = shownFrameRate,
                            videoLocked = viewModel.isBusy,
                            onChange = viewModel::update,
                            onPickMode = pickMode,
                            onChangeLanguage = { pickLanguage = true },
                            onOpenPro = onOpenPro
                        )
                    }
                }
                RecordingToolRow(open = openTool, onToggle = { openTool = if (openTool == it) null else it })
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            val showFreeNotice = phase == RecordingPhase.Idle && !isPro && !toolsOpen && !showHints
            if (landscape) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                            .padding(end = 16.dp)
                    ) { recordControls() }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    ) {
                        if (showHints) ScriptHints(onDone = dismissHints)
                        if (showFreeNotice) FreeNotice(onOpenPro = onOpenPro)
                        Spacer(Modifier.height(12.dp))
                        AnimatedVisibility(visible = toolsOpen) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 560.dp)
                                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                    .background(GlobalBackground)
                            ) { toolsAndPanel() }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (showHints) {
                        ScriptHints(onDone = dismissHints)
                        Spacer(Modifier.height(12.dp))
                    }
                    if (showFreeNotice) {
                        FreeNotice(onOpenPro = onOpenPro)
                        Spacer(Modifier.height(10.dp))
                    }
                    recordControls()
                    Spacer(Modifier.height(if (toolsOpen) 14.dp else 28.dp))
                    AnimatedVisibility(visible = toolsOpen) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GlobalBackground)
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        ) { toolsAndPanel() }
                    }
                    if (!toolsOpen) {
                        Spacer(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)))
                    }
                }
            }
        }

        // ---- Countdown ----
        if (phase is RecordingPhase.Countdown) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Cancel countdown",
                        onClick = viewModel::cancelCountdown
                    )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = phase.secondsLeft.toString(),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 120.sp, lineHeight = 128.sp),
                        color = TextAndIconWhite
                    )
                    Text("Tap to cancel", style = MaterialTheme.typography.bodyMedium, color = TextAndIconWhite)
                }
            }
        }
    }
}

/** Back, the timer or the script's title, and the camera switch. */
@Composable
private fun TopRow(
    phase: RecordingPhase,
    elapsedMs: Long,
    isPro: Boolean,
    title: String,
    canSwitchCamera: Boolean,
    onBack: () -> Unit,
    onSwitchCamera: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FloatingIconButton(AppIcons.ArrowLeft, "Back", onClick = onBack)
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (phase != RecordingPhase.Idle && phase !is RecordingPhase.Countdown) {
                TimerPill(phase, elapsedMs, isPro)
            } else if (title.isNotEmpty()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextAndIconWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
        if (canSwitchCamera) {
            FloatingIconButton(AppIcons.SwitchCamera, "Switch camera", onClick = onSwitchCamera)
        } else {
            Spacer(Modifier.size(44.dp))
        }
    }
}

/** Red dot and time while recording; the time left in the last seconds of a free recording. */
@Composable
private fun TimerPill(phase: RecordingPhase, elapsedMs: Long, isPro: Boolean, modifier: Modifier = Modifier) {
    val ending = RecordingLimits.isEnding(isPro, elapsedMs)
    val left = RecordingLimits.remainingMs(isPro, elapsedMs)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(FloatingFill)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        when (phase) {
            RecordingPhase.Paused -> Icon(
                AppIcons.Pause, contentDescription = null, tint = TextAndIconWhite,
                modifier = Modifier.size(12.dp)
            )
            else -> Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(DangerRed)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = when {
                phase == RecordingPhase.Saving -> "Saving"
                phase == RecordingPhase.Paused -> "Paused  ${formatClock(elapsedMs)}"
                ending && left != null -> "${formatClock(left + 999)} left"
                else -> formatClock(elapsedMs)
            },
            style = MaterialTheme.typography.labelLarge,
            color = if (ending) PremiumGold else TextAndIconWhite
        )
    }
}

/** Says whether the script is moving and what a tap does. */
@Composable
private fun ScriptStatus(
    playing: Boolean,
    mode: ScrollMode,
    voiceState: VoiceState,
    languageReady: Boolean,
    onTogglePlaying: () -> Unit,
    onChooseLanguage: () -> Unit
) {
    when {
        mode == ScrollMode.VOICE && !languageReady ->
            StatusPill(AppIcons.Languages, "Choose a language", onClick = onChooseLanguage)
        mode == ScrollMode.MANUAL -> StatusPill(null, "Drag to scroll", onClick = null)
        !playing -> StatusPill(AppIcons.Play, "Tap to start the script", onClick = onTogglePlaying)
        mode == ScrollMode.VOICE -> StatusPill(
            AppIcons.Mic,
            when (voiceState) {
                VoiceState.LISTENING -> "Listening"
                VoiceState.FAILED -> "Not listening"
                else -> "Getting ready"
            },
            onClick = onTogglePlaying
        )
        else -> StatusPill(AppIcons.Pause, "Tap to pause", onClick = onTogglePlaying)
    }
}

@Composable
private fun StatusPill(icon: ImageVector?, text: String, onClick: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(FloatingFill)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = TextAndIconWhite, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = TextAndIconWhite, maxLines = 1)
    }
}

@Composable
private fun FloatingIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(FloatingFill)
        ) {
            Icon(icon, contentDescription = null, tint = TextAndIconWhite, modifier = Modifier.size(20.dp))
        }
    }
}

/** Shown before a free recording starts: the limit and the watermark, with the way to remove both. */
@Composable
private fun FreeNotice(onOpenPro: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(FloatingFill)
            .clickable(role = Role.Button, onClickLabel = "See Pro", onClick = onOpenPro)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(AppIcons.Clock, contentDescription = null, tint = TextAndIconWhite, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = "Free: stops at ${formatClock(RecordingLimits.FREE_MAX_MS)}, small watermark",
            style = MaterialTheme.typography.bodySmall,
            color = TextAndIconWhite,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Go Pro",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = PremiumGold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** The record button and, while recording, pause next to it. */
@Composable
private fun RecordControls(
    phase: RecordingPhase,
    vertical: Boolean,
    enabled: Boolean,
    onRecord: () -> Unit,
    onPause: () -> Unit,
    tools: @Composable () -> Unit
) {
    val recording = phase == RecordingPhase.Recording || phase == RecordingPhase.Paused
    val pause: @Composable () -> Unit = {
        if (recording) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(FloatingFill)
                    .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    .clickable(role = Role.Button, onClick = onPause)
                    .semantics {
                        contentDescription = if (phase == RecordingPhase.Paused) "Continue recording" else "Pause recording"
                    }
            ) {
                Icon(
                    if (phase == RecordingPhase.Paused) AppIcons.Play else AppIcons.Pause,
                    contentDescription = null,
                    tint = TextAndIconWhite,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            Spacer(Modifier.size(52.dp))
        }
    }
    val record: @Composable () -> Unit = {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(74.dp)
                .clip(CircleShape)
                .border(4.dp, Color.White.copy(alpha = if (enabled) 1f else 0.4f), CircleShape)
                .clickable(enabled = enabled && phase != RecordingPhase.Saving, role = Role.Button, onClick = onRecord)
                .semantics { contentDescription = if (recording) "Stop recording" else "Start recording" }
        ) {
            when {
                phase == RecordingPhase.Saving ->
                    CircularProgressIndicator(color = TextAndIconWhite, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                recording -> Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(DangerRed)
                )
                else -> Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(DangerRed.copy(alpha = if (enabled) 1f else 0.4f))
                )
            }
        }
    }
    if (vertical) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            pause()
            record()
            tools()
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            pause()
            record()
            tools()
        }
    }
}

/** Opens and closes the row of tools. Sits next to the record button. */
@Composable
private fun ToolsButton(open: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (open) Color.White else FloatingFill)
            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (open) "Close tools" else "Open tools" }
    ) {
        Icon(
            AppIcons.SlidersHorizontal,
            contentDescription = null,
            tint = if (open) Color(0xFF111418) else TextAndIconWhite,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Shown once: how the script box is handled. */
@Composable
private fun ScriptHints(onDone: () -> Unit) {
    StudioCard(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 380.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Your script box", style = MaterialTheme.typography.titleSmall, color = TextAndIconWhite)
            Spacer(Modifier.height(8.dp))
            HintLine(AppIcons.Play, "Tap the script to start or pause it. Drag it to scroll.")
            HintLine(AppIcons.Plus, "Minus and plus change the speed. Hold one to change it fast.")
            HintLine(AppIcons.Move, "The two handles move the box and change its size.")
            Spacer(Modifier.height(12.dp))
            PrimaryButton(text = "Got it", onClick = onDone, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HintLine(icon: ImageVector, text: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = TextMuted, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = TextAndIconWhite)
    }
}

/**
 * The script in a box that floats on the camera picture, with a bar of controls under it: back to
 * the start, play or pause, the speed, and two handles to move the box and to change its size.
 * [modifier] gives the room the box may move in.
 */
@Composable
private fun ScriptBox(
    viewModel: RecordingViewModel,
    settings: RecordingSettings,
    languageReady: Boolean,
    onChooseLanguage: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val roomWidth = constraints.maxWidth.toFloat()
        val roomHeight = constraints.maxHeight.toFloat()
        val smallestWidth = minOf(with(density) { 300.dp.toPx() }, roomWidth)
        val smallestHeight = minOf(with(density) { 132.dp.toPx() }, roomHeight)
        val boxWidth = (roomWidth * settings.overlayWidth).coerceIn(smallestWidth, roomWidth)
        val boxHeight = (roomHeight * settings.overlayHeight).coerceIn(smallestHeight, roomHeight)
        val left = (roomWidth - boxWidth) * settings.overlayX
        val top = (roomHeight - boxHeight) * settings.overlayY

        // The drag handlers live as long as the box, so they read the newest numbers through this
        val place by rememberUpdatedState(BoxPlace(roomWidth, roomHeight, boxWidth, boxHeight, left, top, smallestWidth, smallestHeight))
        fun store(newLeft: Float, newTop: Float, newWidth: Float, newHeight: Float) {
            val freeX = place.roomWidth - newWidth
            val freeY = place.roomHeight - newHeight
            viewModel.update {
                it.copy(
                    overlayWidth = newWidth / place.roomWidth,
                    overlayHeight = newHeight / place.roomHeight,
                    overlayX = if (freeX > 1f) (newLeft / freeX).coerceIn(0f, 1f) else 0.5f,
                    overlayY = if (freeY > 1f) (newTop / freeY).coerceIn(0f, 1f) else 0f
                )
            }
        }

        val corner = 12.dp
        Column(
            modifier = Modifier
                .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                .size(with(density) { boxWidth.toDp() }, with(density) { boxHeight.toDp() })
        ) {
            ScriptOverlay(
                text = viewModel.scriptText,
                words = viewModel.words,
                prompter = viewModel.prompter,
                settings = settings,
                voiceWord = viewModel::voiceWord,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
                    .background(Color.Black.copy(alpha = settings.overlayOpacity))
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(bottomStart = corner, bottomEnd = corner))
                    .background(BarFill)
            ) {
                if (viewModel.words.isNotEmpty()) {
                    BarButton(AppIcons.ArrowUpToLine, "Back to the start of the script") { viewModel.prompter.backToStart() }
                    if (settings.scrollMode != ScrollMode.MANUAL) {
                        val playing = viewModel.prompter.playing
                        BarButton(
                            if (playing) AppIcons.Pause else AppIcons.Play,
                            if (playing) "Pause the script" else "Start the script"
                        ) { viewModel.prompter.playing = !playing }
                    }
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        viewModel.words.isEmpty() -> Unit
                        settings.scrollMode == ScrollMode.FIXED -> SpeedStepper(
                            wordsPerMinute = settings.speedWpm,
                            onChange = { step ->
                                viewModel.update {
                                    it.copy(speedWpm = (it.speedWpm + step).coerceIn(ScriptText.MIN_WPM, ScriptText.MAX_WPM))
                                }
                            }
                        )
                        settings.scrollMode == ScrollMode.VOICE && !languageReady -> BarText("Choose a language", onChooseLanguage)
                        settings.scrollMode == ScrollMode.VOICE -> BarText(
                            when (viewModel.voiceState) {
                                VoiceState.LISTENING -> "Listening"
                                VoiceState.FAILED -> "Not listening"
                                else -> "Getting ready"
                            },
                            onClick = null
                        )
                        else -> BarText("Drag to scroll", onClick = null)
                    }
                }
                BarHandle(AppIcons.Move, "Move the script box") { drag ->
                    val current = place
                    store(
                        (current.left + drag.x).coerceIn(0f, current.roomWidth - current.width),
                        (current.top + drag.y).coerceIn(0f, current.roomHeight - current.height),
                        current.width,
                        current.height
                    )
                }
                BarHandle(AppIcons.MoveDiagonal2, "Change the size of the script box") { drag ->
                    val current = place
                    store(
                        current.left,
                        current.top,
                        (current.width + drag.x).coerceIn(current.smallestWidth, current.roomWidth - current.left),
                        (current.height + drag.y).coerceIn(current.smallestHeight, current.roomHeight - current.top)
                    )
                }
            }
        }
    }
}

/** Where the script box is, in pixels, inside the room it may move in. */
private data class BoxPlace(
    val roomWidth: Float,
    val roomHeight: Float,
    val width: Float,
    val height: Float,
    val left: Float,
    val top: Float,
    val smallestWidth: Float,
    val smallestHeight: Float
)

/** Fill of the bar under the script: solid enough to read on any picture. */
internal val BarFill = Color(0xE61B1D20)

@Composable
internal fun BarButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Icon(icon, contentDescription = null, tint = TextAndIconWhite, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BarText(text: String, onClick: (() -> Unit)?) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = if (onClick != null) PremiumGold else TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 12.dp)
    )
}

/** A handle that is dragged, not tapped. [onDrag] gets each move in pixels. */
@Composable
private fun BarHandle(icon: ImageVector, description: String, onDrag: (Offset) -> Unit) {
    val currentOnDrag by rememberUpdatedState(onDrag)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectDragGestures { change, amount ->
                    change.consume()
                    currentOnDrag(amount)
                }
            }
    ) {
        Icon(icon, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
    }
}

/** "- 140 wpm +". A tap changes the speed by 5; holding keeps changing it. */
@Composable
internal fun SpeedStepper(wordsPerMinute: Int, onChange: (step: Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RepeatButton(AppIcons.Minus, "Slower") { onChange(-5) }
        Text(
            text = "$wordsPerMinute wpm",
            style = MaterialTheme.typography.labelLarge,
            color = TextAndIconWhite,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 68.dp)
        )
        RepeatButton(AppIcons.Plus, "Faster") { onChange(5) }
    }
}

@Composable
internal fun RepeatButton(icon: ImageVector, description: String, onStep: () -> Unit) {
    val currentOnStep by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    currentOnStep()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        currentOnStep()
                        val repeating = scope.launch {
                            delay(400)
                            while (true) {
                                currentOnStep()
                                delay(70)
                            }
                        }
                        tryAwaitRelease()
                        repeating.cancel()
                    }
                )
            }
    ) {
        Icon(icon, contentDescription = null, tint = TextAndIconWhite, modifier = Modifier.size(18.dp))
    }
}
