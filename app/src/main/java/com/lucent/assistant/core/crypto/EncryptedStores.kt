package com.lucent.assistant.core.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Log
import androidx.core.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Small AES-256-GCM envelope used for app-private files. Keys are generated in
 * Android Keystore and never leave it. File format:
 *
 *   magic "LCNT" | version 1 | iv length | iv | ciphertext (includes GCM tag)
 *
 * This is deliberately boring: no custom cryptography. The app disables backup
 * and device transfer, so an encrypted file cannot be restored to another device.
 */
internal object KeystoreCipher {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val GCM_TAG_BITS = 128
    private const val MAGIC = "LCNT"
    private const val VERSION = 1

    private fun getOrCreateKey(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        fun generator(strongBox: Boolean): KeyGenerator {
            val builder = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
            if (strongBox) builder.setIsStrongBoxBacked(true)
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
                init(builder.build())
            }
        }

        return try {
            generator(strongBox = true).generateKey()
        } catch (_: StrongBoxUnavailableException) {
            generator(strongBox = false).generateKey()
        } catch (_: java.security.InvalidAlgorithmParameterException) {
            generator(strongBox = false).generateKey()
        }
    }

    fun encrypt(alias: String, plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(alias))
        val iv = cipher.iv
        require(iv.size <= 255) { "Unexpected IV length" }
        val ciphertext = cipher.doFinal(plaintext)

        val out = java.io.ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            data.write(MAGIC.toByteArray(Charsets.US_ASCII))
            data.writeByte(VERSION)
            data.writeByte(iv.size)
            data.write(iv)
            data.write(ciphertext)
        }
        return out.toByteArray()
    }

    fun decrypt(alias: String, envelope: ByteArray): ByteArray {
        val input = DataInputStream(java.io.ByteArrayInputStream(envelope))
        val magic = ByteArray(MAGIC.length)
        input.readFully(magic)
        require(String(magic, Charsets.US_ASCII) == MAGIC) { "Not a Lucent store" }
        require(input.readUnsignedByte() == VERSION) { "Unsupported store version" }
        val iv = ByteArray(input.readUnsignedByte())
        input.readFully(iv)
        val ciphertext = input.readBytes()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(alias), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }
}

/** Encrypted JSON file with atomic replace and serialized reads/writes. */
class EncryptedJsonStore<T>(
    context: Context,
    private val fileName: String,
    private val serializer: KSerializer<T>,
    alias: String = "lucent.${fileName.replace('.', '_')}",
    root: File = context.filesDir
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val alias = alias
    private val file = File(root, fileName)
    private val mutex = Mutex()

    suspend fun read(): T? = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext null
            runCatching {
                val envelope = AtomicFile(file).readFully()
                val plaintext = KeystoreCipher.decrypt(alias, envelope)
                json.decodeFromString(serializer, plaintext.toString(Charsets.UTF_8))
            }.onFailure { error ->
                // Never log plaintext; the exception type is enough to diagnose
                // a key/envelope mismatch without leaking user content.
                Log.w("LucentStore", "Could not read $fileName (${error.javaClass.simpleName})")
            }.getOrNull()
        }
    }

    suspend fun write(value: T) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val atomic = AtomicFile(file)
            var output: FileOutputStream? = null
            try {
                val plaintext = json.encodeToString(serializer, value).toByteArray(Charsets.UTF_8)
                val envelope = KeystoreCipher.encrypt(alias, plaintext)
                output = atomic.startWrite()
                output.write(envelope)
                atomic.finishWrite(output)
            } catch (t: Throwable) {
                if (output != null) atomic.failWrite(output)
                throw t
            }
        }
    }

    suspend fun delete() = mutex.withLock {
        withContext(Dispatchers.IO) { AtomicFile(file).delete() }
    }
}

/** Encrypted attachment bytes. No image is ever stored in plaintext. */
class EncryptedAttachmentStore(
    context: Context,
    private val alias: String = "lucent.attachments",
    root: File = context.filesDir
) {
    private val directory = File(root, "attachments").apply { mkdirs() }
    private val mutex = Mutex()

    suspend fun write(id: String, bytes: ByteArray): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                require(id.matches(Regex("[a-f0-9\\-]{16,64}"))) { "Invalid attachment id" }
                val target = File(directory, "$id.enc")
                val atomic = AtomicFile(target)
                var output: FileOutputStream? = null
                try {
                    output = atomic.startWrite()
                    output.write(KeystoreCipher.encrypt(alias, bytes))
                    atomic.finishWrite(output)
                } catch (t: Throwable) {
                    if (output != null) atomic.failWrite(output)
                    throw t
                }
                true
            }.getOrDefault(false)
        }
    }

    suspend fun read(id: String): ByteArray? = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                require(id.matches(Regex("[a-f0-9\\-]{16,64}"))) { "Invalid attachment id" }
                val file = File(directory, "$id.enc")
                if (!file.exists()) return@runCatching null
                KeystoreCipher.decrypt(alias, AtomicFile(file).readFully())
            }.getOrNull()
        }
    }

    suspend fun delete(id: String) = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                require(id.matches(Regex("[a-f0-9\\-]{16,64}"))) { "Invalid attachment id" }
                File(directory, "$id.enc").delete()
            }
        }
        Unit
    }

    suspend fun deleteAll() = mutex.withLock {
        withContext(Dispatchers.IO) {
            directory.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }
}
