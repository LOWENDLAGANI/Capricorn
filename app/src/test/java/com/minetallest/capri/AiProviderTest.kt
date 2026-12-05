package com.minetallest.capri

import com.minetallest.capri.data.Settings
import com.minetallest.capri.data.json
import com.minetallest.capri.platform.AiProvider
import com.minetallest.capri.platform.CapriAi
import com.minetallest.capri.platform.FirebaseAiConfig
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

class AiProviderTest {
    @Test fun aimlapiIsDefaultForNewInstallsOnly() {
        // Fresh install: AI/ML API is picked and listed first among cloud providers
        assertEquals("aimlapi", Settings().aiProvider)
        assertEquals(AiProvider.AIMLAPI, AiProvider.entries.first())
        // Saved settings always carry aiProvider (encodeDefaults), so a saved Gemini setup stays Gemini
        val saved = json.encodeToString(Settings.serializer(), Settings(aiProvider = "gemini", aiKeys = mapOf("gemini" to "k")))
        assertTrue("\"aiProvider\":\"gemini\"" in saved)
        assertEquals("gemini", json.decodeFromString(Settings.serializer(), saved).aiProvider)
    }

    @Test fun aimlapiEntry() {
        val p = CapriAi.provider("aimlapi")
        assertEquals(AiProvider.AIMLAPI, p)
        assertEquals("AI/ML API", p.label)
        assertTrue(p.model.isNotBlank())
        assertEquals("https://aimlapi.com/app/keys", p.keyUrl)
        // The server address field only applies to Custom: the key can't be pointed at another host
        assertEquals("https://api.aimlapi.com/v1", CapriAi.root(p, "https://evil.example/v1"))
        // Nobody who saved another provider is moved
        listOf("gemini", "openai", "claude", "openrouter", "groq", "deepseek", "mistral", "custom", "local").forEach { assertNotEquals(AiProvider.AIMLAPI, CapriAi.provider(it)) }
    }

    @Test fun aimlapiHeaders() {
        val r = CapriAi.authed(AiProvider.AIMLAPI, "k-123", Request.Builder().url("${CapriAi.root(AiProvider.AIMLAPI, "")}/models")).build()
        assertEquals("api.aimlapi.com", r.url.host)
        assertEquals("https", r.url.scheme)
        assertEquals("Bearer k-123", r.header("Authorization"))
        // OpenRouter's attribution headers stay OpenRouter's
        assertNull(r.header("HTTP-Referer")); assertNull(r.header("X-Title"))
    }

    @Test fun aimlapiChatModelsOnly() {
        val list = json.parseToJsonElement("""{"data":[
            {"id":"google/gemini-3.5-flash-lite","type":"openai/chat-completions"},
            {"id":"google/gemini-3.5-flash-lite","type":"anthropic/messages"},
            {"id":"openai/gpt-4o-mini","type":"openai/chat-completions"},
            {"id":"openai/gpt-4o-mini","type":"openai/responses/submit"},
            {"id":"bytedance/seedance-2","type":"internal/video-generations/submit"},
            {"id":"flux/schnell","type":"openai/image-generations"},
            {"id":"text-embedding-3-small","type":"openai/embeddings"}]}""").jsonObject
        assertEquals(listOf("google/gemini-3.5-flash-lite", "openai/gpt-4o-mini"), CapriAi.chatModels(AiProvider.AIMLAPI, list))
        // Other providers keep the name-based filter and ignore "type"
        val plain = json.parseToJsonElement("""{"data":[{"id":"llama-3.3-70b-versatile"},{"id":"whisper-large-v3"}]}""").jsonObject
        assertEquals(listOf("llama-3.3-70b-versatile"), CapriAi.chatModels(AiProvider.GROQ, plain))
    }

    @Test fun firebaseConfigCanPointAtOwnEndpoint() {
        // A node with a custom server: the address is used as given, minus the trailing slash
        val cfg = json.decodeFromString(FirebaseAiConfig.Config.serializer(),
            """{"key":"k","provider":"custom","base":"https://my-host/v1/","model":"m"}""")
        assertEquals("https://my-host/v1", CapriAi.root(AiProvider.CUSTOM, cfg.base))
        // A node written before base existed still decodes, and base never moves a named provider off its host
        assertEquals("", json.decodeFromString(FirebaseAiConfig.Config.serializer(), """{"key":"k"}""").base)
        assertEquals("https://api.groq.com/openai/v1", CapriAi.root(AiProvider.GROQ, cfg.base))
    }

    @Test fun aimlapiKeyStaysOnItsHostOnRedirect() {
        val seen = ConcurrentHashMap<String, String>()
        val server = com.sun.net.httpserver.HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        val port = server.address.port
        server.createContext("/") { ex ->
            seen[ex.requestHeaders.getFirst("Host").substringBefore(':') + ex.requestURI.path] = ex.requestHeaders.getFirst("Authorization") ?: ""
            if (ex.requestURI.path == "/v1/models") ex.responseHeaders.add("Location", "http://elsewhere.test:$port/models")
            val code = if (ex.requestURI.path == "/v1/models") 302 else 200
            val body = """{"data":[]}""".toByteArray()
            ex.sendResponseHeaders(code, body.size.toLong()); ex.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val loopback = InetAddress.getLoopbackAddress()
            val client = OkHttpClient.Builder().dns { listOf(loopback) }.build()
            val req = CapriAi.authed(AiProvider.AIMLAPI, "k-123", Request.Builder().url("http://api.aimlapi.com:$port/v1/models")).build()
            client.newCall(req).execute().use { assertTrue(it.isSuccessful) }
            assertEquals("Bearer k-123", seen["api.aimlapi.com/v1/models"])
            assertEquals("", seen["elsewhere.test/models"])
        } finally { server.stop(0) }
    }
}
