package com.prernamittal.teleprompter.features.floating

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.TextAndIconWhite
import com.prernamittal.teleprompter.core.theme.TextMuted
import com.prernamittal.teleprompter.data.RecordingSettings
import com.prernamittal.teleprompter.features.recording.BarButton
import com.prernamittal.teleprompter.features.recording.BarFill
import com.prernamittal.teleprompter.features.recording.PrompterState
import com.prernamittal.teleprompter.features.recording.ScriptOverlay
import com.prernamittal.teleprompter.features.recording.SpeedStepper
import com.prernamittal.teleprompter.script.ScriptWord

/**
 * The script box that floats over other apps. The strip on top moves the box and holds the text
 * size and Close; the bar under the script holds the start, play, speed and size controls.
 * It fills the window it is in; the service changes the place and size of that window.
 */
@Composable
internal fun FloatingBox(
    title: String,
    text: String,
    words: List<ScriptWord>,
    prompter: PrompterState,
    settings: RecordingSettings,
    onSpeedStep: (Int) -> Unit,
    onTextSizeStep: (Int) -> Unit,
    onMove: (dx: Float, dy: Float) -> Unit,
    onResize: (dx: Float, dy: Float) -> Unit,
    onPlaceSettled: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(BarFill)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .semantics { contentDescription = "Move the script box" }
                    .screenDrag(onMove, onPlaceSettled)
            ) {
                Spacer(Modifier.width(12.dp))
                Icon(AppIcons.Move, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextSizeButton("A−", "Smaller text") { onTextSizeStep(-2) }
            TextSizeButton("A+", "Larger text") { onTextSizeStep(2) }
            BarButton(AppIcons.X, "Close the floating script", onClose)
        }
        ScriptOverlay(
            text = text,
            words = words,
            prompter = prompter,
            settings = settings,
            voiceWord = { 0 },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = settings.overlayOpacity))
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(BarFill)
        ) {
            BarButton(AppIcons.ArrowUpToLine, "Back to the start of the script") { prompter.backToStart() }
            val playing = prompter.playing
            BarButton(
                if (playing) AppIcons.Pause else AppIcons.Play,
                if (playing) "Pause the script" else "Start the script"
            ) { prompter.playing = !playing }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                SpeedStepper(wordsPerMinute = settings.speedWpm, onChange = onSpeedStep)
            }
            DragHandle(AppIcons.MoveDiagonal2, "Change the size of the script box", onResize, onPlaceSettled)
        }
    }
}

@Composable
private fun TextSizeButton(label: String, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp, 40.dp)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = TextAndIconWhite)
    }
}

@Composable
private fun DragHandle(
    icon: ImageVector,
    description: String,
    onDrag: (Float, Float) -> Unit,
    onDone: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .semantics { contentDescription = description }
            .screenDrag(onDrag, onDone)
    ) {
        Icon(icon, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
    }
}

/**
 * Reports finger moves measured on the screen, not inside the view. The window moves under the
 * finger while it is dragged, so moves measured inside it would shake.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.screenDrag(onDrag: (Float, Float) -> Unit, onDone: () -> Unit): Modifier = composed {
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDone by rememberUpdatedState(onDone)
    val last = remember { FloatArray(2) }
    pointerInteropFilter { event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                last[0] = event.rawX
                last[1] = event.rawY
            }
            MotionEvent.ACTION_MOVE -> {
                currentOnDrag(event.rawX - last[0], event.rawY - last[1])
                last[0] = event.rawX
                last[1] = event.rawY
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> currentOnDone()
        }
        true
    }
}
