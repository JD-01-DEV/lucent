package com.lucent.assistant.core.export

import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.normalizeThreadTitle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class PassphraseIssue(val message: String) {
    EMPTY("Enter a passphrase."),
    MISMATCH("Passphrases don’t match.")
}

/** Validates the two passphrase fields shown by the encrypted-export dialog. */
fun validateNewPassphrase(passphrase: String, confirm: String): PassphraseIssue? = when {
    passphrase.isBlank() -> PassphraseIssue.EMPTY
    passphrase != confirm -> PassphraseIssue.MISMATCH
    else -> null
}

data class EncryptedChatFile(
    val filename: String,
    val bytes: ByteArray,
    val mimeType: String = EncryptedChatExport.MIME_TYPE
)

sealed interface EncryptChatResult {
    data class Success(val file: EncryptedChatFile) : EncryptChatResult
    data object EmptyPassphrase : EncryptChatResult
    data class Failure(val message: String) : EncryptChatResult
}

enum class ImportFailure(val message: String) {
    EMPTY_PASSPHRASE("Enter the file’s passphrase."),
    NOT_LUCENT_FILE("This isn’t a valid Lucent encrypted export."),
    UNSUPPORTED_VERSION("This encrypted export uses a newer or unsupported format."),
    WRONG_PASSPHRASE_OR_TAMPERED("Couldn’t decrypt this file. Check the passphrase and try again."),
    INVALID_CONTENT("The file decrypted, but it doesn’t contain a valid Lucent conversation.")
}

/**
 * Prepared, detached copy of an imported conversation. The thread and message
 * ids are fresh so importing can never overwrite or collide with local chats.
 */
data class ImportedConversation(
    val thread: ChatThread,
    val exportedAt: Long?,
    val attachmentCount: Int
) {
    val messageCount: Int get() = thread.messages.size
}

sealed interface DecryptChatResult {
    data class Success(val conversation: ImportedConversation) : DecryptChatResult
    data class Failure(val failure: ImportFailure) : DecryptChatResult
}

/**
 * Passphrase-protected chat export/import. The file is a versioned JSON
 * envelope whose payload is the same sanitized structured conversation used by
 * JSON export, encrypted with AES-256-GCM under a key derived from the user's
 * passphrase with PBKDF2-HMAC-SHA256. The passphrase is never stored or logged;
 * there is no recovery path if it is lost.
 *
 * Best-effort memory hygiene: derived key bytes, plaintext byte arrays and
 * PBEKeySpec passwords are zeroed/cleared after use. Callers own and should
 * zero the passphrase CharArray they pass in.
 */
object EncryptedChatExport {
    const val EXTENSION = "lucent"
    const val MIME_TYPE = "application/octet-stream"
    const val FORMAT = "lucent-encrypted-chat"
    const val VERSION = 1
    const val KDF = "PBKDF2-HMAC-SHA256"
    const val CIPHER = "AES-256-GCM"
    const val ITERATIONS = 210_000
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val TAG_BITS = 128
    const val MAX_FILE_BYTES = 16 * 1024 * 1024
    const val MAX_IMPORTED_MESSAGES = 200

    private val random = SecureRandom()
    private val JSON = Json

    fun filename(thread: ChatThread, exportedAt: Long = System.currentTimeMillis()): String {
        val date = Instant.ofEpochMilli(exportedAt)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
            .toString()
        return "lucent-${ChatExporter.slug(thread.title)}-$date.$EXTENSION"
    }

    /**
     * Encrypts the structured conversation entirely in memory. Returns only the
     * ciphertext envelope bytes and the suggested filename.
     */
    fun encrypt(
        thread: ChatThread,
        passphrase: CharArray,
        exportedAt: Long = System.currentTimeMillis()
    ): EncryptChatResult {
        if (isBlankPassphrase(passphrase)) return EncryptChatResult.EmptyPassphrase
        val plaintext = ChatExporter
            .format(thread, ChatExportFormat.JSON, exportedAt)
            .toByteArray(Charsets.UTF_8)
        return try {
            val bytes = seal(plaintext, passphrase)
            EncryptChatResult.Success(
                EncryptedChatFile(
                    filename = filename(thread, exportedAt),
                    bytes = bytes
                )
            )
        } catch (_: GeneralSecurityException) {
            EncryptChatResult.Failure("The conversation could not be encrypted.")
        } finally {
            plaintext.fill(0)
        }
    }

    /**
     * Decrypts and validates a `.lucent` file, returning a preview-ready
     * conversation. Wrong passphrases and tampered files fail closed without
     * exposing which one occurred.
     */
    fun decrypt(bytes: ByteArray, passphrase: CharArray): DecryptChatResult {
        if (isBlankPassphrase(passphrase)) {
            return DecryptChatResult.Failure(ImportFailure.EMPTY_PASSPHRASE)
        }
        if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) {
            return DecryptChatResult.Failure(ImportFailure.NOT_LUCENT_FILE)
        }
        val root = runCatching {
            Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
        }.getOrNull() ?: return DecryptChatResult.Failure(ImportFailure.NOT_LUCENT_FILE)
        if (root["format"]?.jsonPrimitive?.contentOrNull != FORMAT) {
            return DecryptChatResult.Failure(ImportFailure.NOT_LUCENT_FILE)
        }
        val version = root["version"]?.jsonPrimitive?.intOrNull
            ?: return DecryptChatResult.Failure(ImportFailure.NOT_LUCENT_FILE)
        if (version != VERSION) {
            return DecryptChatResult.Failure(ImportFailure.UNSUPPORTED_VERSION)
        }
        if (root["kdf"]?.jsonPrimitive?.contentOrNull != KDF ||
            root["cipher"]?.jsonPrimitive?.contentOrNull != CIPHER ||
            root["iterations"]?.jsonPrimitive?.intOrNull != ITERATIONS
        ) {
            return DecryptChatResult.Failure(ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED)
        }
        val salt = decodeField(root, "salt")
            ?: return DecryptChatResult.Failure(ImportFailure.NOT_LUCENT_FILE)
        val iv = decodeField(root, "iv")
            ?: return DecryptChatResult.Failure(ImportFailure.NOT_LUCENT_FILE)
        val ciphertext = decodeField(root, "ciphertext")
            ?: return DecryptChatResult.Failure(ImportFailure.NOT_LUCENT_FILE)
        if (salt.size != SALT_BYTES || iv.size != IV_BYTES || ciphertext.isEmpty()) {
            return DecryptChatResult.Failure(ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED)
        }

        val keyBytes = try {
            deriveKey(passphrase, salt)
        } catch (_: GeneralSecurityException) {
            return DecryptChatResult.Failure(ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED)
        }
        val plaintext = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(TAG_BITS, iv)
            )
            cipher.updateAAD(aad(salt))
            cipher.doFinal(ciphertext)
        } catch (_: AEADBadTagException) {
            return DecryptChatResult.Failure(ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED)
        } catch (_: GeneralSecurityException) {
            return DecryptChatResult.Failure(ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED)
        } finally {
            keyBytes.fill(0)
        }

        val parsed = try {
            ChatExporter.parseStructured(plaintext.toString(Charsets.UTF_8))
        } finally {
            plaintext.fill(0)
        } ?: return DecryptChatResult.Failure(ImportFailure.INVALID_CONTENT)

        val prepared = prepareForImport(parsed.thread)
        return DecryptChatResult.Success(
            ImportedConversation(
                thread = prepared,
                exportedAt = parsed.exportedAt,
                attachmentCount = prepared.messages.count { it.attachment != null }
            )
        )
    }

    /**
     * Builds the versioned authenticated envelope. Internal so tests can prove
     * authenticated-header/version handling without duplicating crypto.
     */
    internal fun seal(plaintext: ByteArray, passphrase: CharArray): ByteArray {
        require(!isBlankPassphrase(passphrase)) { "Passphrase required" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val keyBytes = deriveKey(passphrase, salt)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(TAG_BITS, iv)
            )
            cipher.updateAAD(aad(salt))
            val ciphertext = cipher.doFinal(plaintext)
            val payload = buildJsonObject {
                put("format", FORMAT)
                put("version", VERSION)
                put("kdf", KDF)
                put("iterations", ITERATIONS)
                put("cipher", CIPHER)
                put("salt", base64(salt))
                put("iv", base64(iv))
                put("ciphertext", base64(ciphertext))
            }
            return JSON.encodeToString(JsonObject.serializer(), payload).toByteArray(Charsets.UTF_8)
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun prepareForImport(thread: ChatThread): ChatThread {
        val now = System.currentTimeMillis()
        val createdAt = thread.createdAt.takeIf { it > 0 } ?: now
        val updatedAt = thread.updatedAt.takeIf { it > 0 } ?: createdAt
        val messages = thread.messages
            .filterNot { it.streaming }
            .takeLast(MAX_IMPORTED_MESSAGES)
            .map { message ->
                message.copy(
                    id = UUID.randomUUID().toString(),
                    reasoning = null,
                    streaming = false,
                    // Imported text has not been classified on this device, so
                    // it is never included in future cloud context windows.
                    cloudSafe = false,
                    // Attachment bytes are never exported; a fresh id guarantees
                    // metadata cannot accidentally reference a local blob.
                    attachment = message.attachment?.copy(id = UUID.randomUUID().toString())
                )
            }
        return ChatThread(
            id = UUID.randomUUID().toString(),
            title = normalizeThreadTitle(thread.title) ?: "Imported conversation",
            createdAt = createdAt,
            updatedAt = updatedAt,
            messages = messages
        )
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun aad(salt: ByteArray): ByteArray =
        "$FORMAT|$VERSION|$KDF|$ITERATIONS|$CIPHER|${base64(salt)}"
            .toByteArray(Charsets.UTF_8)

    private fun decodeField(root: JsonObject, key: String): ByteArray? {
        val raw = runCatching {
            root[key]?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: return null
        return runCatching { Base64.getDecoder().decode(raw) }.getOrNull()
    }

    private fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private fun isBlankPassphrase(passphrase: CharArray): Boolean =
        passphrase.isEmpty() || passphrase.all { it.isWhitespace() }
}
