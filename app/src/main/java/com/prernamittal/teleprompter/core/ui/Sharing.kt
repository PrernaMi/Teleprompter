package com.prernamittal.teleprompter.core.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Opens the system share sheet for a video. */
fun shareVideo(context: Context, video: Uri) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, video)
        clipData = ClipData.newRawUri("video", video)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(send, "Share video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(context, "No app can share this video", Toast.LENGTH_SHORT).show()
    }
}

/** Opens a web page in the browser. */
fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
    }
}

private fun storeLink(context: Context) = "https://play.google.com/store/apps/details?id=${context.packageName}"

/** Opens the system share sheet with a link to the app's store page. */
fun shareApp(context: Context) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "I read my script while I record with Teleprompter: ${storeLink(context)}")
    }
    try {
        context.startActivity(Intent.createChooser(send, "Share the app").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(context, "No app can share this", Toast.LENGTH_SHORT).show()
    }
}

/** Opens the app's page in the store app, or in the browser when there is no store app. */
fun openStorePage(context: Context) {
    val inStore = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(inStore)
    } catch (e: Exception) {
        openLink(context, storeLink(context))
    }
}
