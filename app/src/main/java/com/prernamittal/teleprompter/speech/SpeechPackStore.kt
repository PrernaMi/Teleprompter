package com.prernamittal.teleprompter.speech

import android.util.Log
import java.io.FileOutputStream
import kotlinx.coroutines.delay
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A language pack download as it runs. */
sealed interface PackDownload {
    data object Connecting : PackDownload
    data class Downloading(
        val bytesDone: Long,
        val bytesTotal: Long,
        val bytesPerSecond: Long
    ) : PackDownload {
        val progress: Float get() = if (bytesTotal > 0) (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f) else 0f
    }
    data object Completed : PackDownload
    data class Failed(val message: String) : PackDownload
}

/**
 * Speech models on this phone: which are downloaded, downloading one, deleting one. Models are
 * never part of the app itself; this is the only place the app uses the internet.
 */
class SpeechPackStore(context: Context) {
    private val root = File(context.applicationContext.filesDir, "speech")
    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val _installed = MutableStateFlow(findInstalled())
    /** Codes of the packs that are completely downloaded. */
    val installed: StateFlow<Set<String>> = _installed

    private fun folder(pack: SpeechPack) = File(root, pack.code)
    private fun marker(pack: SpeechPack) = File(folder(pack), COMPLETE_MARKER)

    fun isInstalled(pack: SpeechPack): Boolean = marker(pack).isFile && files(pack).allPresent

    fun files(pack: SpeechPack): SpeechModelFiles {
        val folder = folder(pack)
        return SpeechModelFiles(
            encoder = File(folder, SpeechPack.ENCODER),
            decoder = File(folder, SpeechPack.DECODER),
            joiner = File(folder, SpeechPack.JOINER),
            tokens = File(folder, SpeechPack.TOKENS)
        )
    }

    /** Space the pack takes on this phone. */
    fun bytesOnDisk(pack: SpeechPack): Long = folder(pack).listFiles()?.sumOf { it.length() } ?: 0L

    suspend fun delete(pack: SpeechPack) = withContext(Dispatchers.IO) {
        folder(pack).deleteRecursively()
        _installed.value = findInstalled()
    }

    /**
     * Downloads a pack. Collect the flow to run it; cancelling the collector cancels the download
     * and removes the unfinished files.
     */
    fun download(pack: SpeechPack): Flow<PackDownload> = flow {
        emit(PackDownload.Connecting)
        val folder = folder(pack).apply { mkdirs() }
        marker(pack).delete()
        var finished = false
        try {
            var done = 0L
            var windowStart = System.nanoTime()
            var windowBytes = 0L
            var speed = 0L
            var lastEmit = 0L
            for ((name, url) in pack.downloads) {
                val target = File(folder, name)
                val part = File(folder, "$name.part")
                part.delete()
                var attempt = 0
                while (true) {
                    // A dropped connection is tried again, continuing where the file stopped
                    val have = part.length()
                    try {
                        val request = Request.Builder().url(url)
                        if (have > 0) request.header("Range", "bytes=$have-")
                        http.newCall(request.build()).execute().use { response ->
                            if (!response.isSuccessful) throw IOException("Server answered ${response.code}")
                            val body = response.body ?: throw IOException("Empty answer")
                            val resumed = have > 0 && response.code == 206
                            if (!resumed && have > 0) done -= have
                            body.byteStream().use { input ->
                                FileOutputStream(part, resumed).use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        currentCoroutineContext().ensureActive()
                                        val read = input.read(buffer)
                                        if (read < 0) break
                                        output.write(buffer, 0, read)
                                        done += read
                                        windowBytes += read
                                        val now = System.nanoTime()
                                        if (now - windowStart >= 1_000_000_000L) {
                                            speed = windowBytes * 1_000_000_000L / (now - windowStart)
                                            windowStart = now
                                            windowBytes = 0
                                        }
                                        if (now - lastEmit >= 120_000_000L) {
                                            lastEmit = now
                                            emit(PackDownload.Downloading(done, maxOf(pack.bytes, done), speed))
                                        }
                                    }
                                }
                            }
                        }
                        break
                    } catch (e: IOException) {
                        attempt++
                        Log.e(TAG, "Download of $name stopped (try $attempt): $e")
                        if (attempt >= MAX_TRIES) throw e
                        delay(1_000L * attempt)
                    }
                }
                if (part.length() == 0L) throw IOException("Empty file")
                target.delete()
                if (!part.renameTo(target)) throw IOException("Could not store the file")
            }
            marker(pack).writeText("ok")
            finished = true
            _installed.value = findInstalled()
            emit(PackDownload.Completed)
        } catch (e: IOException) {
            Log.e(TAG, "Download of ${pack.code} failed", e)
            emit(PackDownload.Failed(failureText(e)))
        } finally {
            // Also runs when the download is cancelled
            if (!finished) {
                folder.deleteRecursively()
                _installed.value = findInstalled()
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun failureText(e: IOException): String = when (e) {
        is java.net.UnknownHostException, is java.net.ConnectException ->
            "No internet connection. Connect and try again."
        is java.net.SocketTimeoutException -> "The connection is too slow. Try again on Wi-Fi."
        else -> if (root.usableSpace < 50L * 1024 * 1024) {
            "Not enough free space on this phone."
        } else {
            "The download stopped. Try again."
        }
    }

    private fun findInstalled(): Set<String> = SpeechPacks.all.filter { isInstalled(it) }.map { it.code }.toSet()

    private companion object {
        const val COMPLETE_MARKER = ".complete"
        const val TAG = "SpeechPackStore"
        const val MAX_TRIES = 4
    }
}
