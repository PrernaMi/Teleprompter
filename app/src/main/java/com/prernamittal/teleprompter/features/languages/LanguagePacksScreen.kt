package com.prernamittal.teleprompter.features.languages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.core.common.appContainer
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.DangerSoft
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.OutlineSubtle
import com.prernamittal.teleprompter.core.theme.ScreenPadding
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioConfirmDialog
import com.prernamittal.teleprompter.core.theme.StudioIconButton
import com.prernamittal.teleprompter.core.theme.StudioTopBar
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.core.ui.formatMegabytes
import com.prernamittal.teleprompter.speech.SpeechPack
import com.prernamittal.teleprompter.speech.SpeechPacks
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Lists the speech models for Follow my voice: which are on the phone, download more, delete. */
@Composable
fun LanguagePacksScreen(onBack: () -> Unit) {
    val container = appContainer()
    val store = container.speechPacks
    val installed by store.installed.collectAsState()
    val inUse by remember { container.settings.recordingSettings.map { it.speechLanguage } }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    var toDownload by remember { mutableStateOf<SpeechPack?>(null) }
    var toDelete by remember { mutableStateOf<SpeechPack?>(null) }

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
    toDelete?.let { pack ->
        StudioConfirmDialog(
            title = "Delete ${pack.name}?",
            message = "Frees ${formatMegabytes(store.bytesOnDisk(pack))}. You can download it again whenever you need it.",
            confirmLabel = "Delete",
            icon = AppIcons.Trash2,
            onConfirm = {
                toDelete = null
                scope.launch { store.delete(pack) }
            },
            onDismiss = { toDelete = null },
            destructive = true
        )
    }
    PackDownloadDialog()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlobalBackground)
    ) {
        StudioTopBar(title = "Language packs", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Follow my voice needs one pack for the language you speak. Packs are downloaded once and then work without internet.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
            Spacer(Modifier.height(4.dp))
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SpeechPacks.all.forEachIndexed { index, pack ->
                        if (index > 0) HorizontalDivider(color = OutlineSubtle)
                        val ready = pack.code in installed
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (pack.name == pack.nativeName) pack.name else "${pack.name}  ·  ${pack.nativeName}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextAndIconWhite
                                )
                                Text(
                                    text = when {
                                        ready && pack.code == inUse -> "On this phone, in use  ·  ${formatMegabytes(store.bytesOnDisk(pack))}"
                                        ready -> "On this phone  ·  ${formatMegabytes(store.bytesOnDisk(pack))}"
                                        else -> "${pack.sizeLabel} download"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            if (ready) {
                                StudioIconButton(
                                    icon = AppIcons.Trash2,
                                    description = "Delete ${pack.name}",
                                    onClick = { toDelete = pack },
                                    tint = DangerSoft
                                )
                            } else {
                                StudioIconButton(
                                    icon = AppIcons.Download,
                                    description = "Download ${pack.name}",
                                    onClick = { toDownload = pack }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Speech is recognised on your phone. Your voice is never sent anywhere.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
