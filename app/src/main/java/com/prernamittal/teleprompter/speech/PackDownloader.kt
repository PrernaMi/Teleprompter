package com.prernamittal.teleprompter.speech

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The language pack being downloaded right now and how far it is. */
data class ActiveDownload(val pack: SpeechPack, val state: PackDownload)

/**
 * Runs one language pack download at a time. It lives as long as the app, so a download keeps
 * going when the creator moves to another screen, and every screen shows the same progress.
 */
class PackDownloader(private val store: SpeechPackStore, private val scope: CoroutineScope) {
    private val _active = MutableStateFlow<ActiveDownload?>(null)
    val active: StateFlow<ActiveDownload?> = _active
    private var job: Job? = null

    fun start(pack: SpeechPack) {
        if (job?.isActive == true) return
        _active.value = ActiveDownload(pack, PackDownload.Connecting)
        job = scope.launch {
            store.download(pack).collect { state -> _active.value = ActiveDownload(pack, state) }
        }
    }

    /** Stops a running download and removes what was downloaded so far. */
    fun cancel() {
        job?.cancel()
        job = null
        _active.value = null
    }

    /** Closes the result (done or failed) once the creator has seen it. */
    fun dismiss() {
        if (job?.isActive != true) _active.value = null
    }
}
