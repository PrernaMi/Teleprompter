package com.prernamittal.teleprompter.features.settings

import com.prernamittal.teleprompter.billing.EVERYTHING_FREE
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.BuildConfig
import com.prernamittal.teleprompter.core.common.appContainer
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.OutlineSubtle
import com.prernamittal.teleprompter.core.theme.PremiumGold
import com.prernamittal.teleprompter.core.theme.RowText
import com.prernamittal.teleprompter.core.theme.ScreenPadding
import com.prernamittal.teleprompter.core.theme.SectionLabel
import com.prernamittal.teleprompter.core.theme.StudioCard
import com.prernamittal.teleprompter.core.theme.StudioChip
import com.prernamittal.teleprompter.core.theme.StudioMessageDialog
import com.prernamittal.teleprompter.core.theme.StudioSlider
import com.prernamittal.teleprompter.core.theme.StudioSwitch
import com.prernamittal.teleprompter.core.theme.StudioTopBar
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.data.RecordingLibrary
import com.prernamittal.teleprompter.data.RecordingSettings
import com.prernamittal.teleprompter.features.pro.restoreMessage
import com.prernamittal.teleprompter.script.ScriptText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenLanguagePacks: () -> Unit,
    onOpenPro: () -> Unit,
    onOpenPrivacy: () -> Unit
) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val isPro by container.proStatus.isPro.collectAsState()
    val debugPro by container.settings.debugPro.collectAsState(initial = false)

    // Shown from memory so sliders move at once; written to storage a moment after the last change
    var settings by remember { mutableStateOf<RecordingSettings?>(null) }
    LaunchedEffect(Unit) { settings = container.settings.recordingSettings.first() }
    LaunchedEffect(settings) {
        val latest = settings ?: return@LaunchedEffect
        delay(250)
        container.settings.update { stored ->
            stored.copy(
                frontCamera = latest.frontCamera,
                speedWpm = latest.speedWpm,
                textSizeSp = latest.textSizeSp,
                countdownSeconds = latest.countdownSeconds
            )
        }
    }

    var message by remember { mutableStateOf<String?>(null) }
    var restoring by remember { mutableStateOf(false) }
    message?.let {
        StudioMessageDialog(
            title = "Restore purchase",
            message = it,
            icon = AppIcons.Crown,
            accent = PremiumGold,
            onDismiss = { message = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlobalBackground)
    ) {
        StudioTopBar(title = "Settings", onBack = onBack)
        val current = settings
        if (current == null) return@Column
        val change: ((RecordingSettings) -> RecordingSettings) -> Unit = { edit -> settings = edit(current) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionLabel("Recording")
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingBlock("Camera", "The camera the recording screen opens with.") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioChip("Front", selected = current.frontCamera, onClick = { change { it.copy(frontCamera = true) } })
                            StudioChip("Back", selected = !current.frontCamera, onClick = { change { it.copy(frontCamera = false) } })
                        }
                    }
                    Divider()
                    SettingBlock("Scroll speed", "${current.speedWpm} words a minute. Most people speak at 130 to 160.") {
                        StudioSlider(
                            value = current.speedWpm.toFloat(),
                            onValueChange = { value -> change { it.copy(speedWpm = (value / 5f).roundToInt() * 5) } },
                            valueRange = ScriptText.MIN_WPM.toFloat()..ScriptText.MAX_WPM.toFloat(),
                            modifier = Modifier.semantics { contentDescription = "Scroll speed" }
                        )
                    }
                    Divider()
                    SettingBlock("Text size", "Size ${current.textSizeSp}. Larger text is easier to read from a distance.") {
                        StudioSlider(
                            value = current.textSizeSp.toFloat(),
                            onValueChange = { value -> change { it.copy(textSizeSp = value.roundToInt()) } },
                            valueRange = RecordingSettings.TEXT_SIZES.first.toFloat()..RecordingSettings.TEXT_SIZES.last.toFloat(),
                            modifier = Modifier.semantics { contentDescription = "Text size" }
                        )
                    }
                    Divider()
                    SettingBlock("Countdown", "Time to get ready after you press record.") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RecordingSettings.COUNTDOWNS.forEach { seconds ->
                                StudioChip(
                                    text = if (seconds == 0) "Off" else "$seconds s",
                                    selected = current.countdownSeconds == seconds,
                                    onClick = { change { it.copy(countdownSeconds = seconds) } }
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = "Changes you make on the recording screen are remembered here too.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            SectionLabel("Follow my voice")
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                LinkRow(AppIcons.Languages, "Language packs", "Download or delete speech languages", AppIcons.ChevronRight, onOpenLanguagePacks)
            }

            SectionLabel("Videos")
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(AppIcons.Folder, contentDescription = null, tint = TextMuted, modifier = Modifier.padding(top = 2.dp).size(20.dp))
                    Spacer(Modifier.width(14.dp))
                    RowText(
                        title = "Save location",
                        subtitle = "Movies/${RecordingLibrary.GALLERY_FOLDER} in your gallery. A recording stays inside the app until you press Save to gallery."
                    )
                }
            }

            if (!EVERYTHING_FREE) {
                SectionLabel("Pro")
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        LinkRow(
                            icon = AppIcons.Crown,
                            title = "Teleprompter Pro",
                            subtitle = if (isPro) "Active on this phone" else "No time limit, no watermark, 4K and 60 fps",
                            trailing = AppIcons.ChevronRight,
                            onClick = onOpenPro,
                            iconTint = PremiumGold
                        )
                        Divider()
                        LinkRow(
                            icon = AppIcons.RefreshCw,
                            title = "Restore purchase",
                            subtitle = if (restoring) "Checking with Google Play" else "Bought Pro before? Get it back",
                            trailing = null,
                            onClick = {
                                if (!restoring) {
                                    restoring = true
                                    scope.launch {
                                        message = restoreMessage(container.proStatus.restore())
                                        restoring = false
                                    }
                                }
                            }
                        )
                        if (BuildConfig.DEBUG) {
                            Divider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RowText(
                                    title = "Pro for testing",
                                    subtitle = "Debug builds only. Turns Pro on without a purchase.",
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(12.dp))
                                StudioSwitch(
                                    checked = debugPro,
                                    onCheckedChange = { on -> scope.launch { container.settings.setDebugPro(on) } }
                                )
                            }
                        }
                    }
                }
            }

            SectionLabel("About")
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    LinkRow(AppIcons.ShieldCheck, "Privacy policy", "Nothing leaves your phone", AppIcons.ChevronRight, onOpenPrivacy)
                    Divider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(AppIcons.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(14.dp))
                        Text("App version", style = MaterialTheme.typography.bodyLarge, color = TextAndIconWhite, modifier = Modifier.weight(1f))
                        Text(
                            text = BuildConfig.VERSION_NAME,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextMuted,
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(color = OutlineSubtle)
}

/** A setting with its name and explanation above the control. */
@Composable
private fun SettingBlock(title: String, subtitle: String, control: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        RowText(title = title, subtitle = subtitle)
        Spacer(Modifier.height(8.dp))
        control()
    }
}

/** A row that opens something or does something when tapped. */
@Composable
private fun LinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: ImageVector?,
    onClick: () -> Unit,
    iconTint: androidx.compose.ui.graphics.Color = TextMuted
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        RowText(title = title, subtitle = subtitle, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Icon(trailing, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
        }
    }
}
