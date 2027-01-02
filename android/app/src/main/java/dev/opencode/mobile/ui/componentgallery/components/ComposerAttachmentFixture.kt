package dev.opencode.mobile.ui.componentgallery.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import dev.opencode.mobile.ui.components.OpenCodeAttachmentPresentation
import dev.opencode.mobile.ui.components.OpenCodeAttachmentUploadState
import dev.opencode.mobile.ui.components.OpenCodeAttachmentVariant
import java.io.ByteArrayOutputStream

/** Two screenshots, one still uploading, and a file: the composer's "Attachments" state. */
internal val fewAttachments: List<OpenCodeAttachmentPresentation> by lazy {
    listOf(
        drawnScreenshot(1),
        OpenCodeAttachmentPresentation("pdf", "requirements.pdf", OpenCodeAttachmentVariant.Pdf),
        drawnScreenshot(3).copy(id = "uploading", uploadState = OpenCodeAttachmentUploadState.InProgress(42)),
    )
}

/** Fourteen drawn screenshots and files, for the composer's "Many files" state. */
internal val manyAttachments: List<OpenCodeAttachmentPresentation> by lazy {
    (1..14).map { number ->
        when (number) {
            2 -> OpenCodeAttachmentPresentation("file-2", "design-notes.md", OpenCodeAttachmentVariant.Text)
            9 -> OpenCodeAttachmentPresentation("file-9", "requirements.pdf", OpenCodeAttachmentVariant.Pdf)
            else -> drawnScreenshot(number)
        }
    }
}

/** A phone screen with a title, rows and one accent that differs per [number], in light or dark. */
private fun drawnScreenshot(number: Int): OpenCodeAttachmentPresentation {
    val width = 180
    val height = 390
    val dark = number % 3 == 0
    val accent = Color.HSVToColor(floatArrayOf(number * 47f % 360f, 0.55f, 0.85f))
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawColor(if (dark) 0xFF1B1D21.toInt() else 0xFFF6F6F4.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun bar(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            color: Int,
        ) {
            paint.color = color
            drawRoundRect(left, top, right, bottom, 8f, 8f, paint)
        }
        val ink = if (dark) 0xFFE8E8E8.toInt() else 0xFF2A2C30.toInt()
        val card = if (dark) 0xFF2A2D33.toInt() else 0xFFFFFFFF.toInt()
        bar(16f, 28f, 60f + number % 4 * 18f, 42f, ink)
        bar(16f, 58f, 164f, 118f + number % 3 * 20f, accent)
        var top = 134f + number % 3 * 20f
        while (top < height) {
            bar(16f, top, 164f, top + 34f, card)
            bar(26f, top + 13f, 100f, top + 21f, ink and 0x66FFFFFF)
            top += 44f
        }
    }
    val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    return OpenCodeAttachmentPresentation("file-$number", "screenshot-$number.png", OpenCodeAttachmentVariant.Image, imageBytes = bytes)
}
