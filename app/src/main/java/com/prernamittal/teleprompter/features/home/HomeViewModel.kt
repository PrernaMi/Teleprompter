package com.prernamittal.teleprompter.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prernamittal.teleprompter.core.common.AppContainer
import com.prernamittal.teleprompter.data.RecordingEntity
import com.prernamittal.teleprompter.data.ScriptRepository
import com.prernamittal.teleprompter.script.ScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One script as the list shows it. */
data class ScriptRow(
    val id: Long,
    val title: String,
    val firstLine: String,
    val wordCount: Int,
    val readTimeMs: Long,
    val updatedAt: Long
)

/** One recording as the list shows it. */
data class RecordingRow(
    val recording: RecordingEntity,
    val title: String,
    val inGallery: Boolean
)

data class HomeState(
    val loaded: Boolean = false,
    val scripts: List<ScriptRow> = emptyList(),
    val recordings: List<RecordingRow> = emptyList(),
    val isPro: Boolean = false
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val speed = container.settings.recordingSettings.map { it.speedWpm }.distinctUntilChanged()

    private val scriptRows = combine(container.scripts.observeAll(), speed) { scripts, wpm ->
        scripts.map { script ->
            val words = ScriptText.wordCount(script.text)
            ScriptRow(
                id = script.id,
                title = ScriptRepository.displayTitle(script.title),
                firstLine = ScriptText.firstLine(script.text).take(160),
                wordCount = words,
                readTimeMs = ScriptText.readTimeMs(words, wpm),
                updatedAt = script.updatedAt
            )
        }
    }.flowOn(Dispatchers.Default)

    private val recordingRows = combine(container.recordings.observeAll(), container.scripts.observeAll()) { recordings, scripts ->
        val titles = scripts.associate { it.id to ScriptRepository.displayTitle(it.title) }
        recordings.map { recording ->
            RecordingRow(
                recording = recording,
                title = recording.scriptId?.let { titles[it] } ?: "Recording",
                inGallery = container.recordings.isInGallery(recording)
            )
        }
    }.flowOn(Dispatchers.Default)

    val state: StateFlow<HomeState> =
        combine(scriptRows, recordingRows, container.proStatus.isPro) { scripts, recordings, pro ->
            HomeState(loaded = true, scripts = scripts, recordings = recordings, isPro = pro)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun createScript(onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(container.scripts.create()) }
    }

    fun renameScript(id: Long, title: String) {
        viewModelScope.launch { container.scripts.rename(id, title) }
    }

    fun duplicateScript(id: Long) {
        viewModelScope.launch { container.scripts.duplicate(id) }
    }

    fun deleteScript(id: Long) {
        viewModelScope.launch { container.scripts.delete(id) }
    }

    fun deleteRecording(id: Long) {
        viewModelScope.launch { container.recordings.delete(id) }
    }
}
