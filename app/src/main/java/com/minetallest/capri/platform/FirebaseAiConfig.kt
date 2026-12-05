package com.minetallest.capri.platform

import android.content.Context
import com.minetallest.capri.data.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The chat app's key and model live in Firebase, not in the APK: the app reads them from a Firebase Realtime
 * Database node over its public REST endpoint, so no google-services.json, Gradle plugin or SDK dependency is
 * needed and the same key works for every install without a rebuild.
 *
 * Set [DATABASE_URL] to the database root, e.g. "https://<project>-default-rtdb.firebaseio.com", and put this
 * under config/ai in the console:
 *
 *   { "key": "AIza...", "provider": "gemini", "model": "gemini-2.5-flash", "system": "", "greeting": "", "base": "" }
 *
 * To chat with your own server instead, set provider to "custom" and base to its OpenAI-compatible address, e.g.
 * "https://my-host/v1" (the app appends /chat/completions). A blank base falls back to the address saved on the phone.
 *
 * Only the read side matters here, so the database rules need `config` readable (".read": true on /config).
 * A key served this way is as public as one shipped in the APK; the win is that it can be rotated without a release.
 */
object FirebaseAiConfig {
    /** "" keeps the app offline-only until a database is pointed at. */
    const val DATABASE_URL = "https://capric-default-rtdb.firebaseio.com"

    /** Node inside the database, fetched as <DATABASE_URL>/config/ai.json */
    const val PATH = "config/ai"

    /** A saved copy is served for this long, so a cold start never waits on the network. */
    private const val TTL_MS = 6 * 60 * 60 * 1000L

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
    }

    @Serializable
    data class Config(
        val key: String = "",
        val provider: String = "",
        val model: String = "",
        /** Optional replacement for the built-in assistant prompt. */
        val system: String = "",
        /** Optional line shown on the empty screen instead of the default one. */
        val greeting: String = "",

        /** Your own OpenAI-compatible endpoint, used by the "custom" provider. e.g. "https://my-host/v1". */
        val base: String = "",
    )

    @Serializable
    data class Saved(val at: Long = 0, val config: Config = Config())

    /**
     * The freshest config the app can get: the node when it answers, otherwise the last good copy on disk.
     * Returns null only when Firebase has never answered on this install.
     */
    suspend fun load(ctx: Context, force: Boolean = false): Config? = withContext(Dispatchers.IO) {
        val file = File(ctx.filesDir, "ai-config.json")
        val saved = runCatching { json.decodeFromString(Saved.serializer(), file.readText()) }.getOrNull()
        if (!force && saved != null && System.currentTimeMillis() - saved.at < TTL_MS) return@withContext saved.config
        if (DATABASE_URL.isBlank()) return@withContext saved?.config
        val url = DATABASE_URL.trimEnd('/') + "/" + PATH.trim('/') + ".json"
        val fetched = runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                val text = if (!r.isSuccessful) "" else r.body.string()
                if (text.isBlank() || text == "null") null else json.decodeFromString(Config.serializer(), text)
            }
        }.getOrNull()
        if (fetched != null) runCatching { file.writeText(json.encodeToString(Saved.serializer(), Saved(System.currentTimeMillis(), fetched))) }
        fetched ?: saved?.config
    }
}
