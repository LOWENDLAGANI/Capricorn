package com.capricorn.chat.data

import android.content.Context
import com.capricorn.chat.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

val DemoMode: Boolean get() = !Backend.ready

/** Firebase bootstrap. Values come from local.properties; empty values put the app in demo mode. */
object Backend {
    @Volatile
    var ready = false
        private set

    var auth: FirebaseAuth? = null
        private set

    var db: FirebaseFirestore? = null
        private set

    fun init(ctx: Context) {
        if (BuildConfig.FB_API_KEY.isBlank() || BuildConfig.FB_PROJECT_ID.isBlank() || BuildConfig.FB_APP_ID.isBlank()) {
            ready = false
            return
        }
        runCatching {
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                val opts = FirebaseOptions.Builder()
                    .setApiKey(BuildConfig.FB_API_KEY)
                    .setApplicationId(BuildConfig.FB_APP_ID)
                    .setProjectId(BuildConfig.FB_PROJECT_ID)
                    .apply {
                        if (BuildConfig.FB_SENDER_ID.isNotBlank()) setGcmSenderId(BuildConfig.FB_SENDER_ID)
                        if (BuildConfig.FB_STORAGE_BUCKET.isNotBlank()) setStorageBucket(BuildConfig.FB_STORAGE_BUCKET)
                    }
                    .build()
                FirebaseApp.initializeApp(ctx, opts)
            }
            auth = FirebaseAuth.getInstance()
            db = FirebaseFirestore.getInstance()
            ready = true
        }.onFailure { ready = false }
    }

    fun functionUrl(name: String): String =
        "https://${BuildConfig.FUNCTIONS_REGION}-${BuildConfig.FB_PROJECT_ID}.cloudfunctions.net/$name"

    // ---- tokens / admin REST helpers ----

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    suspend fun postJson(path: String, body: JSONObject): JSONObject {
        val token = auth?.currentUser?.getIdToken(false)?.await()?.token
            ?: throw IOException("Not signed in")
        val req = Request.Builder()
            .url(functionUrl(path))
            .addHeader("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body.string()
            if (!res.isSuccessful) throw IOException(text.ifBlank { "HTTP ${res.code}" })
            return JSONObject(text.ifBlank { "{}" })
        }
    }
}

private suspend fun com.google.android.gms.tasks.Task<com.google.firebase.auth.GetTokenResult>.await(): com.google.firebase.auth.GetTokenResult =
    kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        addOnCompleteListener { t ->
            if (t.isSuccessful) cont.resumeWith(Result.success(t.result))
            else cont.resumeWith(Result.failure(t.exception ?: IOException("token error")))
        }
    }

private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTask(): T =
    kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        addOnCompleteListener { t ->
            if (t.isSuccessful) cont.resumeWith(Result.success(t.result))
            else cont.resumeWith(Result.failure(t.exception ?: IOException("task error")))
        }
    }

object DemoStore {
    val profile = MutableStateFlow(
        UserProfile(
            uid = "demo",
            email = "demo@capricorn.app",
            displayName = "Demo User",
            freeTokens = 1_000_000,
            bundleTokens = 15_000_000,
            tokensUsed = 128_400,
            createdAt = System.currentTimeMillis(),
        ),
    )
    val conversations = MutableStateFlow(
        listOf(
            Conversation("c1", "Material 3 Expressive ideas", "openrouter/auto", System.currentTimeMillis() - 90_000, 4),
            Conversation("c2", "Draft a product roadmap", "openrouter/auto", System.currentTimeMillis() - 3_600_000, 6),
        ),
    )
    val messages = MutableStateFlow<Map<String, List<Message>>>(
        mapOf(
            "c1" to listOf(
                Message("m1", "user", "What makes a UI feel expressive?", "", System.currentTimeMillis() - 120_000, 0),
                Message(
                    "m2", "assistant",
                    "Expressive interfaces lean on **tonal colour**, generous rounding and spring motion rather than flat grey surfaces.\n\n" +
                        "Three things do most of the work:\n\n" +
                        "1. A wide tonal range from one seed colour\n" +
                        "2. Shape that reacts to touch — press-squash, morphing pills\n" +
                        "3. Motion with personality: damped springs, not linear tweens\n\n" +
                        "```kotlin\nval spec = spring<Float>(dampingRatio = 0.72f)\n```",
                    "openrouter/auto", System.currentTimeMillis() - 119_000, 412,
                ),
            ),
            "c2" to emptyList(),
        ),
    )
    val bundles = MutableStateFlow(
        listOf(
            TokenBundle("b1", 10_000_000, 8_400_000, System.currentTimeMillis() + 12L * 86_400_000, "manual"),
            TokenBundle("b2", 5_000_000, 5_000_000, System.currentTimeMillis() + 27L * 86_400_000, "sociabuzz"),
        ),
    )
    val announcements = MutableStateFlow(
        listOf(Announcement("a1", "Welcome to Capricorn", "Tap the logo 10 times to reach the admin portal.", true, System.currentTimeMillis())),
    )
    val orders = MutableStateFlow<List<TokenOrder>>(emptyList())
}

class Repo(private val ctx: Context) {

    val demo: Boolean get() = !Backend.ready

    // ---------- auth ----------

    fun currentUser() = Backend.auth?.currentUser

    fun signOut() {
        Backend.auth?.signOut()
    }

    suspend fun signIn(email: String, password: String) {
        val auth = Backend.auth ?: throw IOException("Firebase is not configured")
        auth.signInWithEmailAndPassword(email, password).awaitTask()
    }

    suspend fun signUp(email: String, password: String, name: String) {
        val auth = Backend.auth ?: throw IOException("Firebase is not configured")
        val res = auth.createUserWithEmailAndPassword(email, password).awaitTask()
        val uid = res.user?.uid ?: throw IOException("Sign up failed")
        val grant = runCatching {
            Backend.db?.collection("settings")?.document("global")?.get()?.awaitTask()?.getLong("signupGrant")
        }.getOrNull() ?: 1_000_000L
        Backend.db?.collection("users")?.document(uid)?.set(
            mapOf(
                "uid" to uid,
                "email" to email,
                "displayName" to name,
                "role" to "user",
                "banned" to false,
                "freeTokens" to grant,
                "tokensUsed" to 0L,
                "createdAt" to System.currentTimeMillis(),
            ),
        )?.awaitTask()
    }

    // ---------- reads ----------

    fun profile(uid: String): Flow<UserProfile?> {
        if (demo) return DemoStore.profile.map { it }
        val db = Backend.db ?: return MutableStateFlow<UserProfile?>(null)
        return callbackFlow {
            val reg = db.collection("users").document(uid).addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(snap?.toProfile())
            }
            awaitClose { reg.remove() }
        }
    }

    fun conversations(uid: String): Flow<List<Conversation>> {
        if (demo) return DemoStore.conversations.map { it }
        val db = Backend.db ?: return MutableStateFlow(emptyList())
        return callbackFlow {
            val reg = db.collection("conversations")
                .whereEqualTo("ownerUid", uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(100)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents?.mapNotNull { it.toConversation() } ?: emptyList())
                }
            awaitClose { reg.remove() }
        }
    }

    fun messages(convId: String): Flow<List<Message>> {
        if (demo) return DemoStore.messages.map { it[convId] ?: emptyList() }
        val db = Backend.db ?: return MutableStateFlow(emptyList())
        return callbackFlow {
            val reg = db.collection("conversations").document(convId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(300)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents?.map { it.toMessage() } ?: emptyList())
                }
            awaitClose { reg.remove() }
        }
    }

    fun bundles(uid: String): Flow<List<TokenBundle>> {
        if (demo) return DemoStore.bundles.map { it }
        val db = Backend.db ?: return MutableStateFlow(emptyList())
        return callbackFlow {
            val reg = db.collection("users").document(uid).collection("bundles")
                .orderBy("expiresAt", Query.Direction.ASCENDING)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents?.map { it.toBundle() } ?: emptyList())
                }
            awaitClose { reg.remove() }
        }
    }

    fun announcements(): Flow<List<Announcement>> {
        if (demo) return DemoStore.announcements.map { it }
        val db = Backend.db ?: return MutableStateFlow(emptyList())
        return callbackFlow {
            val reg = db.collection("announcements").limit(20).addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(
                    snap?.documents?.map {
                        Announcement(
                            id = it.id,
                            title = it.getString("title").orEmpty(),
                            body = it.getString("body").orEmpty(),
                            active = it.getBoolean("active") ?: true,
                            createdAt = it.getLong("createdAt") ?: 0L,
                        )
                    }?.filter { a -> a.active } ?: emptyList(),
                )
            }
            awaitClose { reg.remove() }
        }
    }

    fun config(): Flow<GlobalConfig> {
        if (demo) return MutableStateFlow(GlobalConfig(models = DEFAULT_MODELS))
        val db = Backend.db ?: return MutableStateFlow(GlobalConfig(models = DEFAULT_MODELS))
        return callbackFlow {
            val reg = db.collection("settings").document("global").addSnapshotListener { snap, err ->
                if (err != null || snap == null || !snap.exists()) {
                    trySend(GlobalConfig(models = DEFAULT_MODELS))
                    return@addSnapshotListener
                }
                trySend(snap.toConfig())
            }
            awaitClose { reg.remove() }
        }
    }

    // ---------- writes ----------

    suspend fun createConversation(uid: String, modelId: String): Conversation {
        if (demo) {
            val c = Conversation("c${System.currentTimeMillis()}", "New chat", modelId, System.currentTimeMillis(), 0)
            DemoStore.conversations.value = listOf(c) + DemoStore.conversations.value
            return c
        }
        val db = Backend.db ?: throw IOException("Firebase is not configured")
        val ref = db.collection("conversations").document()
        ref.set(
            mapOf(
                "ownerUid" to uid,
                "title" to "New chat",
                "modelId" to modelId,
                "messageCount" to 0L,
                "pinned" to false,
                "createdAt" to System.currentTimeMillis(),
                "updatedAt" to System.currentTimeMillis(),
            ),
        ).awaitTask()
        return Conversation(ref.id, "New chat", modelId, System.currentTimeMillis(), 0)
    }

    suspend fun renameConversation(convId: String, title: String) {
        if (demo) {
            DemoStore.conversations.value = DemoStore.conversations.value.map {
                if (it.id == convId) it.copy(title = title) else it
            }
            return
        }
        Backend.db?.collection("conversations")?.document(convId)
            ?.update("title", title)?.awaitTask()
    }

    suspend fun deleteConversation(convId: String) {
        if (demo) {
            DemoStore.conversations.value = DemoStore.conversations.value.filterNot { it.id == convId }
            return
        }
        Backend.db?.collection("conversations")?.document(convId)?.delete()?.awaitTask()
    }

    /**
     * Streams an assistant reply. [onDelta] receives incremental text.
     * Returns the final message plus token usage. Falls back to a local simulation in demo mode.
     */
    suspend fun send(
        convId: String,
        uid: String,
        text: String,
        modelId: String,
        history: List<Message>,
        onDelta: (String) -> Unit,
    ): Message {
        if (demo) return demoSend(text, modelId, onDelta)

        val token = Backend.auth?.currentUser?.getIdToken(true)?.await()?.token
            ?: throw IOException("Not signed in")

        val body = JSONObject().apply {
            put("conversationId", convId)
            put("message", text)
            put("modelId", modelId)
            put("history", JSONArray().apply {
                history.takeLast(10).forEach {
                    put(JSONObject().put("role", it.role).put("content", it.text))
                }
            })
        }

        val req = Request.Builder()
            .url(Backend.functionUrl("chat"))
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "text/event-stream")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()

        var full = StringBuilder()
        var tokens = 0L

        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val err = res.body.string()
                throw IOException(err.ifBlank { "Server error ${res.code}" })
            }
            val source = res.body.source()
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val payload = line.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                if (payload == "[DONE]") break
                val o = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                if (o.has("error")) throw IOException(o.optString("error"))
                val delta = o.optString("delta", "")
                if (delta.isNotEmpty()) {
                    full.append(delta)
                    onDelta(delta)
                }
                if (o.optBoolean("done", false)) {
                    tokens = o.optJSONObject("usage")?.optLong("tokens", 0L) ?: 0L
                    break
                }
            }
        }

        return Message(
            id = "local${System.currentTimeMillis()}",
            role = "assistant",
            text = full.toString(),
            modelId = modelId,
            createdAt = System.currentTimeMillis(),
            tokens = tokens,
        )
    }

    private suspend fun demoSend(text: String, modelId: String, onDelta: (String) -> Unit): Message {
        val reply = buildString {
            append("**(Demo mode)** Firebase isn't configured yet, so this is a local reply.\n\n")
            append("You said: _").append(text.take(160)).append("_\n\n")
            append("Once `local.properties` has your Firebase values and the `chat` function is deployed, ")
            append("this message streams from your configured model (`")
            append(modelId.ifBlank { "openrouter/auto" })
            append("`) and token usage is charged FIFO against your bundles.\n\n")
            append("```json\n{ \"conversationId\": \"").append("demo").append("\", \"stream\": true }\n```")
        }
        reply.chunked(12).forEach { chunk ->
            onDelta(chunk)
            kotlinx.coroutines.delay(18)
        }
        return Message(
            id = "demo${System.currentTimeMillis()}",
            role = "assistant",
            text = reply,
            modelId = modelId,
            createdAt = System.currentTimeMillis(),
            tokens = (reply.length / 4).toLong(),
        )
    }

    suspend fun addMessage(convId: String, role: String, text: String, modelId: String, tokens: Long = 0L) {
        val now = System.currentTimeMillis()
        if (demo) {
            val list = DemoStore.messages.value[convId].orEmpty() + Message(
                id = "m$now", role = role, text = text, modelId = modelId, createdAt = now, tokens = tokens,
            )
            DemoStore.messages.value = DemoStore.messages.value + (convId to list)
            DemoStore.conversations.value = DemoStore.conversations.value.map {
                if (it.id == convId) it.copy(updatedAt = now, messageCount = list.size) else it
            }
            return
        }
        val db = Backend.db ?: return
        val ref = db.collection("conversations").document(convId)
        val batch = db.batch()
        batch.set(
            ref.collection("messages").document(),
            mapOf(
                "role" to role,
                "text" to text,
                "modelId" to modelId,
                "createdAt" to now,
                "tokens" to tokens,
            ),
        )
        batch.update(
            ref,
            "updatedAt", now,
            "messageCount", com.google.firebase.firestore.FieldValue.increment(1),
        )
        batch.commit().awaitTask()
    }

    /** Sets the conversation title from the first user message. */
    suspend fun maybeTitle(convId: String, text: String) {
        val title = text.replace("\n", " ").trim().take(42)
        if (title.isEmpty()) return
        if (demo) {
            DemoStore.conversations.value = DemoStore.conversations.value.map {
                if (it.id == convId && it.title == "New chat") it.copy(title = title) else it
            }
            return
        }
        val db = Backend.db ?: return
        val ref = db.collection("conversations").document(convId)
        val snap = ref.get().awaitTask()
        if ((snap.getString("title") ?: "New chat") == "New chat") {
            ref.update("title", title).awaitTask()
        }
    }

    // ---------- admin ----------

    suspend fun auditLog(): List<AuditEntry> {
        if (demo) return emptyList()
        val db = Backend.db ?: return emptyList()
        val snap = runCatching {
            db.collection("audit").orderBy("at", Query.Direction.DESCENDING).limit(40).get().awaitTask()
        }.getOrNull() ?: return emptyList()
        return snap.documents.map {
            AuditEntry(
                id = it.id,
                actor = it.getString("actor").orEmpty(),
                action = it.getString("action").orEmpty(),
                target = it.getString("target").orEmpty(),
                detail = it.getString("detail").orEmpty(),
                at = it.getLong("at") ?: 0L,
            )
        }
    }

    suspend fun saveAnnouncement(a: Announcement) {
        if (demo) return
        val db = Backend.db ?: return
        val doc = if (a.id.isBlank()) db.collection("announcements").document() else db.collection("announcements").document(a.id)
        doc.set(
            mapOf(
                "title" to a.title,
                "body" to a.body,
                "active" to a.active,
                "createdAt" to (if (a.createdAt > 0) a.createdAt else System.currentTimeMillis()),
            ),
        ).awaitTask()
    }

    suspend fun deleteAnnouncement(id: String) {
        if (demo) return
        Backend.db?.collection("announcements")?.document(id)?.delete()?.awaitTask()
    }

    suspend fun saveGlobal(patch: Map<String, Any?>) {
        if (demo) return
        Backend.db?.collection("settings")?.document("global")?.set(patch, com.google.firebase.firestore.SetOptions.merge())?.awaitTask()
    }

    /** Cached after unlock: the admin API checks the passphrase on every call. */
    private var adminPassphrase: String? = null

    suspend fun adminUnlock(passphrase: String): Boolean {
        if (demo) {
            if (passphrase != "demo") return false
            adminPassphrase = passphrase
            return true
        }
        return runCatching {
            Backend.postJson("admin", JSONObject().put("action", "unlock").put("passphrase", passphrase))
                .optBoolean("ok", false)
        }.getOrDefault(false).also { ok -> if (ok) adminPassphrase = passphrase }
    }

    private fun adminBody(action: String, payload: JSONObject): JSONObject {
        val body = JSONObject().put("action", action)
        payload.keys().forEach { k -> body.put(k, payload.get(k)) }
        adminPassphrase?.let { body.put("passphrase", it) }
        return body
    }

    suspend fun admin(action: String, payload: JSONObject, function: String = "admin"): JSONObject {
        if (demo) return JSONObject().put("ok", true).put("demo", true)
        return Backend.postJson(function, adminBody(action, payload))
    }

    // ---------- bundles: order, pay reference, credit ----------

    /** Opens an order for [plan] and returns it with the checkout URL to send the buyer to. */
    suspend fun createOrder(plan: PlanBundle): Checkout {
        if (demo) return demoOrder(plan)
        val o = Backend.postJson("billing", JSONObject().put("action", "create").put("planId", plan.id))
        return Checkout(
            order = o.getJSONObject("order").toOrder(),
            url = o.optString("checkoutUrl", ""),
        )
    }

    /** Records the payment reference the buyer got from the checkout provider. */
    suspend fun claimOrder(orderId: String, paymentRef: String): TokenOrder {
        if (demo) {
            val updated = DemoStore.orders.value.map {
                if (it.id == orderId) it.copy(status = "submitted", paymentRef = paymentRef) else it
            }
            DemoStore.orders.value = updated
            return updated.first { it.id == orderId }
        }
        val o = Backend.postJson(
            "billing",
            JSONObject().put("action", "claim").put("orderId", orderId).put("paymentRef", paymentRef),
        )
        return o.getJSONObject("order").toOrder()
    }

    suspend fun myOrders(): List<TokenOrder> {
        if (demo) return DemoStore.orders.value
        val o = Backend.postJson("billing", JSONObject().put("action", "mine"))
        val arr = o.optJSONArray("orders") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it).toOrder() }
    }

    /** Orders waiting for verification, with the buyer they belong to. */
    suspend fun adminOrders(): List<TokenOrder> {
        if (demo) return DemoStore.orders.value.filter { it.needsCredit }
        val o = admin("orders", JSONObject(), function = "billing")
        val arr = o.optJSONArray("orders") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it).toOrder() }
    }

    /** Credits an order: the function writes the bundle and the balance atomically. */
    suspend fun creditOrder(orderId: String): Boolean {
        if (demo) {
            val plan = DemoStore.orders.value.firstOrNull { it.id == orderId } ?: return false
            DemoStore.orders.value = DemoStore.orders.value.map {
                if (it.id == orderId) it.copy(status = "credited") else it
            }
            addDemoBundle(plan)
            return true
        }
        return admin("fulfil", JSONObject().put("orderId", orderId), function = "billing")
            .optBoolean("ok", false)
    }

    suspend fun rejectOrder(orderId: String): Boolean {
        if (demo) {
            DemoStore.orders.value = DemoStore.orders.value.map {
                if (it.id == orderId) it.copy(status = "rejected") else it
            }
            return true
        }
        return admin("reject", JSONObject().put("orderId", orderId), function = "billing")
            .optBoolean("ok", false)
    }

    /** Demo mode has no checkout provider, so a purchase is credited immediately. */
    private fun demoOrder(plan: PlanBundle): Checkout {
        val now = System.currentTimeMillis()
        val order = TokenOrder(
            id = "o$now",
            planId = plan.id,
            label = plan.label,
            tokens = plan.tokens,
            priceMyr = plan.priceMyr,
            days = plan.days,
            status = "credited",
            reference = "DEMO-${now % 100000}",
            createdAt = now,
        )
        DemoStore.orders.value = listOf(order) + DemoStore.orders.value
        addDemoBundle(order)
        return Checkout(order, "")
    }

    private fun addDemoBundle(order: TokenOrder) {
        val now = System.currentTimeMillis()
        DemoStore.bundles.value = DemoStore.bundles.value + TokenBundle(
            id = "b${order.id}",
            tokens = order.tokens,
            remaining = order.tokens,
            expiresAt = now + order.days * 86_400_000L,
            source = "sociabuzz",
            grantedAt = now,
        )
        DemoStore.profile.value = DemoStore.profile.value.let { it.copy(bundleTokens = it.bundleTokens + order.tokens) }
    }

    suspend fun adminStats(): AdminStats {
        if (demo) return AdminStats(128, 46, 612, 1_284_000, 2, 1)
        val o = admin("stats", JSONObject())
        return AdminStats(
            users = o.optInt("users"),
            conversations = o.optInt("conversations"),
            messages = o.optInt("messages"),
            tokensUsed = o.optLong("tokensUsed"),
            banned = o.optInt("banned"),
            admins = o.optInt("admins"),
        )
    }

    suspend fun adminUsers(search: String): List<UserProfile> {
        if (demo) return listOf(DemoStore.profile.value)
        val o = admin("users", JSONObject().put("search", search))
        val arr = o.optJSONArray("users") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val u = arr.getJSONObject(i)
            UserProfile(
                uid = u.optString("uid"),
                email = u.optString("email"),
                displayName = u.optString("displayName"),
                banned = u.optBoolean("banned"),
                role = u.optString("role", "user"),
                freeTokens = u.optLong("freeTokens"),
                tokensUsed = u.optLong("tokensUsed"),
            )
        }
    }
}

val DEFAULT_MODELS = listOf(
    ChatModel("openrouter/auto", "Auto (OpenRouter)", "openrouter", false, 200),
    ChatModel("openai/gpt-4o-mini", "GPT-4o mini", "openai", false, 128),
    ChatModel("google/gemini-2.0-flash", "Gemini Flash", "google", false, 1000),
    ChatModel("anthropic/claude-3.5-sonnet", "Claude 3.5 Sonnet", "anthropic", true, 200),
    ChatModel("deepseek/deepseek-chat", "DeepSeek Chat", "deepseek", false, 64),
)

// ---------- mappers ----------

private fun DocumentSnapshot.toProfile(): UserProfile = UserProfile(
    uid = id,
    email = getString("email").orEmpty(),
    displayName = getString("displayName").orEmpty(),
    banned = getBoolean("banned") ?: false,
    role = getString("role") ?: "user",
    freeTokens = getLong("freeTokens") ?: 0L,
    bundleTokens = getLong("bundleTokens") ?: 0L,
    tokensUsed = getLong("tokensUsed") ?: 0L,
    createdAt = getLong("createdAt") ?: 0L,
)

private fun DocumentSnapshot.toConversation(): Conversation? {
    if (!exists()) return null
    return Conversation(
        id = id,
        title = getString("title") ?: "New chat",
        modelId = getString("modelId").orEmpty(),
        updatedAt = getLong("updatedAt") ?: 0L,
        messageCount = (getLong("messageCount") ?: 0L).toInt(),
        pinned = getBoolean("pinned") ?: false,
    )
}

private fun DocumentSnapshot.toMessage(): Message = Message(
    id = id,
    role = getString("role") ?: "user",
    text = getString("text").orEmpty(),
    modelId = getString("modelId").orEmpty(),
    createdAt = getLong("createdAt") ?: 0L,
    tokens = getLong("tokens") ?: 0L,
    error = getBoolean("error") ?: false,
)

private fun JSONObject.toOrder(): TokenOrder = TokenOrder(
    id = optString("id"),
    uid = optString("uid"),
    email = optString("email"),
    planId = optString("planId"),
    label = optString("label"),
    tokens = optLong("tokens"),
    priceMyr = optDouble("priceMyr", 0.0),
    days = optInt("days", 30),
    status = optString("status", "pending"),
    reference = optString("reference"),
    paymentRef = optString("paymentRef"),
    createdAt = optLong("createdAt"),
)

private fun DocumentSnapshot.toBundle(): TokenBundle = TokenBundle(
    id = id,
    tokens = getLong("tokens") ?: 0L,
    remaining = getLong("remaining") ?: 0L,
    expiresAt = getLong("expiresAt") ?: 0L,
    source = getString("source") ?: "manual",
    grantedAt = getLong("grantedAt") ?: 0L,
)

private fun DocumentSnapshot.toConfig(): GlobalConfig {
    val models = mutableListOf<ChatModel>()
    get("models")?.let { raw ->
        if (raw is List<*>) {
            raw.forEach { item ->
                if (item is Map<*, *>) {
                    models += ChatModel(
                        id = item["id"] as? String ?: "",
                        name = item["name"] as? String ?: "",
                        provider = item["provider"] as? String ?: "openrouter",
                        paidOnly = item["paidOnly"] as? Boolean ?: false,
                        contextK = (item["contextK"] as? Number)?.toInt() ?: 0,
                    )
                }
            }
        }
    }
    val plans = mutableListOf<PlanBundle>()
    get("plans")?.let { raw ->
        if (raw is List<*>) {
            raw.forEach { item ->
                if (item is Map<*, *>) {
                    plans += PlanBundle(
                        id = item["id"] as? String ?: "",
                        label = item["label"] as? String ?: "",
                        tokens = (item["tokens"] as? Number)?.toLong() ?: 0L,
                        priceMyr = (item["priceMyr"] as? Number)?.toDouble() ?: 0.0,
                        days = (item["days"] as? Number)?.toInt() ?: 30,
                    )
                }
            }
        }
    }
    return GlobalConfig(
        plans = plans.ifEmpty { DEFAULT_PLANS },
        sociabuzzUrl = getString("sociabuzzUrl") ?: "",
        defaultModelId = getString("defaultModelId") ?: "",
        systemPrompt = getString("systemPrompt") ?: "",
        baseUrl = getString("baseUrl") ?: "https://openrouter.ai/api/v1",
        models = models.ifEmpty { DEFAULT_MODELS },
        temperature = getDouble("temperature") ?: 0.7,
        maxTokens = (getLong("maxTokens") ?: 1024L).toInt(),
        signupGrant = getLong("signupGrant") ?: 1_000_000L,
    )
}
