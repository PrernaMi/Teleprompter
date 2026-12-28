package com.prernamittal.teleprompter.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prernamittal.teleprompter.recording.FrameRatio
import com.prernamittal.teleprompter.recording.FrameResolution
import com.prernamittal.teleprompter.script.ScriptText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** How the script moves. */
enum class ScrollMode(val label: String) {
    FIXED("Fixed speed"),
    VOICE("Follow my voice"),
    MANUAL("Manual")
}

/** Calm text colours that stay readable over a camera picture. */
enum class ScriptColor(val label: String, val argb: Long) {
    WHITE("White", 0xFFFFFFFF),
    YELLOW("Yellow", 0xFFFFE27A),
    SKY("Sky", 0xFF9FD3FF),
    MINT("Mint", 0xFFA8E6C1),
    PEACH("Peach", 0xFFFFC9A8)
}

/** Everything the recording screen remembers between visits. */
data class RecordingSettings(
    val frontCamera: Boolean = true,
    val speedWpm: Int = ScriptText.DEFAULT_WPM,
    val textSizeSp: Int = 32,
    /** Line height as a multiple of the text size. */
    val lineSpacing: Float = 1.35f,
    val textColor: ScriptColor = ScriptColor.WHITE,
    /** Darkness of the panel behind the script, 0 (clear) to 1 (black). */
    val overlayOpacity: Float = 0.45f,
    /** Height of the script box, as a part of the room it can move in. */
    val overlayHeight: Float = 0.42f,
    /** Width of the script box, as a part of the room it can move in. */
    val overlayWidth: Float = 0.94f,
    /** Where the box sits: 0 is fully left, 1 fully right. */
    val overlayX: Float = 0.5f,
    /** Where the box sits: 0 is at the top, next to the lens, 1 at the bottom. */
    val overlayY: Float = 0f,
    /** Empty space left and right of the script, as a part of the screen width. */
    val sideMargin: Float = 0.06f,
    val mirrorText: Boolean = false,
    val scrollMode: ScrollMode = ScrollMode.FIXED,
    val resolution: FrameResolution = FrameResolution.FHD_1080,
    val frameRate: Int = 30,
    val ratio: FrameRatio = FrameRatio.PORTRAIT_9_16,
    val countdownSeconds: Int = 3,
    /** Code of the language used for "Follow my voice", or null before one was chosen. */
    val speechLanguage: String? = null
) {
    companion object {
        val TEXT_SIZES = 18..72
        val LINE_SPACINGS = 1.0f..2.0f
        val OVERLAY_HEIGHTS = 0.15f..1.0f
        val OVERLAY_WIDTHS = 0.4f..1.0f
        val SIDE_MARGINS = 0.0f..0.25f
        val COUNTDOWNS = listOf(0, 3, 5, 10)
        val FRAME_RATES = listOf(30, 60)
    }
}

/** Text size and place of the script box that floats over other apps. Places are parts of the screen. */
data class FloatingSettings(
    val textSizeSp: Int = 22,
    val width: Float = 0.92f,
    val height: Float = 0.3f,
    /** 0 is fully left, 1 fully right. */
    val x: Float = 0.5f,
    /** 0 is at the top of the screen, 1 at the bottom. */
    val y: Float = 0.08f
) {
    companion object {
        val TEXT_SIZES = 12..48
    }
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** User settings and the last-used recording settings, kept in DataStore. */
class SettingsStore(context: Context) {
    private val store = context.applicationContext.settingsDataStore

    val recordingSettings: Flow<RecordingSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toRecordingSettings() }

    /** Pro bought on this phone, as last confirmed by Google Play. Lets Pro work without internet. */
    val knownPro: Flow<Boolean> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[KNOWN_PRO] ?: false }

    /** Debug builds only: pretend Pro is bought. */
    val debugPro: Flow<Boolean> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[DEBUG_PRO] ?: false }

    suspend fun update(change: (RecordingSettings) -> RecordingSettings) {
        store.edit { prefs ->
            val next = change(prefs.toRecordingSettings())
            prefs[FRONT_CAMERA] = next.frontCamera
            prefs[SPEED_WPM] = next.speedWpm.coerceIn(ScriptText.MIN_WPM, ScriptText.MAX_WPM)
            prefs[TEXT_SIZE] = next.textSizeSp.coerceIn(RecordingSettings.TEXT_SIZES)
            prefs[LINE_SPACING] = next.lineSpacing.coerceIn(RecordingSettings.LINE_SPACINGS)
            prefs[TEXT_COLOR] = next.textColor.name
            prefs[OVERLAY_OPACITY] = next.overlayOpacity.coerceIn(0f, 1f)
            prefs[OVERLAY_HEIGHT] = next.overlayHeight.coerceIn(RecordingSettings.OVERLAY_HEIGHTS)
            prefs[OVERLAY_WIDTH] = next.overlayWidth.coerceIn(RecordingSettings.OVERLAY_WIDTHS)
            prefs[OVERLAY_X] = next.overlayX.coerceIn(0f, 1f)
            prefs[OVERLAY_Y] = next.overlayY.coerceIn(0f, 1f)
            prefs[SIDE_MARGIN] = next.sideMargin.coerceIn(RecordingSettings.SIDE_MARGINS)
            prefs[MIRROR_TEXT] = next.mirrorText
            prefs[SCROLL_MODE] = next.scrollMode.name
            prefs[RESOLUTION] = next.resolution.name
            prefs[FRAME_RATE] = next.frameRate
            prefs[RATIO] = next.ratio.name
            prefs[COUNTDOWN] = next.countdownSeconds
            val language = next.speechLanguage
            if (language == null) prefs.remove(SPEECH_LANGUAGE) else prefs[SPEECH_LANGUAGE] = language
        }
    }

    /** True once the creator has closed the short "how the script box works" note. */
    val scriptHintsSeen: Flow<Boolean> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[SCRIPT_HINTS_SEEN] ?: false }

    suspend fun setScriptHintsSeen() {
        store.edit { it[SCRIPT_HINTS_SEEN] = true }
    }

    val floatingSettings: Flow<FloatingSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            val defaults = FloatingSettings()
            FloatingSettings(
                textSizeSp = prefs[FLOAT_TEXT_SIZE] ?: defaults.textSizeSp,
                width = prefs[FLOAT_WIDTH] ?: defaults.width,
                height = prefs[FLOAT_HEIGHT] ?: defaults.height,
                x = prefs[FLOAT_X] ?: defaults.x,
                y = prefs[FLOAT_Y] ?: defaults.y
            )
        }

    suspend fun setFloatingSettings(value: FloatingSettings) {
        store.edit { prefs ->
            prefs[FLOAT_TEXT_SIZE] = value.textSizeSp.coerceIn(FloatingSettings.TEXT_SIZES)
            prefs[FLOAT_WIDTH] = value.width.coerceIn(0.1f, 1f)
            prefs[FLOAT_HEIGHT] = value.height.coerceIn(0.05f, 1f)
            prefs[FLOAT_X] = value.x.coerceIn(0f, 1f)
            prefs[FLOAT_Y] = value.y.coerceIn(0f, 1f)
        }
    }

    suspend fun setKnownPro(value: Boolean) {
        store.edit { it[KNOWN_PRO] = value }
    }

    suspend fun setDebugPro(value: Boolean) {
        store.edit { it[DEBUG_PRO] = value }
    }

    private fun Preferences.toRecordingSettings(): RecordingSettings {
        val defaults = RecordingSettings()
        return RecordingSettings(
            frontCamera = this[FRONT_CAMERA] ?: defaults.frontCamera,
            speedWpm = this[SPEED_WPM] ?: defaults.speedWpm,
            textSizeSp = this[TEXT_SIZE] ?: defaults.textSizeSp,
            lineSpacing = this[LINE_SPACING] ?: defaults.lineSpacing,
            textColor = enumOr(this[TEXT_COLOR], defaults.textColor),
            overlayOpacity = this[OVERLAY_OPACITY] ?: defaults.overlayOpacity,
            overlayHeight = this[OVERLAY_HEIGHT] ?: defaults.overlayHeight,
            overlayWidth = this[OVERLAY_WIDTH] ?: defaults.overlayWidth,
            overlayX = this[OVERLAY_X] ?: defaults.overlayX,
            overlayY = this[OVERLAY_Y] ?: defaults.overlayY,
            sideMargin = this[SIDE_MARGIN] ?: defaults.sideMargin,
            mirrorText = this[MIRROR_TEXT] ?: defaults.mirrorText,
            scrollMode = enumOr(this[SCROLL_MODE], defaults.scrollMode),
            resolution = enumOr(this[RESOLUTION], defaults.resolution),
            frameRate = this[FRAME_RATE] ?: defaults.frameRate,
            ratio = enumOr(this[RATIO], defaults.ratio),
            countdownSeconds = this[COUNTDOWN] ?: defaults.countdownSeconds,
            speechLanguage = this[SPEECH_LANGUAGE]
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        val FRONT_CAMERA = booleanPreferencesKey("front_camera")
        val SPEED_WPM = intPreferencesKey("speed_wpm")
        val TEXT_SIZE = intPreferencesKey("text_size_sp")
        val LINE_SPACING = floatPreferencesKey("line_spacing")
        val TEXT_COLOR = stringPreferencesKey("text_color")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_HEIGHT = floatPreferencesKey("overlay_height")
        val SIDE_MARGIN = floatPreferencesKey("side_margin")
        val OVERLAY_WIDTH = floatPreferencesKey("overlay_width")
        val OVERLAY_X = floatPreferencesKey("overlay_x")
        val OVERLAY_Y = floatPreferencesKey("overlay_y")
        val SCRIPT_HINTS_SEEN = booleanPreferencesKey("script_hints_seen")
        val MIRROR_TEXT = booleanPreferencesKey("mirror_text")
        val SCROLL_MODE = stringPreferencesKey("scroll_mode")
        val RESOLUTION = stringPreferencesKey("resolution")
        val FRAME_RATE = intPreferencesKey("frame_rate")
        val RATIO = stringPreferencesKey("ratio")
        val COUNTDOWN = intPreferencesKey("countdown_seconds")
        val SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
        val FLOAT_TEXT_SIZE = intPreferencesKey("float_text_size_sp")
        val FLOAT_WIDTH = floatPreferencesKey("float_width")
        val FLOAT_HEIGHT = floatPreferencesKey("float_height")
        val FLOAT_X = floatPreferencesKey("float_x")
        val FLOAT_Y = floatPreferencesKey("float_y")
        val KNOWN_PRO = booleanPreferencesKey("known_pro")
        val DEBUG_PRO = booleanPreferencesKey("debug_pro")
    }
}
