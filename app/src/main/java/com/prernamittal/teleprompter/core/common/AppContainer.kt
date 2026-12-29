package com.prernamittal.teleprompter.core.common

import android.content.Context
import com.prernamittal.teleprompter.data.AppDatabase
import com.prernamittal.teleprompter.data.RecordingLibrary
import com.prernamittal.teleprompter.data.ScriptRepository
import com.prernamittal.teleprompter.data.SettingsStore
import com.prernamittal.teleprompter.speech.PackDownloader
import com.prernamittal.teleprompter.speech.SpeechPackStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The app's shared objects, made once. Screens get what they need from here. */
interface AppContainer {
    val scripts: ScriptRepository
    val recordings: RecordingLibrary
    val settings: SettingsStore
    val speechPacks: SpeechPackStore
    val packDownloader: PackDownloader
    /** Lives as long as the app, for work that must outlast a screen (saving a script, a download). */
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
}
