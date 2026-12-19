package com.lucent.assistant.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.lucent.assistant.core.crypto.EncryptedAttachmentStore
import com.lucent.assistant.core.media.EncodedImage
import com.lucent.assistant.core.media.ImageEncoder
import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.AttachmentKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.UUID

class AttachmentManager(
    context: Context,
    private val store: EncryptedAttachmentStore
) {
    private val resolver = context.applicationContext.contentResolver

    suspend fun saveImage(uri: Uri): Result<Attachment> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = resolver.getType(uri) ?: "image/jpeg"
            require(mime.startsWith("image/")) { "Only images can be attached in this build." }
            val name = queryDisplayName(uri) ?: "Image"
            val bytes = resolver.openInputStream(uri)?.use { readLimited(it) }
                ?: error("The selected image could not be opened.")
            storeImage(bytes, mime, name)
        }
    }

    suspend fun saveBitmap(bitmap: Bitmap): Result<Attachment> = withContext(Dispatchers.IO) {
        runCatching {
            val output = ByteArrayOutputStream()
            val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)
            require(ok) { "The camera image could not be encoded." }
            val bytes = output.toByteArray()
            require(bytes.size <= MAX_BYTES) { "Camera image is too large." }
            storeImage(bytes, "image/jpeg", "Camera photo")
        }
    }

    private suspend fun storeImage(bytes: ByteArray, mime: String, name: String): Attachment {
        require(bytes.size <= MAX_BYTES) { "Image must be smaller than 10 MB." }
        val id = UUID.randomUUID().toString()
        if (!store.write(id, bytes)) error("The image could not be stored securely.")
        return Attachment(
            id = id,
            mimeType = mime,
            displayName = name.take(120),
            kind = AttachmentKind.IMAGE,
            sizeBytes = bytes.size.toLong()
        )
    }

    suspend fun load(id: String): ByteArray? = store.read(id)

    /**
     * Decrypts an attached image into a bounded, ephemeral JPEG for one
     * explicitly approved cloud vision request. Nothing is written back to
     * disk and the caller drops the result after the turn.
     */
    suspend fun prepareCloudImage(id: String): EncodedImage? = withContext(Dispatchers.Default) {
        val bytes = store.read(id) ?: return@withContext null
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (longest / sample > PREPARE_MAX_EDGE * 2) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?: return@runCatching null
            try {
                ImageEncoder.encodeJpeg(bitmap)
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    suspend fun delete(id: String) = store.delete(id)

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun readLimited(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            require(total <= MAX_BYTES) { "Image must be smaller than 10 MB." }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private companion object {
        const val MAX_BYTES = 10 * 1024 * 1024

        /** Decode cap before ImageEncoder downsizes to its cloud edge bound. */
        const val PREPARE_MAX_EDGE = 1280
    }
}
