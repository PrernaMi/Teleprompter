package com.prernamittal.teleprompter.features.recording

import androidx.compose.foundation.layout.heightIn
import com.prernamittal.teleprompter.core.theme.PrimarySelectedOutline
import com.prernamittal.teleprompter.core.theme.PrimarySelectedFill
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.billing.RecordingLimits
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.ButtonFill
import com.prernamittal.teleprompter.core.theme.GlobalBackground
import com.prernamittal.teleprompter.core.theme.PremiumGold
import com.prernamittal.teleprompter.core.theme.StudioChip
import com.prernamittal.teleprompter.core.theme.StudioSlider
import com.prernamittal.teleprompter.core.theme.StudioSwitch
import com.prernamittal.teleprompter.core.theme.SurfaceCardBackground
import com.prernamittal.teleprompter.core.theme.SurfaceRaised
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.data.RecordingSettings
import com.prernamittal.teleprompter.data.ScriptColor
import com.prernamittal.teleprompter.data.ScrollMode
import com.prernamittal.teleprompter.recording.FrameRatio
import com.prernamittal.teleprompter.recording.FrameResolution
import com.prernamittal.teleprompter.script.ScriptText
import com.prernamittal.teleprompter.speech.SpeechPacks
import kotlin.math.roundToInt

/** The tools in the row at the bottom of the recording screen. Each opens a small panel. */
enum class RecordingTool(val title: String, val icon: ImageVector) {
    SPEED("Speed", AppIcons.Gauge),
    TEXT("Text", AppIcons.ALargeSmall),
    OVERLAY("Overlay", AppIcons.Layers),
    MIRROR("Mirror", AppIcons.FlipHorizontal),
    MODE("Mode", AppIcons.AudioLines),
    VIDEO("Video", AppIcons.Video)
}

/** Tool row: always visible. Tapping a tool opens its panel, tapping the open tool again closes it. */
@Composable
fun RecordingToolRow(open: RecordingTool?, onToggle: (RecordingTool) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .background(GlobalBackground)
            .padding(top = 2.dp, bottom = 4.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(RecordingTool.entries) { tool ->
            val isOpen = open == tool
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    // The open tool is marked by a neutral raised tile, not by colour
                    .background(if (isOpen) SurfaceRaised else Color.Transparent)
                    .clickable(role = Role.Tab) { onToggle(tool) }
                    .semantics { selected = isOpen }
                    .widthIn(min = 56.dp)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Box {
                    Icon(tool.icon, contentDescription = null, tint = TextAndIconWhite, modifier = Modifier.size(21.dp))
                    if (isOpen) {
                        // Outline icons have one stroke weight, so the open tool is drawn again a
                        // hair to each side to read as bold
                        listOf(-0.45f to 0f, 0.45f to 0f, 0f to -0.45f, 0f to 0.45f).forEach { (dx, dy) ->
                            Icon(
                                tool.icon,
                                contentDescription = null,
                                tint = TextAndIconWhite,
                                modifier = Modifier.offset(dx.dp, dy.dp).size(21.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isOpen) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = TextAndIconWhite,
                    maxLines = 1
                )
            }
        }
    }
}

/** The panel of the open tool. */
@Composable
fun RecordingPanel(
    tool: RecordingTool,
    settings: RecordingSettings,
    isPro: Boolean,
    abilities: CameraAbilities,
    wordCount: Int,
    voiceState: VoiceState,
    languageReady: Boolean,
    /** The last words speech recognition understood, or empty. */
    heard: String,
    /** The size and frame rate that will really be recorded, after Pro and camera limits. */
    shownResolution: FrameResolution,
    shownFrameRate: Int,
    videoLocked: Boolean,
    onChange: ((RecordingSettings) -> RecordingSettings) -> Unit,
    onPickMode: (ScrollMode) -> Unit,
    onChangeLanguage: () -> Unit,
    onOpenPro: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceCardBackground)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when (tool) {
            RecordingTool.SPEED -> {
                SliderRow(
                    label = "Speed",
                    value = settings.speedWpm.toFloat(),
                    range = ScriptText.MIN_WPM.toFloat()..ScriptText.MAX_WPM.toFloat(),
                    valueText = "${settings.speedWpm} wpm",
                    onValue = { value -> onChange { it.copy(speedWpm = (value / 5f).roundToInt() * 5) } }
                )
                Caption(
                    when {
                        settings.scrollMode == ScrollMode.VOICE -> "Used in Fixed speed mode. In Follow my voice the script keeps your pace."
                        settings.scrollMode == ScrollMode.MANUAL -> "Used in Fixed speed mode. In Manual mode you move the script yourself."
                        wordCount == 0 -> "Words read per minute."
                        else -> "This script takes about ${ScriptText.formatReadTime(ScriptText.readTimeMs(wordCount, settings.speedWpm))}."
                    }
                )
            }

            RecordingTool.TEXT -> {
                SliderRow(
                    label = "Size",
                    value = settings.textSizeSp.toFloat(),
                    range = RecordingSettings.TEXT_SIZES.first.toFloat()..RecordingSettings.TEXT_SIZES.last.toFloat(),
                    valueText = "${settings.textSizeSp}",
                    onValue = { value -> onChange { it.copy(textSizeSp = value.roundToInt()) } }
                )
                SliderRow(
                    label = "Spacing",
                    value = settings.lineSpacing,
                    range = RecordingSettings.LINE_SPACINGS,
                    valueText = "${(settings.lineSpacing * 10).roundToInt() / 10f}×",
                    onValue = { value -> onChange { it.copy(lineSpacing = (value * 20).roundToInt() / 20f) } }
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    PanelLabel("Colour")
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        ScriptColor.entries.forEach { option ->
                            ColourSwatch(
                                option = option,
                                selected = option == settings.textColor,
                                onClick = { onChange { it.copy(textColor = option) } }
                            )
                        }
                    }
                }
            }

            RecordingTool.OVERLAY -> {
                SliderRow(
                    label = "Shade",
                    value = settings.overlayOpacity,
                    range = 0f..1f,
                    valueText = "${(settings.overlayOpacity * 100).roundToInt()}%",
                    onValue = { value -> onChange { it.copy(overlayOpacity = (value * 20).roundToInt() / 20f) } }
                )
                SliderRow(
                    label = "Margins",
                    value = settings.sideMargin,
                    range = RecordingSettings.SIDE_MARGINS,
                    valueText = "${(settings.sideMargin * 100).roundToInt()}%",
                    onValue = { value -> onChange { it.copy(sideMargin = (value * 100).roundToInt() / 100f) } }
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        Caption("Move and resize the script with the two handles under it.")
                    }
                    Spacer(Modifier.width(12.dp))
                    StudioChip(
                        text = "Reset place",
                        icon = AppIcons.RotateCcw,
                        selected = false,
                        onClick = {
                            val fresh = RecordingSettings()
                            onChange {
                                it.copy(
                                    overlayWidth = fresh.overlayWidth, overlayHeight = fresh.overlayHeight,
                                    overlayX = fresh.overlayX, overlayY = fresh.overlayY
                                )
                            }
                        }
                    )
                }
            }

            RecordingTool.MIRROR -> {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Mirror the script",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextAndIconWhite
                        )
                        Caption("For teleprompter glass, which flips the text back. The video is not mirrored.")
                    }
                    Spacer(Modifier.width(12.dp))
                    StudioSwitch(
                        checked = settings.mirrorText,
                        onCheckedChange = { on -> onChange { it.copy(mirrorText = on) } }
                    )
                }
            }

            RecordingTool.MODE -> {
                // All three always visible: each takes room in proportion to the length of its name
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    ScrollMode.entries.forEach { mode ->
                        val selected = mode == settings.scrollMode
                        val shape = RoundedCornerShape(10.dp)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(mode.label.length + 3f)
                                .clip(shape)
                                .background(if (selected) PrimarySelectedFill else SurfaceRaised)
                                .border(1.dp, if (selected) PrimarySelectedOutline else Color.Transparent, shape)
                                .selectable(selected = selected, role = Role.RadioButton, onClick = { onPickMode(mode) })
                                .heightIn(min = 44.dp)
                                .padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextAndIconWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                when (settings.scrollMode) {
                    ScrollMode.FIXED -> Caption("The script moves at ${settings.speedWpm} words a minute. Tap it to pause, drag to move it.")
                    ScrollMode.MANUAL -> Caption("The script only moves when you drag it.")
                    ScrollMode.VOICE -> {
                        val language = SpeechPacks.byCode(settings.speechLanguage)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (language != null && languageReady) language.name else "No language chosen",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = TextAndIconWhite
                                )
                                // Two lines always, so the panel does not change height while words come in
                                Text(
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    minLines = 2,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    text = when {
                                        language == null || !languageReady -> "Choose the language you speak to start."
                                        wordCount == 0 -> "There is no script to follow."
                                        voiceState == VoiceState.LISTENING && heard.isNotEmpty() -> "Heard: ${heard.lowercase()}"
                                        voiceState == VoiceState.LISTENING -> "Listening. The script moves as you say the words."
                                        voiceState == VoiceState.FAILED -> "Speech recognition could not start."
                                        else -> "Getting ready to listen."
                                    }
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            StudioChip(
                                text = if (language != null && languageReady) "Change" else "Choose",
                                icon = AppIcons.Languages,
                                selected = false,
                                onClick = onChangeLanguage
                            )
                        }
                    }
                }
            }

            RecordingTool.VIDEO -> {
                OptionRow("Size") {
                    FrameResolution.entries.forEach { option ->
                        val needsPro = !RecordingLimits.isResolutionAllowed(isPro, option)
                        val available = option != FrameResolution.UHD_4K || abilities.supports4k
                        StudioChip(
                            text = option.label,
                            icon = if (needsPro && available) AppIcons.Lock else null,
                            selected = option == shownResolution,
                            enabled = !videoLocked && available,
                            onClick = { if (needsPro) onOpenPro() else onChange { it.copy(resolution = option) } }
                        )
                    }
                }
                OptionRow("Frames") {
                    RecordingSettings.FRAME_RATES.forEach { option ->
                        val needsPro = !RecordingLimits.isFrameRateAllowed(isPro, option)
                        val available = option <= 30 || abilities.supports60fps
                        StudioChip(
                            text = "$option fps",
                            icon = if (needsPro && available) AppIcons.Lock else null,
                            selected = option == shownFrameRate,
                            enabled = !videoLocked && available,
                            onClick = { if (needsPro) onOpenPro() else onChange { it.copy(frameRate = option) } }
                        )
                    }
                }
                OptionRow("Shape") {
                    FrameRatio.entries.forEach { option ->
                        StudioChip(
                            text = option.label,
                            selected = option == settings.ratio,
                            enabled = !videoLocked,
                            onClick = { onChange { it.copy(ratio = option) } }
                        )
                    }
                }
                val notes = buildList {
                    if (videoLocked) add("Video settings cannot change while recording.")
                    if (!abilities.supports4k) add("4K is not available on this camera.")
                    if (!abilities.supports60fps) add("60 fps is not available on this camera.")
                    if (!isPro && (abilities.supports4k || abilities.supports60fps)) add("4K and 60 fps are part of Pro.")
                }
                if (notes.isNotEmpty()) Caption(notes.joinToString(" "))
            }
        }
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = TextAndIconWhite,
        maxLines = 1,
        modifier = Modifier.width(64.dp)
    )
}

@Composable
private fun Caption(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = TextMuted)
}

/** "Label  [-----o----]  value" */
@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValue: (Float) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PanelLabel(label)
        StudioSlider(
            value = value.coerceIn(range),
            onValueChange = onValue,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = label }
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = valueText,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = TextAndIconWhite,
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.End,
            maxLines = 1
        )
    }
}

/** A setting's name on the left and its choices on the right. */
@Composable
private fun OptionRow(label: String, choices: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PanelLabel(label)
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) { choices() }
    }
}

@Composable
private fun ColourSwatch(option: ScriptColor, selected: Boolean, onClick: () -> Unit) {
    // 44dp touch target around a 26dp dot
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = "${option.label} text"
                this.selected = selected
            }
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 34.dp else 26.dp)
                .border(if (selected) 2.dp else 0.dp, if (selected) ButtonFill else Color.Transparent, CircleShape)
                .padding(if (selected) 4.dp else 0.dp)
                .clip(CircleShape)
                .background(Color(option.argb))
        )
    }
}

/** Small gold "Pro" tag. */
@Composable
fun ProTag(modifier: Modifier = Modifier) {
    Text(
        text = "PRO",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = PremiumGold,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(PremiumGold.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}
