package com.lucent.assistant.core.media

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * One in-memory image prepared for a single, explicitly approved cloud vision
 * request. It is never serialized into chat history or written to disk; the
 * base64 payload is redacted from any accidental log or data-class dump.
 */
data class EncodedImage(
    val mimeType: String,
    val base64: String,
    val byteCount: Int = 0,
    val width: Int = 0,
    val height: Int = 0
) {
    override fun toString(): String =
        "EncodedImage(mimeType=$mimeType, bytes=$byteCount, ${width}x$height, base64=redacted)"
}

/**
 * Bounds what Lucent can put on the wire: downscale to a sane edge, re-encode
 * as JPEG and step quality down until the payload fits the per-image budget.
 * The source bitmap is left untouched; any intermediate copy is recycled.
 */
object ImageEncoder {
    const val DEFAULT_MAX_EDGE = 1280
    const val DEFAULT_QUALITY = 80
    const val MAX_ENCODED_BYTES = 1_200_000

    fun encodeJpeg(
        bitmap: Bitmap,
        maxEdge: Int = DEFAULT_MAX_EDGE,
        quality: Int = DEFAULT_QUALITY,
        maxBytes: Int = MAX_ENCODED_BYTES
    ): EncodedImage {
        require(bitmap.width > 0 && bitmap.height > 0) { "Image has no pixels." }
        val longest = maxOf(bitmap.width, bitmap.height)
        val scaled = if (longest > maxEdge) {
            val ratio = maxEdge.toFloat() / longest.toFloat()
            val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
            val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        } else {
            bitmap
        }
        try {
            val output = ByteArrayOutputStream()
            var attempt = quality.coerceIn(40, 95)
            while (true) {
                output.reset()
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, attempt, output)) {
                    throw IllegalArgumentException("Image could not be encoded.")
                }
                if (output.size() <= maxBytes || attempt <= 40) break
                attempt -= 10
            }
            if (output.size() > maxBytes) {
                throw IllegalArgumentException("Image is too large to share.")
            }
            val bytes = output.toByteArray()
            return EncodedImage(
                mimeType = "image/jpeg",
                base64 = Base64.getEncoder().encodeToString(bytes),
                byteCount = bytes.size,
                width = scaled.width,
                height = scaled.height
            )
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }
}
