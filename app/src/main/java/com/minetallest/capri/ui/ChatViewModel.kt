package com.minetallest.capri.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.minetallest.capri.data.ChatHistory
import com.minetallest.capri.data.Settings
import com.minetallest.capri.data.Store
import com.minetallest.capri.data.StoredMessage
import com.minetallest.capri.platform.AiError
import com.minetallest.capri.platform.AiProvider
import com.minetallest.capri.platform.FirebaseAiConfig
import com.minetallest.capri.platform.CapriAi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One bubble in the conversation. Replies stream in, so their text is state. */
class ChatMsg(val user: Boolean, text: String, val error: Boolean = false) {
    var text by mutableStateOf(text)
    /** A reply the user cut short with Stop, so the row can say so. */
    var stopped by mutableStateOf(false)
    /** The entrance animation runs once; scrolling the row back into view leaves it alone. */
    var shown = false
}

private const val SYSTEM = """You are a helpful assistant in a chat app on the user's phone.
- Answer in the language the user writes in.
- Be direct and warm. Lead with the answer, then only the detail that helps.
- Plain text only: no markdown headings, asterisks or bullets. Short paragraphs.
- If you are unsure, say so plainly instead of guessing.
- For code, keep it short and readable in plain prose blocks."""

/**
 * The app's single brain: one conversation, one provider. The key and model come from Firebase when it has them
 * and otherwise from the locally saved override, so the app works before the database is set up.
 */
class ChatViewModel(app: Application) : AndroidViewModel(app) {
    init { Store.init(app) }

    val settings = Store.settings.flow
    val messages = mutableStateListOf<ChatMsg>()

    var busy by mutableStateOf(false); private set
    /** True until the first Firebase read settles, so the first screen is not a flash of the setup card. */
    var loading by mutableStateOf(true); private set
    var config by mutableStateOf<FirebaseAiConfig.Config?>(null); private set
    var problem by mutableStateOf<String?>(null); private set

    private var job: Job? = null
    private var lastPrompt = ""

    init {
        viewModelScope.launch { config = FirebaseAiConfig.load(getApplication()); loading = false }
        // The last conversation comes back after the process was killed; loaded rows skip their entrance animation.
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { ChatHistory.load(getApplication()) }
            if (messages.isEmpty() && !busy) saved.forEach { m -> ChatMsg(m.user, m.text, m.error).also { it.shown = true }.let(messages::add) }
        }
    }

    /** Writes the conversation now, so being killed from the background never loses it. */
    fun save() {
        val snapshot = messages.filter { it.text.isNotBlank() }.map { StoredMessage(it.user, it.text, it.error) }
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) { ChatHistory.save(ctx, snapshot) }
    }

    /** A node that only carries an endpoint is a custom one, so pointing base at a server is enough. */
    val provider: AiProvider get() = CapriAi.provider(
        config?.provider?.takeIf { it.isNotBlank() }
            ?: if (config?.base?.isNotBlank() == true) AiProvider.CUSTOM.id else Store.settings.value.aiProvider
    )

    val model: String get() = (config?.model?.takeIf { it.isNotBlank() } ?: Store.settings.value.aiModels[provider.id].orEmpty()).ifBlank { provider.model }

    /** Firebase's key first, then whatever was saved on this phone. */
    fun key(): String = config?.key?.takeIf { it.isNotBlank() } ?: Store.settings.value.aiKeys[provider.id].orEmpty()

    fun base(): String = config?.base?.takeIf { it.isNotBlank() } ?: Store.settings.value.aiBaseUrl

    /** A custom endpoint needs an address; everyone else needs a key. */
    val ready: Boolean get() = if (provider == AiProvider.CUSTOM) base().isNotBlank() else key().isNotBlank()

    fun greeting(): String = config?.greeting.orEmpty()

    /** Re-reads the Firebase node, for the Retry button on the setup card. */
    fun refresh() = viewModelScope.launch {
        loading = true; problem = null
        config = FirebaseAiConfig.load(getApplication(), force = true)
        loading = false
    }

    /** A key typed on this phone, for running before (or without) the Firebase node. */
    fun saveLocalKey(providerId: String, apiKey: String, modelId: String, baseUrl: String = "") {
        val p = CapriAi.provider(providerId)
        Store.settings.update { s: Settings ->
            s.copy(
                aiProvider = p.id,
                aiKeys = if (apiKey.isBlank()) s.aiKeys - p.id else s.aiKeys + (p.id to apiKey.trim()),
                aiModels = if (modelId.isBlank()) s.aiModels - p.id else s.aiModels + (p.id to modelId.trim()),
                aiBaseUrl = if (p == AiProvider.CUSTOM) baseUrl.trim() else s.aiBaseUrl,
            )
        }
        problem = null
    }

    fun localKey() = Store.settings.value.aiKeys[CapriAi.provider(Store.settings.value.aiProvider).id].orEmpty()

    fun send(text: String) {
        val q = text.trim(); if (q.isEmpty() || busy) return
        val p = provider
        val k = key()
        val s = Store.settings.value
        val m = config?.model?.takeIf { it.isNotBlank() } ?: s.aiModels[p.id].orEmpty()
        val system = config?.system?.takeIf { it.isNotBlank() } ?: SYSTEM
        lastPrompt = q
        messages += ChatMsg(true, q)
        val reply = ChatMsg(false, ""); messages += reply
        busy = true; problem = null
        job = viewModelScope.launch {
            try {
                val turns = messages.take(messages.lastIndex).filter { !it.error && it.text.isNotBlank() }.takeLast(20)
                    .map { CapriAi.Turn(it.user, it.text) }
                val out = CapriAi.stream(p, k, m, base(), system, turns) { t -> reply.text = t }
                reply.text = out.trim()
            } catch (e: CancellationException) {
                if (reply.text.isBlank()) messages.remove(reply) else reply.stopped = true
            } catch (e: Exception) {
                messages.remove(reply)
                messages += ChatMsg(false, (e as? AiError)?.message ?: e.message ?: "Something went wrong.", error = true)
            } finally { busy = false; save() }
        }
    }

    fun stop() { job?.cancel(); job = null; save() }

    fun newChat() { job?.cancel(); job = null; messages.clear(); save() }

    fun retry() { val q = lastPrompt; if (q.isNotEmpty() && !busy) send(q) }
}
