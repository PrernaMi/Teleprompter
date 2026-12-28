package com.prernamittal.teleprompter.core.common

import android.content.Context
import com.prernamittal.teleprompter.BuildConfig
import com.prernamittal.teleprompter.billing.EVERYTHING_FREE
import com.prernamittal.teleprompter.billing.FreeProStatus
import com.prernamittal.teleprompter.billing.PlayProStatus
import com.prernamittal.teleprompter.billing.ProStatus
import com.prernamittal.teleprompter.data.AppDatabase
import com.prernamittal.teleprompter.data.RecordingLibrary
import com.prernamittal.teleprompter.data.ScriptRepository
import com.prernamittal.teleprompter.data.SettingsStore
import com.prernamittal.teleprompter.speech.PackDownloader
import com.prernamittal.teleprompter.speech.SpeechPackStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** The app's shared objects, made once. Screens get what they need from here. */
interface AppContainer {
    val scripts: ScriptRepository
    val recordings: RecordingLibrary
    val settings: SettingsStore
    val speechPacks: SpeechPackStore
    val packDownloader: PackDownloader
    val proStatus: ProStatus
    /** Lives as long as the app, for work that must outlast a screen (saving a script, a purchase). */
    val appScope: CoroutineScope
}

class DefaultAppContainer(private val context: Context) : AppContainer {
    override val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val database: AppDatabase by lazy { AppDatabase.create(context) }

    override val scripts: ScriptRepository by lazy { ScriptRepository(database.scriptDao()) }

    override val recordings: RecordingLibrary by lazy { RecordingLibrary(context, database.recordingDao()) }

    override val settings: SettingsStore by lazy { SettingsStore(context) }

    override val speechPacks: SpeechPackStore by lazy { SpeechPackStore(context) }

    override val packDownloader: PackDownloader by lazy { PackDownloader(speechPacks, appScope) }

    override val proStatus: ProStatus by lazy {
        if (EVERYTHING_FREE) return@lazy FreeProStatus()
        // The "pretend Pro" switch exists in debug builds only; a release build ignores the stored value
        val debugOverride: StateFlow<Boolean> = if (BuildConfig.DEBUG) {
            settings.debugPro.stateIn(appScope, SharingStarted.Eagerly, false)
        } else {
            MutableStateFlow(false)
        }
        PlayProStatus(context, settings, appScope, debugOverride)
    }
}
