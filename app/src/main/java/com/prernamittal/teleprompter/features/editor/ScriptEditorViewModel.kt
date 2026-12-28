package com.prernamittal.teleprompter.features.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prernamittal.teleprompter.core.common.AppContainer
import com.prernamittal.teleprompter.script.ScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Holds the script being edited and saves it shortly after every change. */
class ScriptEditorViewModel(private val container: AppContainer, private val scriptId: Long) : ViewModel() {

    var loaded by mutableStateOf(false)
        private set
    var missing by mutableStateOf(false)
        private set
    var title by mutableStateOf("")
        private set
    var text by mutableStateOf(TextFieldValue(""))
        private set
    var wordCount by mutableStateOf(0)
        private set
    /** True while there are changes that are not written yet. */
    var unsaved by mutableStateOf(false)
        private set

    val speedWpm: StateFlow<Int> = container.settings.recordingSettings
        .map { it.speedWpm }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ScriptText.DEFAULT_WPM)

    private var saveJob: Job? = null
    private var countJob: Job? = null
    private var savedTitle = ""
    private var savedText = ""

    init {
        viewModelScope.launch {
            val script = container.scripts.get(scriptId)
            if (script == null) {
                missing = true
            } else {
                title = script.title
                text = TextFieldValue(script.text, TextRange(script.text.length))
                savedTitle = script.title
                savedText = script.text
                recount()
            }
            loaded = true
        }
    }

    fun onTitleChange(value: String) {
        title = value.take(80)
        scheduleSave()
    }

    fun onTextChange(value: TextFieldValue) {
        val changed = value.text != text.text
        text = value
        if (changed) {
            scheduleSave()
            recount()
        }
    }

    /** Puts [pasted] where the cursor is, replacing the selection. */
    fun insertAtCursor(pasted: String) {
        if (pasted.isEmpty()) return
        val current = text
        val start = current.selection.min.coerceIn(0, current.text.length)
        val end = current.selection.max.coerceIn(0, current.text.length)
        val joined = current.text.substring(0, start) + pasted + current.text.substring(end)
        onTextChange(TextFieldValue(joined.take(MAX_CHARACTERS), TextRange((start + pasted.length).coerceAtMost(MAX_CHARACTERS))))
    }

    fun replaceText(value: String) {
        val limited = value.take(MAX_CHARACTERS)
        onTextChange(TextFieldValue(limited, TextRange(limited.length)))
    }

    private fun recount() {
        countJob?.cancel()
        val snapshot = text.text
        countJob = viewModelScope.launch {
            // Counting a very long script on every key press would make typing stutter
            if (snapshot.length > 20_000) delay(250)
            wordCount = withContext(Dispatchers.Default) { ScriptText.wordCount(snapshot) }
        }
    }

    private fun scheduleSave() {
        unsaved = true
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            saveNow()
        }
    }

    private suspend fun saveNow() {
        val newTitle = title
        val newText = text.text
        if (newTitle != savedTitle || newText != savedText) {
            container.scripts.save(scriptId, newTitle, newText)
            savedTitle = newTitle
            savedText = newText
        }
        if (title == savedTitle && text.text == savedText) unsaved = false
    }

    /** Writes pending changes right away, for example before recording starts. */
    suspend fun flush() {
        saveJob?.cancel()
        saveNow()
    }

    /**
     * Called when the editor closes. Uses the app-wide scope, because this ViewModel's own scope is
     * already cancelled then. A script that was never given a title or text is removed again.
     */
    override fun onCleared() {
        if (!loaded || missing) return
        val newTitle = title
        val newText = text.text
        val changed = newTitle != savedTitle || newText != savedText
        container.appScope.launch {
            if (newTitle.isBlank() && newText.isBlank()) {
                container.scripts.delete(scriptId)
            } else if (changed) {
                container.scripts.save(scriptId, newTitle, newText)
            }
        }
    }

    companion object {
        private const val SAVE_DELAY_MS = 600L

        /** About 80,000 words: far more than anyone reads in one take, and still safe to store. */
        const val MAX_CHARACTERS = 500_000
    }
}
