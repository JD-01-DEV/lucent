package com.lucent.assistant

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * Isolated storage for instrumented tests. Keeps encrypted files out of the
 * real app sandbox so running the suite cannot touch user chat, activity,
 * settings or attachment data.
 */
internal class TestStorage(context: Context) {
    val root: File = File(context.cacheDir, "lucent-test-${UUID.randomUUID()}").apply { mkdirs() }

    fun alias(name: String): String = "lucent.test.$name.${UUID.randomUUID()}"

    fun cleanup() {
        root.deleteRecursively()
    }
}
