package com.lucent.assistant.core.crypto

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lucent.assistant.TestStorage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EncryptedStoresInstrumentedTest {

    private lateinit var context: Context
    private lateinit var storage: TestStorage

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        storage = TestStorage(context)
    }

    @After
    fun tearDown() {
        storage.cleanup()
    }

    @Test
    fun jsonStoreRoundTripWritesCiphertextOnly() = runBlocking {
        val alias = storage.alias("json")
        val store = EncryptedJsonStore(
            context = context,
            fileName = "test-store.enc",
            serializer = String.serializer(),
            alias = alias,
            root = storage.root
        )

        assertNull(store.read())
        store.write("private marker value")
        assertEquals("private marker value", store.read())

        val file = File(storage.root, "test-store.enc")
        assertTrue(file.exists())
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("private marker value"))
    }

    @Test
    fun deleteRemovesTheEncryptedFile() = runBlocking {
        val store = EncryptedJsonStore(
            context = context,
            fileName = "delete-me.enc",
            serializer = String.serializer(),
            alias = storage.alias("delete"),
            root = storage.root
        )
        store.write("value")
        val file = File(storage.root, "delete-me.enc")
        assertTrue(file.exists())

        store.delete()

        assertNull(store.read())
        assertFalse(file.exists())
    }

    @Test
    fun tamperedEnvelopeFailsClosed() = runBlocking {
        val store = EncryptedJsonStore(
            context = context,
            fileName = "tampered.enc",
            serializer = String.serializer(),
            alias = storage.alias("tampered"),
            root = storage.root
        )
        store.write("value")
        val file = File(storage.root, "tampered.enc")
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x01).toByte()
        file.writeBytes(bytes)

        assertNull(store.read())
    }

    @Test
    fun envelopeFromAnotherKeyFailsClosed() = runBlocking {
        val first = EncryptedJsonStore(
            context = context,
            fileName = "wrong-key.enc",
            serializer = String.serializer(),
            alias = storage.alias("key-a"),
            root = storage.root
        )
        first.write("value")

        val second = EncryptedJsonStore(
            context = context,
            fileName = "wrong-key.enc",
            serializer = String.serializer(),
            alias = storage.alias("key-b"),
            root = storage.root
        )

        assertNull(second.read())
    }

    @Test
    fun attachmentStoreRoundTripsAndStoresNoPlaintext() = runBlocking {
        val alias = storage.alias("attachments")
        val store = EncryptedAttachmentStore(context, alias, storage.root)
        val id = "a".repeat(32)
        val payload = "PLAINTEXT-ATTACHMENT-MARKER".toByteArray(Charsets.UTF_8)

        assertTrue(store.write(id, payload))
        assertArrayEquals(payload, store.read(id))

        val file = File(File(storage.root, "attachments"), "$id.enc")
        assertTrue(file.exists())
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("PLAINTEXT-ATTACHMENT-MARKER"))

        store.delete(id)
        assertNull(store.read(id))
        assertFalse(file.exists())
    }

    @Test
    fun attachmentStoreRejectsInvalidIds() = runBlocking {
        val store = EncryptedAttachmentStore(context, storage.alias("invalid"), storage.root)

        assertFalse(store.write("../escape", byteArrayOf(1, 2, 3)))
        assertNull(store.read("../escape"))
    }
}
