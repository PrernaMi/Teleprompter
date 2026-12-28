package com.prernamittal.teleprompter.features.recording

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prernamittal.teleprompter.core.theme.AppFontFamily
import com.prernamittal.teleprompter.core.theme.ButtonFill
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.data.RecordingSettings
import com.prernamittal.teleprompter.script.ScriptWord
import kotlinx.coroutines.delay

/** How far down the overlay the reading line sits. Close to the top, so the eyes stay near the lens. */
private const val READING_LINE = 0.3f

/**
 * The scrolling script. Tap to pause or continue, drag to move it. It draws only the paragraphs
 * that are on screen.
 */
@Composable
fun ScriptOverlay(
    text: String,
    words: List<ScriptWord>,
    prompter: PrompterState,
    settings: RecordingSettings,
    voiceWord: () -> Int,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val currentSettings by rememberUpdatedState(settings)
    val currentVoiceWord by rememberUpdatedState(voiceWord)

    // One clock for all scrolling: runs once per screen frame
    LaunchedEffect(prompter) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val seconds = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                prompter.onFrame(seconds, currentSettings.scrollMode, currentSettings.speedWpm, currentVoiceWord())
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .semantics { contentDescription = "Script. Tap to pause or continue, drag to move." }
            .pointerInput(prompter) {
                detectTapGestures(onTap = { prompter.playing = !prompter.playing })
            }
            .pointerInput(prompter) {
                detectVerticalDragGestures { change, amount ->
                    change.consume()
                    prompter.dragBy(amount)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val fullWidth = constraints.maxWidth
        val marginPx = (fullWidth * settings.sideMargin).toInt()
        val columnWidth = (fullWidth - 2 * marginPx).coerceAtLeast(1)
        val style = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = settings.textSizeSp.sp,
            lineHeight = (settings.textSizeSp * settings.lineSpacing).sp
        )
        val lineHeightPx = with(density) { style.lineHeight.toPx() }

        LaunchedEffect(text, words, columnWidth, settings.textSizeSp, settings.lineSpacing, density.fontScale) {
            // While a slider is dragged this restarts many times; wait for it to settle on long scripts
            if (prompter.layout != null && text.length > 3000) delay(120)
            prompter.applyLayout(ScriptLayout.build(text, words, measurer, style, columnWidth, lineHeightPx))
        }

        if (text.isBlank()) {
            Text(
                text = "No script. Recording without a prompt.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                textAlign = TextAlign.Center
            )
        }

        val textColor = Color(settings.textColor.argb)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // Mirrored for teleprompter glass, which flips the picture back
                .graphicsLayer { scaleX = if (settings.mirrorText) -1f else 1f }
        ) {
            val layout = prompter.layout ?: return@Canvas
            val lineY = size.height * READING_LINE
            val shift = lineY - prompter.scrollY
            var index = layout.firstParagraphBelow(-shift)
            while (index < layout.paragraphs.size) {
                val paragraph = layout.paragraphs[index]
                if (paragraph.top + shift > size.height) break
                paragraph.layout?.let { measured ->
                    translate(left = marginPx.toFloat(), top = paragraph.top + shift) {
                        drawText(measured, color = textColor)
                    }
                }
                index++
            }
        }

        // The reading line: a thin marker at both edges, so it never covers the words
        Canvas(modifier = Modifier.fillMaxSize()) {
            val lineY = size.height * READING_LINE
            val arrow = 7.dp.toPx()
            val marker = ButtonFill.copy(alpha = 0.9f)
            drawLine(
                color = ButtonFill.copy(alpha = 0.28f),
                start = Offset(arrow, lineY),
                end = Offset(size.width - arrow, lineY),
                strokeWidth = 1.dp.toPx()
            )
            drawPath(
                Path().apply {
                    moveTo(0f, lineY - arrow)
                    lineTo(arrow, lineY)
                    lineTo(0f, lineY + arrow)
                    close()
                },
                color = marker
            )
            drawPath(
                Path().apply {
                    moveTo(size.width, lineY - arrow)
                    lineTo(size.width - arrow, lineY)
                    lineTo(size.width, lineY + arrow)
                    close()
                },
                color = marker
            )
        }
    }
}
