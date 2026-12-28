package com.prernamittal.teleprompter.core.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.prernamittal.teleprompter.core.theme.AppIcons
import com.prernamittal.teleprompter.core.theme.TextFaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val THUMBNAIL_PX = 320

// Reading a frame is slow, so keep the ones already shown while the list scrolls
private val cache = LruCache<String, Bitmap>(40)

/** A frame of the video, or a film icon when the video cannot be read. */
@Composable
fun VideoThumbnail(videoUri: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val frame by produceState(initialValue = cache.get(videoUri), videoUri) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { readFrame(context, videoUri) }
                ?.also { cache.put(videoUri, it) }
        }
    }

    val bitmap = frame
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize()
        )
    } else {
        Icon(
            imageVector = AppIcons.Film,
            contentDescription = null,
            tint = TextFaint,
            modifier = modifier.size(24.dp)
        )
    }
}

private fun readFrame(context: Context, videoUri: String): Bitmap? {
    if (videoUri.isBlank()) return null
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, Uri.parse(videoUri))
        // Half a second in, because many videos open on a dark frame
        val timeUs = 500_000L
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMBNAIL_PX, THUMBNAIL_PX
            )
        } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                Bitmap.createScaledBitmap(it, THUMBNAIL_PX, THUMBNAIL_PX * it.height / it.width, true)
            }
        }
    } catch (e: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}
