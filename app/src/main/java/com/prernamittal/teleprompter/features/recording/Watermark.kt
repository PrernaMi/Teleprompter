package com.prernamittal.teleprompter.features.recording

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.prernamittal.teleprompter.R

/** The small "Teleprompter" mark the free version draws into a corner of the video. */
object Watermark {
    fun create(context: Context): Bitmap {
        val width = 480
        val height = 112
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val typeface = runCatching { ResourcesCompat.getFont(context, R.font.ui_poppins_semibold) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 62f
            textAlign = Paint.Align.RIGHT
            color = 0xD9FFFFFF.toInt()
            // A soft dark edge keeps it readable on a bright background
            setShadowLayer(6f, 0f, 2f, 0x99000000.toInt())
        }
        Canvas(bitmap).drawText(context.getString(R.string.app_name), width - 10f, 78f, paint)
        return bitmap
    }
}
