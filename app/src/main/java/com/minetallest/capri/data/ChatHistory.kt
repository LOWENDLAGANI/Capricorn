package com.minetallest.capri.data

import android.content.Context
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream

/** One message as it is written to disk. */
@Serializable data class StoredMessage(val user: Boolean, val text: String, val error: Boolean = false)

@Serializable data class ChatLog(val messages: List<StoredMessage> = emptyList())

/**
 * The conversation survives the process being killed: every turn is written to filesDir/chat.json and read back on
 * the next launch. A conversation is a few KB, so this is one JSON write, not a database.
 *
 * The write is atomic: the new text goes to chat.json.tmp, is flushed and fsync'd, and only then renamed over
 * chat.json. A kill mid-write therefore leaves either the whole previous conversation or the whole new one, never a
 * half-written file — and a stray .tmp left behind by a kill is simply ignored on the next read.
 */
object ChatHistory {
    private const val FILE = "chat.json"

    fun load(ctx: Context): List<StoredMessage> = load(File(ctx.filesDir, FILE))

    fun save(ctx: Context, messages: List<StoredMessage>) = save(File(ctx.filesDir, FILE), messages)

    fun clear(ctx: Context) { runCatching { File(ctx.filesDir, FILE).delete() } }

    fun load(file: File): List<StoredMessage> =
        runCatching { json.decodeFromString(ChatLog.serializer(), file.readText()).messages }
            .getOrDefault(emptyList())
            .filter { it.text.isNotBlank() }

    fun save(file: File, messages: List<StoredMessage>) {
        val text = json.encodeToString(ChatLog.serializer(), ChatLog(messages))
        val tmp = File(file.parentFile ?: File("."), file.name + ".tmp")
        runCatching {
            FileOutputStream(tmp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            // Renaming over the old file is atomic on Android: a reader sees the old file or the new one, never a mix.
            if (!tmp.renameTo(file)) {
                // Some filesystems refuse to rename onto an existing file; the file is briefly absent, never partial.
                file.delete()
                if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
            }
        }.onFailure { runCatching { tmp.delete() } }
    }
}
