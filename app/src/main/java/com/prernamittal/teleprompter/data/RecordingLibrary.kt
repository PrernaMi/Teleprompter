package com.prernamittal.teleprompter.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.net.toFile
import androidx.core.net.toUri
import com.prernamittal.teleprompter.recording.RecordingResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The creator's recordings: where new ones are written, the list of finished ones, and saving one
 * to the phone's gallery (Movies/Teleprompter).
 */
class RecordingLibrary(context: Context, private val dao: RecordingDao) {
    private val context = context.applicationContext
    private val folder: File get() = File(context.filesDir, "recordings").apply { mkdirs() }

    fun observeAll(): Flow<List<RecordingEntity>> = dao.observeAll()

    suspend fun get(id: Long): RecordingEntity? = dao.get(id)

    /** A new, not yet existing file for the next recording. */
    fun newFile(): File = File(folder, "Teleprompter_${fileStamp()}.mp4")

    /** Bytes free where recordings are written. */
    fun freeBytes(): Long = try {
        StatFs(folder.absolutePath).availableBytes
    } catch (e: Exception) {
        Long.MAX_VALUE
    }

    /** Adds a finished recording to the list and returns its id. */
    suspend fun add(scriptId: Long?, result: RecordingResult): Long = dao.insert(
        RecordingEntity(
            scriptId = scriptId,
            fileUri = result.file.toUri().toString(),
            durationMs = result.durationMs,
            width = result.width,
            height = result.height,
            createdAt = System.currentTimeMillis()
        )
    )

    fun isInGallery(recording: RecordingEntity): Boolean = recording.fileUri.startsWith("content://")

    /** An address other apps can read, for the share sheet and for players. */
    fun shareUri(recording: RecordingEntity): Uri {
        val uri = Uri.parse(recording.fileUri)
        return if (uri.scheme == "file") {
            FileProvider.getUriForFile(context, "${context.packageName}.files", uri.toFile())
        } else {
            uri
        }
    }

    /** True when the video can still be opened. A gallery video may have been deleted in another app. */
    suspend fun exists(recording: RecordingEntity): Boolean = withContext(Dispatchers.IO) {
        val uri = Uri.parse(recording.fileUri)
        if (uri.scheme == "file") return@withContext uri.toFile().isFile
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize > 0 } ?: false
        } catch (e: Exception) {
            false
        }
    }

    suspend fun fileBytes(recording: RecordingEntity): Long = withContext(Dispatchers.IO) {
        val uri = Uri.parse(recording.fileUri)
        try {
            if (uri.scheme == "file") uri.toFile().length()
            else context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    /**
     * Moves the video into Movies/Teleprompter so it shows in the gallery. Returns the updated
     * recording, or null when it could not be saved. On Android 9 and older the caller must hold
     * the storage permission.
     */
    suspend fun saveToGallery(id: Long): RecordingEntity? = withContext(Dispatchers.IO) {
        val recording = dao.get(id) ?: return@withContext null
        if (isInGallery(recording)) return@withContext recording
        val source = Uri.parse(recording.fileUri).toFile()
        if (!source.isFile) return@withContext null

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, source.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
            put(MediaStore.Video.Media.DATE_TAKEN, recording.createdAt)
        }
        val saved: Uri? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$GALLERY_FOLDER")
                values.put(MediaStore.Video.Media.IS_PENDING, 1)
                val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val target = resolver.insert(collection, values) ?: return@withContext null
                try {
                    resolver.openOutputStream(target)?.use { out -> source.inputStream().use { it.copyTo(out, 1 shl 16) } }
                        ?: error("No output stream")
                    resolver.update(target, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                    target
                } catch (e: Exception) {
                    resolver.delete(target, null, null)
                    null
                }
            } else {
                @Suppress("DEPRECATION")
                val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                val target = File(File(movies, GALLERY_FOLDER).apply { mkdirs() }, source.name)
                source.copyTo(target, overwrite = true)
                @Suppress("DEPRECATION")
                values.put(MediaStore.Video.Media.DATA, target.absolutePath)
                resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            }
        } catch (e: Exception) {
            null
        }
        if (saved == null) return@withContext null
        dao.updateFileUri(id, saved.toString())
        source.delete()
        recording.copy(fileUri = saved.toString())
    }

    /** Removes the recording from the list and deletes its video. */
    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        val recording = dao.get(id) ?: return@withContext
        val uri = Uri.parse(recording.fileUri)
        runCatching {
            if (uri.scheme == "file") uri.toFile().delete() else context.contentResolver.delete(uri, null, null)
        }
        dao.delete(id)
        Unit
    }

    companion object {
        const val GALLERY_FOLDER = "Teleprompter"

        /** Recording does not start below this much free space. */
        const val MIN_FREE_TO_START = 300L * 1024 * 1024

        /** A running recording is stopped when free space drops below this. */
        const val MIN_FREE_TO_CONTINUE = 80L * 1024 * 1024

        private fun fileStamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    }
}
