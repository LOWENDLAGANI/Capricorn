package com.minetallest.capri.platform

import com.minetallest.capri.data.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** Chat providers. Gemini and Claude have their own formats; the rest speak the OpenAI chat format. */
enum class AiProvider(val id: String, val label: String, val base: String, val model: String, val keyUrl: String, val keyHint: String) {
    AIMLAPI("aimlapi", "AI/ML API", "https://api.aimlapi.com/v1", "google/gemini-3.5-flash-lite", "https://aimlapi.com/app/keys", "AI/ML API key"),
    GEMINI("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash", "https://aistudio.google.com/apikey", "AIza..."),
    OPENAI("openai", "ChatGPT", "https://api.openai.com/v1", "gpt-5-mini", "https://platform.openai.com/api-keys", "sk-..."),
    CLAUDE("claude", "Claude", "https://api.anthropic.com/v1", "claude-haiku-4-5", "https://console.anthropic.com/settings/keys", "sk-ant-..."),
    OPENROUTER("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openrouter/auto", "https://openrouter.ai/keys", "sk-or-..."),
    GROQ("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", "https://console.groq.com/keys", "gsk_..."),
    DEEPSEEK("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", "https://platform.deepseek.com/api_keys", "sk-..."),
    MISTRAL("mistral", "Mistral", "https://api.mistral.ai/v1", "mistral-small-latest", "https://console.mistral.ai/api-keys", "Mistral key"),
    CUSTOM("custom", "Custom", "", "", "", "Key, if the server needs one"),
    LOCAL("local", "On device", "", "", "", "");
}

class AiError(msg: String) : Exception(msg)

/** The chat transports: one streaming reply per turn, whatever the provider's wire format looks like. */
object CapriAi {
    data class Turn(val user: Boolean, val text: String)

    private val http by lazy { OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build() }
    private val JSON_TYPE = "application/json".toMediaType()

    fun provider(id: String) = AiProvider.entries.firstOrNull { it.id == id } ?: AiProvider.GEMINI

    /** Streams one reply; [onText] gets the whole text so far after every chunk. Returns the final text. */
    suspend fun stream(p: AiProvider, key: String, model: String, base: String, system: String, turns: List<Turn>, onText: (String) -> Unit): String {
        val m = model.ifBlank { p.model }.ifBlank { throw AiError("Pick a model first.") }
        val acc = StringBuilder()
        fun add(s: String?) { if (!s.isNullOrEmpty()) { acc.append(s); onText(acc.toString()) } }
        when (p) {
            AiProvider.GEMINI -> {
                val body = buildJsonObject {
                    putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", system) } } }
                    putJsonArray("contents") { turns.forEach { t -> addJsonObject { put("role", if (t.user) "user" else "model"); putJsonArray("parts") { addJsonObject { put("text", t.text) } } } } }
                    putJsonObject("generationConfig") {
                        put("temperature", .7); put("maxOutputTokens", 1600)
                        when {
                            "2.5-flash" in m -> putJsonObject("thinkingConfig") { put("thinkingBudget", 0) }
                            m.startsWith("gemini-3") -> putJsonObject("thinkingConfig") { put("thinkingLevel", "low") }
                        }
                    }
                }
                sse(Request.Builder().url("${root(p, base)}/models/$m:streamGenerateContent?alt=sse").header("x-goog-api-key", key).post(body.toString().toRequestBody(JSON_TYPE)).build(), m) { o ->
                    o["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray?.forEach { part ->
                        if (part.jsonObject["thought"]?.jsonPrimitive?.booleanOrNull != true) add(part.jsonObject["text"]?.jsonPrimitive?.contentOrNull)
                    }
                }
            }
            AiProvider.CLAUDE -> {
                val body = buildJsonObject {
                    put("model", m); put("max_tokens", 1600); put("system", system); put("stream", true)
                    putJsonArray("messages") { turns.forEach { t -> addJsonObject { put("role", if (t.user) "user" else "assistant"); put("content", t.text) } } }
                }
                sse(Request.Builder().url("${root(p, base)}/messages").header("x-api-key", key).header("anthropic-version", "2023-06-01")
                    .post(body.toString().toRequestBody(JSON_TYPE)).build(), m) { o ->
                    if (o["type"]?.jsonPrimitive?.contentOrNull == "content_block_delta") add(o["delta"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull)
                }
            }
            else -> {
                val body = buildJsonObject {
                    put("model", m); put("stream", true)
                    when { m.startsWith("gpt-5") -> put("reasoning_effort", "low"); Regex("^o\\d").containsMatchIn(m) -> put("reasoning_effort", "low") }
                    putJsonArray("messages") {
                        addJsonObject { put("role", "system"); put("content", system) }
                        turns.forEach { t -> addJsonObject { put("role", if (t.user) "user" else "assistant"); put("content", t.text) } }
                    }
                }
                sse(authed(p, key, Request.Builder().url("${root(p, base)}/chat/completions")).post(body.toString().toRequestBody(JSON_TYPE)).build(), m) { o ->
                    add(o["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull)
                }
            }
        }
        return acc.toString().ifBlank { throw AiError("The provider sent an empty answer.") }
    }

    /** Models the key can use, for the picker. */
    suspend fun models(p: AiProvider, key: String, base: String): List<String> = withContext(Dispatchers.IO) {
        when (p) {
            AiProvider.GEMINI -> get(Request.Builder().url("${root(p, base)}/models?pageSize=200").header("x-goog-api-key", key).build())["models"]?.jsonArray.orEmpty().map { it.jsonObject }
                .filter { o -> o["supportedGenerationMethods"]?.jsonArray?.any { it.jsonPrimitive.contentOrNull == "generateContent" } == true }
                .mapNotNull { it["name"]?.jsonPrimitive?.contentOrNull?.removePrefix("models/") }
            AiProvider.CLAUDE -> get(Request.Builder().url("${root(p, base)}/models?limit=100").header("x-api-key", key).header("anthropic-version", "2023-06-01").build())["data"]
                ?.jsonArray.orEmpty().mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
            else -> chatModels(p, get(authed(p, key, Request.Builder().url("${root(p, base)}/models")).build()))
        }.sorted()
    }

    /** Chat model ids from an OpenAI-style /models answer. AI/ML API lists every model once per endpoint it serves
     *  (chat, image, video, speech...) and says which in "type", so only its chat-completions rows are kept. */
    internal fun chatModels(p: AiProvider, list: JsonObject): List<String> = list["data"]?.jsonArray.orEmpty().map { it.jsonObject }
        .filter { p != AiProvider.AIMLAPI || it["type"]?.jsonPrimitive?.contentOrNull == "openai/chat-completions" }
        .mapNotNull { it["id"]?.jsonPrimitive?.contentOrNull }.distinct()
        .filterNot { id -> listOf("embed", "tts", "whisper", "dall-e", "image", "audio", "realtime", "moderation", "transcribe", "search").any { it in id } }

    internal fun root(p: AiProvider, base: String) = (if (p == AiProvider.CUSTOM) base.trim() else p.base).trimEnd('/').ifEmpty { throw AiError("Add the server address.") }

    internal fun authed(p: AiProvider, key: String, b: Request.Builder) = b.apply {
        if (key.isNotBlank()) header("Authorization", "Bearer $key")
        if (p == AiProvider.OPENROUTER) { header("HTTP-Referer", "https://github.com/RookieEnough/Orion-Store"); header("X-Title", "Capri") }
    }

    private fun fail(code: Int, body: String, model: String): AiError {
        val e = runCatching { json.parseToJsonElement(body).jsonObject["error"] }.getOrNull()
        val msg = (e as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull ?: (e as? JsonPrimitive)?.contentOrNull
        return AiError(when (code) {
            401, 403 -> "The provider refused this key. Check it in the key sheet."
            404 -> if (model.isNotEmpty()) "The model $model was not found. Pick another one." else "The provider address was not found."
            429 -> "Rate limit or quota reached. Wait a moment, or check your plan with the provider."
            else -> msg?.take(200) ?: "The provider answered with error $code."
        })
    }

    private fun get(req: Request): JsonObject = try {
        http.newCall(req).execute().use { r ->
            val text = r.body.string()
            if (!r.isSuccessful) throw fail(r.code, text, "")
            runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: throw AiError("The provider sent something the app could not read.")
        }
    } catch (e: java.io.IOException) { throw AiError("Could not reach the provider. Check your connection.") }

    /** Server-sent events: each "data:" line is one JSON chunk. Cancelling the coroutine cancels the call, which is what Stop does. */
    private suspend fun sse(req: Request, model: String, onChunk: (JsonObject) -> Unit) = withContext(Dispatchers.IO) {
        val call = http.newCall(req)
        val hook = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { r ->
                if (!r.isSuccessful) throw fail(r.code, r.body.string(), model)
                val src = r.body.source()
                while (true) {
                    coroutineContext.ensureActive()
                    val line = src.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val d = line.substring(5).trim()
                    if (d == "[DONE]") break
                    runCatching { json.parseToJsonElement(d).jsonObject }.getOrNull()?.let { o ->
                        o["error"]?.let { throw AiError((it as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull ?: "The provider stopped with an error.") }
                        onChunk(o)
                    }
                }
            }
        } catch (e: java.io.IOException) {
            coroutineContext.ensureActive(); throw AiError("Could not reach the provider. Check your connection.")
        } finally { hook?.dispose() }
    }
}
