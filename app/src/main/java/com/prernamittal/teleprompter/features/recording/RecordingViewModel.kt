package com.prernamittal.teleprompter.features.recording

import com.prernamittal.teleprompter.BuildConfig
import java.io.File
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prernamittal.teleprompter.billing.RecordingLimits
import com.prernamittal.teleprompter.core.common.AppContainer
import com.prernamittal.teleprompter.core.navigation.Routes
import com.prernamittal.teleprompter.core.navigation.StopReason
import com.prernamittal.teleprompter.data.RecordingLibrary
import com.prernamittal.teleprompter.data.RecordingSettings
import com.prernamittal.teleprompter.data.ScriptRepository
import com.prernamittal.teleprompter.data.ScrollMode
import com.prernamittal.teleprompter.recording.CameraRecorder
import com.prernamittal.teleprompter.recording.FrameMath
import com.prernamittal.teleprompter.recording.FrameResolution
import com.prernamittal.teleprompter.recording.FrameSize
import com.prernamittal.teleprompter.recording.RecordingRequest
import com.prernamittal.teleprompter.recording.SharedMicrophone
import com.prernamittal.teleprompter.script.ScriptMatcher
import com.prernamittal.teleprompter.script.ScriptText
import com.prernamittal.teleprompter.script.ScriptWord
import com.prernamittal.teleprompter.speech.SpeechListener
import com.prernamittal.teleprompter.speech.SpeechPack
import com.prernamittal.teleprompter.speech.SpeechPacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/** What the recording screen is doing. */
sealed interface RecordingPhase {
    data object Idle : RecordingPhase
    data class Countdown(val secondsLeft: Int) : RecordingPhase
    data object Recording : RecordingPhase
    data object Paused : RecordingPhase
    /** Closing the file after stop. */
    data object Saving : RecordingPhase
}

/** What the camera in use can do, found when it is opened. */
data class CameraAbilities(val supports4k: Boolean = false, val supports60fps: Boolean = false)

/** State of "Follow my voice". */
enum class VoiceState { OFF, STARTING, LISTENING, FAILED }

data class FinishedRecording(val id: Long, val reason: StopReason)

class RecordingViewModel(
    private val container: AppContainer,
    private val scriptId: Long,
    context: Context
) : ViewModel() {
    private val appContext = context.applicationContext

    /** The settings in use. Null for a moment while the stored ones are read. */
    var settings by mutableStateOf<RecordingSettings?>(null)
        private set
    private var persistJob: Job? = null
    val isPro: StateFlow<Boolean> = container.proStatus.isPro

    var scriptLoaded by mutableStateOf(false)
        private set
    var scriptTitle by mutableStateOf("")
        private set
    var scriptText by mutableStateOf("")
        private set
    var words by mutableStateOf<List<ScriptWord>>(emptyList())
        private set

    val prompter = PrompterState()
    val microphone = SharedMicrophone(
        // Debug builds can play a sound file in place of the microphone, see SharedMicrophone
        testSound = if (BuildConfig.DEBUG) context.getExternalFilesDir(null)?.let { File(it, "test-speech.wav") } else null
    )
    val recorder = CameraRecorder(microphone)

    var phase by mutableStateOf<RecordingPhase>(RecordingPhase.Idle)
        private set
    var elapsedMs by mutableLongStateOf(0L)
        private set
    var abilities by mutableStateOf(CameraAbilities())
        private set

    /** A message to show in a dialog; null when there is none. */
    var problem by mutableStateOf<String?>(null)
    /** Set once a recording is stored; the screen then moves on to the review. */
    var finished by mutableStateOf<FinishedRecording?>(null)
        private set

    var voiceState by mutableStateOf(VoiceState.OFF)
        private set
    /** The last few words speech recognition understood, shown so the creator can see it is working. */
    var heardWords by mutableStateOf("")
        private set

    private val voiceWordIndex = AtomicInteger(0)
    private var matcher: ScriptMatcher? = null
    private var speech: SpeechListener? = null
    private var speechPackCode: String? = null

    private var countdownJob: Job? = null
    private var tickerJob: Job? = null
    private var stopping = false

    val isBusy: Boolean get() = phase != RecordingPhase.Idle
    val isRecordingOrPaused: Boolean get() = phase == RecordingPhase.Recording || phase == RecordingPhase.Paused

    init {
        recorder.onError = { message -> viewModelScope.launch { problem = message } }
        prompter.onMovedByHand = { word ->
            matcher?.jumpTo(word)
            voiceWordIndex.set(word)
        }
        viewModelScope.launch { settings = container.settings.recordingSettings.first() }
        viewModelScope.launch {
            val script = if (scriptId == Routes.NO_SCRIPT) null else container.scripts.get(scriptId)
            val text = script?.text.orEmpty()
            val split = withContext(Dispatchers.Default) { ScriptText.words(text) }
            scriptTitle = script?.let { ScriptRepository.displayTitle(it.title) }.orEmpty()
            scriptText = text
            words = split
            matcher = ScriptMatcher(split.map { it.text })
            scriptLoaded = true
        }
    }

    fun voiceWord(): Int = voiceWordIndex.get()

    /** Changes a setting. The screen follows at once; storing waits until a slider has come to rest. */
    fun update(change: (RecordingSettings) -> RecordingSettings) {
        val next = change(settings ?: return)
        settings = next
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(300)
            container.settings.update { next }
        }
    }

    fun onCameraAbilities(found: CameraAbilities) {
        abilities = found
    }

    // ---------------------------------------------------------------- what will be recorded

    /** The resolution recorded with: the chosen one, lowered when Pro or the camera does not allow it. */
    fun effectiveResolution(chosen: RecordingSettings, pro: Boolean): FrameResolution {
        val allowed = RecordingLimits.allowedResolution(pro, chosen.resolution)
        return if (allowed == FrameResolution.UHD_4K && !abilities.supports4k) FrameResolution.FHD_1080 else allowed
    }

    fun effectiveFrameRate(chosen: RecordingSettings, pro: Boolean): Int {
        val allowed = RecordingLimits.allowedFrameRate(pro, chosen.frameRate)
        return if (allowed > 30 && !abilities.supports60fps) 30 else allowed
    }

    fun outputSize(chosen: RecordingSettings, pro: Boolean): FrameSize =
        FrameMath.outputSize(effectiveResolution(chosen, pro), chosen.ratio)

    // ---------------------------------------------------------------- microphone and voice

    /** Opens the microphone. Call when the screen is visible and the permission is granted. */
    fun startMicrophone() {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { microphone.start() }
            if (!ok) problem = microphone.lastError ?: "The microphone is not available."
            refreshVoice()
        }
    }

    /** Closes the microphone, for example when the app goes to the background. */
    fun stopMicrophone() {
        closeSpeech()
        viewModelScope.launch(Dispatchers.IO) { microphone.stop() }
    }

    /** Starts or stops speech recognition to match the chosen mode and language. */
    fun refreshVoice() {
        val current = settings ?: return
        val pack = SpeechPacks.byCode(current.speechLanguage)
        val wanted = current.scrollMode == ScrollMode.VOICE &&
            pack != null && container.speechPacks.isInstalled(pack) && microphone.isRunning && words.isNotEmpty()
        if (!wanted) {
            closeSpeech()
            return
        }
        if (speech != null && speechPackCode == pack!!.code) return
        closeSpeech()
        openSpeech(pack!!)
    }

    private fun openSpeech(pack: SpeechPack) {
        val activeMatcher = matcher ?: return
        activeMatcher.jumpTo(prompter.wordPosition.toInt())
        voiceWordIndex.set(activeMatcher.position)
        voiceState = VoiceState.STARTING
        speechPackCode = pack.code
        val listener = SpeechListener(container.speechPacks.files(pack), microphone.sampleRate) { recent ->
            // Runs on the speech thread. Words said while the script is paused are ignored.
            heardWords = recent.takeLast(6).joinToString(" ")
            if (prompter.playing) voiceWordIndex.set(activeMatcher.onHeard(recent))
        }
        speech = listener
        microphone.addListener(listener)
        viewModelScope.launch {
            // The model takes a moment to load; show "listening" once it has, or the failure
            repeat(40) {
                delay(250)
                if (speech !== listener) return@launch
                if (listener.failure != null) {
                    voiceState = VoiceState.FAILED
                    problem = listener.failure
                    return@launch
                }
                if (listener.soundSeconds > 0) {
                    voiceState = VoiceState.LISTENING
                    return@launch
                }
            }
        }
    }

    private fun closeSpeech() {
        val listener = speech ?: return
        speech = null
        speechPackCode = null
        voiceState = VoiceState.OFF
        heardWords = ""
        microphone.removeListener(listener)
        viewModelScope.launch(Dispatchers.IO) { listener.close() }
    }

    // ---------------------------------------------------------------- recording

    /** The big button: starts the countdown, cancels it, or stops the recording. */
    fun onRecordButton() {
        when (phase) {
            RecordingPhase.Idle -> beginCountdown()
            is RecordingPhase.Countdown -> cancelCountdown()
            RecordingPhase.Recording, RecordingPhase.Paused -> stop(StopReason.USER)
            RecordingPhase.Saving -> Unit
        }
    }

    private fun beginCountdown() {
        val current = settings ?: return
        if (container.recordings.freeBytes() < RecordingLibrary.MIN_FREE_TO_START) {
            problem = "There is not enough free space to record. Free up some storage and try again."
            return
        }
        if (!microphone.isRunning) {
            problem = microphone.lastError ?: "The microphone is not available."
            return
        }
        countdownJob = viewModelScope.launch {
            for (left in current.countdownSeconds downTo 1) {
                phase = RecordingPhase.Countdown(left)
                delay(1000)
            }
            startRecording()
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        if (phase is RecordingPhase.Countdown) phase = RecordingPhase.Idle
    }

    private suspend fun startRecording() {
        val current = settings ?: return
        val pro = isPro.value
        val size = outputSize(current, pro)
        val request = RecordingRequest(
            file = container.recordings.newFile(),
            width = size.width,
            height = size.height,
            frameRate = effectiveFrameRate(current, pro),
            watermark = if (RecordingLimits.hasWatermark(pro)) Watermark.create(appContext) else null
        )
        val error = withContext(Dispatchers.IO) { recorder.start(request) }
        if (error != null) {
            phase = RecordingPhase.Idle
            problem = error
            return
        }
        elapsedMs = 0L
        phase = RecordingPhase.Recording
        if (current.scrollMode != ScrollMode.MANUAL) prompter.playing = true
        tickerJob = viewModelScope.launch {
            var checks = 0
            while (isActive) {
                delay(200)
                elapsedMs = recorder.elapsedMs()
                if (RecordingLimits.mustStop(isPro.value, elapsedMs)) {
                    stop(StopReason.FREE_LIMIT)
                    break
                }
                // Every five seconds: stop cleanly before the phone runs out of space
                if (++checks % 25 == 0 && container.recordings.freeBytes() < RecordingLibrary.MIN_FREE_TO_CONTINUE) {
                    stop(StopReason.LOW_STORAGE)
                    break
                }
            }
        }
    }

    fun togglePause() {
        when (phase) {
            RecordingPhase.Recording -> {
                recorder.pause()
                prompter.playing = false
                phase = RecordingPhase.Paused
            }
            RecordingPhase.Paused -> {
                recorder.resume()
                if (settings?.scrollMode != ScrollMode.MANUAL) prompter.playing = true
                phase = RecordingPhase.Recording
            }
            else -> Unit
        }
    }

    /** Stops the recording, keeps the file and adds it to the list. */
    fun stop(reason: StopReason) {
        if (!isRecordingOrPaused || stopping) return
        stopping = true
        tickerJob?.cancel()
        tickerJob = null
        prompter.playing = false
        phase = RecordingPhase.Saving
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { recorder.stop() }
            stopping = false
            phase = RecordingPhase.Idle
            if (result == null) {
                problem = "Nothing was recorded. Please try again."
                return@launch
            }
            val id = container.recordings.add(scriptId.takeIf { it != Routes.NO_SCRIPT }, result)
            finished = FinishedRecording(id, reason)
        }
    }

    /** The app is no longer on screen (home button, phone call, another app). */
    fun onLeftScreen() {
        cancelCountdown()
        if (isRecordingOrPaused) stop(StopReason.WENT_TO_BACKGROUND)
    }

    /** The camera stopped working while recording. */
    fun onCameraLost() {
        if (isRecordingOrPaused) stop(StopReason.CAMERA_ERROR)
    }

    fun onFinishedHandled() {
        finished = null
    }

    override fun onCleared() {
        countdownJob?.cancel()
        tickerJob?.cancel()
        val listener = speech
        speech = null
        val last = settings
        if (last != null && persistJob?.isActive == true) {
            container.appScope.launch { container.settings.update { last } }
        }
        // Outlives this ViewModel: closing the file and freeing the camera must not be cut short
        container.appScope.launch(Dispatchers.IO) {
            if (listener != null) {
                microphone.removeListener(listener)
                listener.close()
            }
            // Leaving in the middle of a recording still keeps the video
            if (recorder.isRecording) {
                recorder.stop()?.let { container.recordings.add(scriptId.takeIf { id -> id != Routes.NO_SCRIPT }, it) }
            }
            recorder.release()
            microphone.stop()
        }
    }
}
