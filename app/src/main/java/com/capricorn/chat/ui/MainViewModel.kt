package com.capricorn.chat.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.capricorn.chat.data.AdminStats
import com.capricorn.chat.data.Announcement
import com.capricorn.chat.data.AppSettings
import com.capricorn.chat.data.Backend
import com.capricorn.chat.data.Conversation
import com.capricorn.chat.data.CustomPalette
import com.capricorn.chat.data.DEFAULT_MODELS
import com.capricorn.chat.data.GlobalConfig
import com.capricorn.chat.data.Message
import com.capricorn.chat.data.Prefs
import com.capricorn.chat.data.Repo
import com.capricorn.chat.data.TokenBundle
import com.capricorn.chat.data.TokenOrder
import com.capricorn.chat.data.UserProfile
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainViewModel(app: Context) : ViewModel() {

    private val prefs = Prefs(app)
    val repo = Repo(app)
    val configured: Boolean = !repo.demo

    private val _authUser = MutableStateFlow(Backend.auth?.currentUser)
    val authUser: StateFlow<FirebaseUser?> = _authUser.asStateFlow()

    private val _settings = MutableStateFlow(prefs.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _user = MutableStateFlow<UserProfile?>(null)
    val user: StateFlow<UserProfile?> = _user.asStateFlow()

    private val _convos = MutableStateFlow<List<Conversation>>(emptyList())
    val convos: StateFlow<List<Conversation>> = _convos.asStateFlow()

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _bundles = MutableStateFlow<List<TokenBundle>>(emptyList())
    val bundles: StateFlow<List<TokenBundle>> = _bundles.asStateFlow()

    private val _announcements = MutableStateFlow<List<Announcement>>(emptyList())
    val announcements: StateFlow<List<Announcement>> = _announcements.asStateFlow()

    private val _config = MutableStateFlow(GlobalConfig(models = DEFAULT_MODELS))
    val config: StateFlow<GlobalConfig> = _config.asStateFlow()

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private val _streamingText = MutableStateFlow<String?>(null)
    val streamingText: StateFlow<String?> = _streamingText.asStateFlow()

    private val _snack = MutableStateFlow<String?>(null)
    val snack: StateFlow<String?> = _snack.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    // admin
    private val _adminUnlocked = MutableStateFlow(false)
    val adminUnlocked: StateFlow<Boolean> = _adminUnlocked.asStateFlow()

    private val _adminStats = MutableStateFlow<AdminStats?>(null)
    val adminStats: StateFlow<AdminStats?> = _adminStats.asStateFlow()

    private val _adminUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val adminUsers: StateFlow<List<UserProfile>> = _adminUsers.asStateFlow()

    private val _adminOrders = MutableStateFlow<List<TokenOrder>>(emptyList())
    val adminOrders: StateFlow<List<TokenOrder>> = _adminOrders.asStateFlow()

    private var autoPicked = false

    val uid: String get() = _authUser.value?.uid ?: "demo"

    init {
        if (configured) {
            Backend.auth?.addAuthStateListener { _authUser.value = it.currentUser }
        }
        viewModelScope.launch {
            _authUser.collectLatest { u ->
                val id = u?.uid ?: "demo"
                launch { repo.profile(id).collect { _user.value = it } }
                launch { repo.conversations(id).collect { list ->
                    _convos.value = list
                    if (!autoPicked && list.isNotEmpty()) {
                        autoPicked = true
                        if (_activeId.value == null) _activeId.value = list.first().id
                    }
                } }
                launch { repo.bundles(id).collect { _bundles.value = it } }
            }
        }
        viewModelScope.launch { repo.announcements().collect { _announcements.value = it } }
        viewModelScope.launch { repo.config().collect { _config.value = it } }
        viewModelScope.launch {
            _activeId.collectLatest { id ->
                if (id == null) {
                    _messages.value = emptyList()
                } else {
                    repo.messages(id).collect { _messages.value = it }
                }
            }
        }
    }

    // ---------- settings ----------

    fun updateSettings(block: (AppSettings) -> AppSettings) {
        val next = block(_settings.value)
        _settings.value = next
        prefs.save(next)
    }

    fun setPalette(id: String) = updateSettings { it.copy(paletteId = id) }
    fun setTheme(mode: String) = updateSettings { it.copy(theme = mode) }
    fun setDock(id: String) = updateSettings { it.copy(dockStyle = id) }

    fun saveCustomPalette(p: CustomPalette) = updateSettings {
        it.copy(paletteId = p.id, customPalettes = it.customPalettes.filterNot { c -> c.id == p.id } + p)
    }

    fun removeCustomPalette(id: String) = updateSettings {
        it.copy(
            customPalettes = it.customPalettes.filterNot { c -> c.id == id },
            paletteId = if (it.paletteId == id) "orion" else it.paletteId,
        )
    }

    // ---------- chat ----------

    fun clearSnack() {
        _snack.value = null
    }

    fun toast(message: String) {
        _snack.value = message
    }

    fun selectConversation(id: String?) {
        _activeId.value = id
    }

    fun newChat() {
        _activeId.value = null
        _messages.value = emptyList()
    }

    fun activeModel(): String = _settings.value.selectedModel
        .ifBlank { _config.value.defaultModelId }
        .ifBlank { _config.value.models.firstOrNull()?.id ?: "openrouter/auto" }

    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || _streamingText.value != null) return
        val model = activeModel()
        viewModelScope.launch {
            try {
                var convId = _activeId.value
                if (convId == null) {
                    val c = repo.createConversation(uid, model)
                    convId = c.id
                    _activeId.value = c.id
                }
                repo.addMessage(convId, "user", t, model)
                repo.maybeTitle(convId, t)
                _streamingText.value = ""
                val history = _messages.value
                val fin = repo.send(convId, uid, t, model, history) { d ->
                    _streamingText.value = (_streamingText.value ?: "") + d
                }
                if (repo.demo) repo.addMessage(convId, "assistant", fin.text, model, fin.tokens)
                _streamingText.value = null
            } catch (e: Exception) {
                _streamingText.value = null
                _snack.value = e.message?.take(160) ?: "Request failed"
            }
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            runCatching { repo.deleteConversation(id) }
                .onFailure { _snack.value = it.message ?: "Delete failed" }
            if (_activeId.value == id) _activeId.value = null
        }
    }

    fun renameConversation(id: String, title: String) {
        viewModelScope.launch { runCatching { repo.renameConversation(id, title) } }
    }

    // ---------- auth ----------

    fun signIn(email: String, password: String) {
        _busy.value = true
        viewModelScope.launch {
            runCatching { repo.signIn(email, password) }
                .onFailure { _snack.value = it.message ?: "Sign in failed" }
            _busy.value = false
        }
    }

    fun signUp(email: String, password: String, name: String) {
        _busy.value = true
        viewModelScope.launch {
            runCatching { repo.signUp(email, password, name) }
                .onFailure { _snack.value = it.message ?: "Sign up failed" }
            _busy.value = false
        }
    }

    fun signOut() {
        repo.signOut()
        _adminUnlocked.value = false
        autoPicked = false
        newChat()
    }

    // ---------- admin ----------

    fun unlockAdmin(passphrase: String, onResult: (Boolean) -> Unit) {
        _busy.value = true
        viewModelScope.launch {
            val ok = runCatching { repo.adminUnlock(passphrase) }.getOrDefault(false)
            _adminUnlocked.value = ok
            if (ok) loadAdmin()
            _busy.value = false
            onResult(ok)
        }
    }

    fun lockAdmin() {
        _adminUnlocked.value = false
        _adminUsers.value = emptyList()
        _adminStats.value = null
        _adminOrders.value = emptyList()
    }

    fun loadAdmin() {
        viewModelScope.launch {
            runCatching { repo.adminStats() }
                .onSuccess { _adminStats.value = it }
                .onFailure { _snack.value = it.message ?: "Admin request failed" }
            runCatching { repo.adminUsers("") }
                .onSuccess { _adminUsers.value = it }
                .onFailure { _snack.value = it.message ?: "Admin request failed" }
            runCatching { repo.adminOrders() }
                .onSuccess { _adminOrders.value = it }
                .onFailure { _snack.value = it.message ?: "Admin request failed" }
        }
    }

    fun searchUsers(q: String) {
        viewModelScope.launch {
            runCatching { repo.adminUsers(q) }
                .onSuccess { _adminUsers.value = it }
                .onFailure { _snack.value = it.message ?: "Search failed" }
        }
    }

    fun adminAction(action: String, payload: JSONObject, message: String? = null) {
        viewModelScope.launch {
            runCatching { repo.admin(action, payload) }
                .onSuccess {
                    if (message != null) _snack.value = message
                    loadAdmin()
                }
                .onFailure { _snack.value = it.message?.take(160) ?: "Admin action failed" }
        }
    }

    /** Verifies a pending bundle order and credits its tokens to the buyer. */
    fun creditOrder(orderId: String) {
        viewModelScope.launch {
            runCatching { repo.creditOrder(orderId) }
                .onSuccess {
                    _snack.value = "Bundle credited"
                    loadAdmin()
                }
                .onFailure { _snack.value = it.message?.take(160) ?: "Could not credit the order" }
        }
    }

    fun rejectOrder(orderId: String) {
        viewModelScope.launch {
            runCatching { repo.rejectOrder(orderId) }
                .onSuccess {
                    _snack.value = "Order rejected"
                    loadAdmin()
                }
                .onFailure { _snack.value = it.message?.take(160) ?: "Could not reject the order" }
        }
    }
}

class VmFactory(private val app: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(app) as T
}
