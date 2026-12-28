package com.prernamittal.teleprompter.features.editor

import com.prernamittal.teleprompter.core.theme.SecondaryButton
import com.prernamittal.teleprompter.features.floating.rememberFloatingLauncher
import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.core.common.screenViewModel
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.PrimaryButton
import com.prernamittal.teleprompter.core.theme.ScreenPadding
import com.prernamittal.teleprompter.core.theme.StudioChip
import com.prernamittal.teleprompter.core.theme.StudioConfirmDialog
import com.prernamittal.teleprompter.core.theme.StudioMessageDialog
import com.prernamittal.teleprompter.core.theme.StudioTopBar
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextFaint
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.core.theme.studioTextFieldColors
import com.prernamittal.teleprompter.script.ScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ScriptEditorScreen(
    scriptId: Long,
    onBack: () -> Unit,
    onStartRecording: (Long) -> Unit
) {
    val viewModel = screenViewModel(key = "editor-$scriptId") { ScriptEditorViewModel(it, scriptId) }
    val speed by viewModel.speedWpm.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var confirmClear by remember { mutableStateOf(false) }
    var confirmEmptyRecording by remember { mutableStateOf(false) }
    var importedText by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    // The script was deleted elsewhere: nothing to edit
    LaunchedEffect(viewModel.missing) { if (viewModel.missing) onBack() }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val read = readTextFile(context, uri)
            when {
                read == null -> notice = "This file could not be read. Pick a plain text (.txt) file."
                read.isBlank() -> notice = "This file is empty."
                viewModel.text.text.isBlank() -> viewModel.replaceText(read)
                else -> importedText = read
            }
        }
    }

    val float = rememberFloatingLauncher()
    val startFloating = {
        scope.launch {
            viewModel.flush()
            float(scriptId)
        }
        Unit
    }

    val startRecording = {
        scope.launch {
            viewModel.flush()
            onStartRecording(scriptId)
        }
        Unit
    }

    if (confirmClear) {
        StudioConfirmDialog(
            title = "Clear the script?",
            message = "All text in this script will be removed. The title stays.",
            confirmLabel = "Clear",
            icon = AppIcons.Eraser,
            onConfirm = {
                confirmClear = false
                viewModel.replaceText("")
            },
            onDismiss = { confirmClear = false },
            destructive = true
        )
    }

    importedText?.let { incoming ->
        StudioConfirmDialog(
            title = "Replace the current text?",
            message = "The file has ${ScriptText.formatWordCount(ScriptText.wordCount(incoming))}. It will take the place of what is in this script now.",
            confirmLabel = "Replace",
            icon = AppIcons.FileUp,
            onConfirm = {
                importedText = null
                viewModel.replaceText(incoming)
            },
            onDismiss = { importedText = null }
        )
    }

    if (confirmEmptyRecording) {
        StudioConfirmDialog(
            title = "Record without a script?",
            message = "This script is empty, so nothing will scroll while you record.",
            confirmLabel = "Record",
            icon = AppIcons.Video,
            onConfirm = {
                confirmEmptyRecording = false
                startRecording()
            },
            onDismiss = { confirmEmptyRecording = false }
        )
    }

    notice?.let { message ->
        StudioMessageDialog(
            title = "Import",
            message = message,
            icon = AppIcons.CircleAlert,
            onDismiss = { notice = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlobalBackground)
    ) {
        StudioTopBar(title = "Script", onBack = onBack) {
            Text(
                text = when {
                    !viewModel.loaded -> ""
                    viewModel.unsaved -> "Saving"
                    else -> "Saved"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextFaint,
                modifier = Modifier.padding(end = ScreenPadding)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = ScreenPadding)
        ) {
            OutlinedTextField(
                value = viewModel.title,
                onValueChange = viewModel::onTitleChange,
                singleLine = true,
                placeholder = { Text("Title", style = MaterialTheme.typography.titleMedium) },
                textStyle = MaterialTheme.typography.titleMedium,
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Next,
                    capitalization = KeyboardCapitalization.Sentences
                ),
                shape = RoundedCornerShape(10.dp),
                colors = studioTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StudioChip(
                    text = "Paste",
                    icon = AppIcons.Clipboard,
                    selected = false,
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isEmpty()) notice = "There is no text to paste. Copy your script first."
                        else viewModel.insertAtCursor(pasted)
                    }
                )
                StudioChip(
                    text = "Import .txt",
                    icon = AppIcons.FileUp,
                    selected = false,
                    onClick = { importer.launch(arrayOf("text/plain")) }
                )
                StudioChip(
                    text = "Clear",
                    icon = AppIcons.Eraser,
                    selected = false,
                    enabled = viewModel.text.text.isNotEmpty(),
                    onClick = { confirmClear = true }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = viewModel.text,
                onValueChange = viewModel::onTextChange,
                placeholder = { Text("Write or paste your script here", style = MaterialTheme.typography.bodyLarge) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextAndIconWhite),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(10.dp),
                colors = studioTextFieldColors(),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }

        // Stays above the keyboard, so the count and the button are always in reach
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = ScreenPadding, vertical = 12.dp)
        ) {
            val readTime = ScriptText.formatReadTime(ScriptText.readTimeMs(viewModel.wordCount, speed))
            Text(
                text = "${ScriptText.formatWordCount(viewModel.wordCount)}  ·  about $readTime at $speed words a minute",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(10.dp))
            PrimaryButton(
                text = "Start recording",
                icon = AppIcons.Video,
                enabled = viewModel.loaded,
                onClick = { if (viewModel.text.text.isBlank()) confirmEmptyRecording = true else startRecording() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            SecondaryButton(
                text = "Float over other apps",
                icon = AppIcons.Layers,
                onClick = startFloating,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Reads a text file the user picked. Returns null when it cannot be read as text or is too large. */
private suspend fun readTextFile(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val limit = 2 * 1024 * 1024
            val bytes = input.readBytes()
            if (bytes.size > limit) return@use null
            // A file that is not text shows up as zero bytes in the middle of it
            if (bytes.any { it == 0.toByte() }) return@use null
            val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            text.replace("\r\n", "\n").replace('\r', '\n')
        }
    } catch (e: Exception) {
        null
    }
}
