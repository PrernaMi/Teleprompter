package com.prernamittal.teleprompter.features.home

import com.prernamittal.teleprompter.features.floating.rememberFloatingLauncher
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.painterResource
import com.prernamittal.teleprompter.R
import com.prernamittal.teleprompter.core.common.appContainer
import com.prernamittal.teleprompter.core.common.screenViewModel
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.Accent
import com.prernamittal.teleprompter.core.theme.DangerRed
import com.prernamittal.teleprompter.core.theme.DangerSoft
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.OutlineSubtle
import com.prernamittal.teleprompter.core.theme.PrimaryButton
import com.prernamittal.teleprompter.core.theme.PrimaryButtonColor
import com.prernamittal.teleprompter.core.theme.ScreenPadding
import com.prernamittal.teleprompter.core.theme.SecondaryButton
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioChip
import com.prernamittal.teleprompter.core.theme.StudioConfirmDialog
import com.prernamittal.teleprompter.core.theme.StudioDialog
import com.prernamittal.teleprompter.core.theme.StudioIconButton
import com.prernamittal.teleprompter.core.theme.StudioMenu
import com.prernamittal.teleprompter.core.theme.StudioMenuDivider
import com.prernamittal.teleprompter.core.theme.StudioMenuRow
import com.prernamittal.teleprompter.core.theme.SurfaceRaised
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextFaint
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.core.theme.studioTextFieldColors
import com.prernamittal.teleprompter.core.ui.VideoThumbnail
import com.prernamittal.teleprompter.core.ui.formatAgo
import com.prernamittal.teleprompter.core.ui.formatClock
import com.prernamittal.teleprompter.core.ui.openStorePage
import com.prernamittal.teleprompter.core.ui.shareApp
import com.prernamittal.teleprompter.core.ui.shareVideo
import kotlinx.coroutines.launch
import com.prernamittal.teleprompter.script.ScriptText

private enum class HomeTab { SCRIPTS, RECORDINGS }

@Composable
fun HomeScreen(
    onOpenScript: (Long) -> Unit,
    onRecordWithoutScript: () -> Unit,
    onOpenRecording: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLanguagePacks: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val viewModel = screenViewModel { HomeViewModel(it) }
    val float = rememberFloatingLauncher()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recordings = appContainer().recordings
    val context = LocalContext.current

    var tab by rememberSaveable { mutableStateOf(HomeTab.SCRIPTS) }
    var scriptToDelete by remember { mutableStateOf<ScriptRow?>(null) }
    var scriptToRename by remember { mutableStateOf<ScriptRow?>(null) }
    var recordingToDelete by remember { mutableStateOf<RecordingRow?>(null) }

    scriptToDelete?.let { script ->
        StudioConfirmDialog(
            title = "Delete this script?",
            message = "\"${script.title}\" will be removed. Videos you recorded with it stay.",
            confirmLabel = "Delete",
            icon = AppIcons.Trash2,
            onConfirm = {
                scriptToDelete = null
                viewModel.deleteScript(script.id)
            },
            onDismiss = { scriptToDelete = null },
            destructive = true
        )
    }

    recordingToDelete?.let { row ->
        StudioConfirmDialog(
            title = "Delete this recording?",
            message = if (row.inGallery) {
                "The video will be deleted from this app and from your gallery."
            } else {
                "The video will be deleted. It was not saved to your gallery."
            },
            confirmLabel = "Delete",
            icon = AppIcons.Trash2,
            onConfirm = {
                recordingToDelete = null
                viewModel.deleteRecording(row.recording.id)
            },
            onDismiss = { recordingToDelete = null },
            destructive = true
        )
    }

    scriptToRename?.let { script ->
        RenameDialog(
            current = script.title,
            onDismiss = { scriptToRename = null },
            onSave = { name ->
                scriptToRename = null
                viewModel.renameScript(script.id, name)
            }
        )
    }

    val newScript = { viewModel.createScript(onOpenScript) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    // Leaving Home: shut at once, so the drawer is not half open when the creator comes back
    val leaveFor: (() -> Unit) -> Unit = { action ->
        scope.launch { drawerState.snapTo(DrawerValue.Closed) }
        action()
    }
    // Staying on Home: slide shut
    val stayFor: (() -> Unit) -> Unit = { action ->
        action()
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        drawerContent = {
            HomeDrawer(
                scriptCount = state.scripts.size,
                recordingCount = state.recordings.size,
                showingRecordings = tab == HomeTab.RECORDINGS,
                onNewScript = { leaveFor(newScript) },
                onRecordWithoutScript = { leaveFor(onRecordWithoutScript) },
                onShowScripts = { stayFor { tab = HomeTab.SCRIPTS } },
                onShowRecordings = { stayFor { tab = HomeTab.RECORDINGS } },
                onOpenLanguagePacks = { leaveFor(onOpenLanguagePacks) },
                onOpenSettings = { leaveFor(onOpenSettings) },
                onShareApp = { stayFor { shareApp(context) } },
                onRateApp = { stayFor { openStorePage(context) } },
                onOpenPrivacy = { leaveFor(onOpenPrivacy) }
            )
        }
    ) {
    Scaffold(containerColor = GlobalBackground) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = ScreenPadding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioIconButton(
                        icon = AppIcons.Menu,
                        description = "Open menu",
                        onClick = { scope.launch { drawerState.open() } }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextAndIconWhite
                        )
                        Text(
                            text = "Read your script while you record",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    StudioIconButton(icon = AppIcons.Settings, description = "Settings", onClick = onOpenSettings)
                }
            }

            item { NewScriptCard(onNewScript = newScript, onRecordWithoutScript = onRecordWithoutScript) }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioChip(
                        text = "Scripts" + countSuffix(state.scripts.size),
                        selected = tab == HomeTab.SCRIPTS,
                        onClick = { tab = HomeTab.SCRIPTS },
                        modifier = Modifier.weight(1f)
                    )
                    StudioChip(
                        text = "My recordings" + countSuffix(state.recordings.size),
                        selected = tab == HomeTab.RECORDINGS,
                        onClick = { tab = HomeTab.RECORDINGS },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (tab) {
                HomeTab.SCRIPTS -> {
                    if (state.loaded && state.scripts.isEmpty()) {
                        item {
                            EmptyState(
                                icon = AppIcons.FileText,
                                text = "No scripts yet. Write your first one.",
                                actionLabel = "New script",
                                onAction = newScript
                            )
                        }
                    } else {
                        items(state.scripts, key = { "script-${it.id}" }) { script ->
                            ScriptListRow(
                                script = script,
                                onOpen = { onOpenScript(script.id) },
                                onFloat = { float(script.id) },
                                onRename = { scriptToRename = script },
                                onDuplicate = { viewModel.duplicateScript(script.id) },
                                onDelete = { scriptToDelete = script }
                            )
                        }
                    }
                }

                HomeTab.RECORDINGS -> {
                    if (state.loaded && state.recordings.isEmpty()) {
                        item {
                            EmptyState(
                                icon = AppIcons.Video,
                                text = "No recordings yet. Your videos will be listed here.",
                                actionLabel = "Record now",
                                onAction = onRecordWithoutScript
                            )
                        }
                    } else {
                        items(state.recordings, key = { "recording-${it.recording.id}" }) { row ->
                            RecordingListRow(
                                row = row,
                                onOpen = { onOpenRecording(row.recording.id) },
                                onShare = { shareVideo(context, recordings.shareUri(row.recording)) },
                                onDelete = { recordingToDelete = row }
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

private fun countSuffix(count: Int): String = if (count > 0) "  $count" else ""

/** The top card: what the app does and the button that starts a new script. */
@Composable
private fun NewScriptCard(onNewScript: () -> Unit, onRecordWithoutScript: () -> Unit) {
    StudioCard(modifier = Modifier.fillMaxWidth(), corner = 20.dp) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Write it once,",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextAndIconWhite
                    )
                    Text(
                        text = "say it right",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Accent
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Your script scrolls next to the camera lens while you record. It is never part of the video.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                PrompterPicture(modifier = Modifier.size(88.dp))
            }
            Spacer(modifier = Modifier.height(16.dp))
            PrimaryButton(
                text = "New script",
                icon = AppIcons.Plus,
                onClick = onNewScript,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            SecondaryButton(
                text = "Record without a script",
                icon = AppIcons.Video,
                onClick = onRecordWithoutScript,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** The app icon, shown in the home card. */
@Composable
private fun PrompterPicture(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.app_icon_art),
        contentDescription = null,
        modifier = modifier
    )
}

@Composable
private fun EmptyState(icon: ImageVector, text: String, actionLabel: String, onAction: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = TextFaint, modifier = Modifier.size(36.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        Spacer(modifier = Modifier.height(16.dp))
        SecondaryButton(text = actionLabel, onClick = onAction)
    }
}

@Composable
private fun ScriptListRow(
    script: ScriptRow,
    onOpen: () -> Unit,
    onFloat: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    StudioCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = script.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextAndIconWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = script.firstLine.ifEmpty { "Empty script" },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = listOf(
                        ScriptText.formatWordCount(script.wordCount),
                        ScriptText.formatReadTime(script.readTimeMs),
                        formatAgo(script.updatedAt)
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                StudioIconButton(
                    icon = AppIcons.EllipsisVertical,
                    description = "More actions for ${script.title}",
                    onClick = { menuOpen = true },
                    tint = TextMuted
                )
                StudioMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                    StudioMenuRow("Float over apps", AppIcons.Layers, onClick = { menuOpen = false; onFloat() })
                    StudioMenuDivider()
                    StudioMenuRow("Rename", AppIcons.Pencil, onClick = { menuOpen = false; onRename() })
                    StudioMenuDivider()
                    StudioMenuRow("Duplicate", AppIcons.Copy, onClick = { menuOpen = false; onDuplicate() })
                    StudioMenuDivider()
                    StudioMenuRow("Delete", AppIcons.Trash2, onClick = { menuOpen = false; onDelete() }, color = DangerSoft)
                }
            }
        }
    }
}

@Composable
private fun RecordingListRow(
    row: RecordingRow,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val recording = row.recording
    StudioCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceRaised),
                contentAlignment = Alignment.Center
            ) {
                VideoThumbnail(videoUri = recording.fileUri)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextAndIconWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${formatClock(recording.durationMs)}  ·  ${formatAgo(recording.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (row.inGallery) "Saved to gallery" else "Not saved to gallery yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextFaint,
                    maxLines = 1
                )
            }
            Box {
                StudioIconButton(
                    icon = AppIcons.EllipsisVertical,
                    description = "More actions for ${row.title}",
                    onClick = { menuOpen = true },
                    tint = TextMuted
                )
                StudioMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                    StudioMenuRow("Share", AppIcons.Share, onClick = { menuOpen = false; onShare() })
                    StudioMenuDivider()
                    StudioMenuRow("Delete", AppIcons.Trash2, onClick = { menuOpen = false; onDelete() }, color = DangerSoft)
                }
            }
        }
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    StudioDialog(onDismiss = onDismiss) {
        Text(
            text = "Rename script",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TextAndIconWhite
        )
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(80) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Done,
                capitalization = KeyboardCapitalization.Sentences
            ),
            keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onSave(name) }),
            shape = RoundedCornerShape(10.dp),
            colors = studioTextFieldColors()
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
            PrimaryButton("Save", onClick = { onSave(name) }, modifier = Modifier.weight(1f), enabled = name.isNotBlank())
        }
    }
}
