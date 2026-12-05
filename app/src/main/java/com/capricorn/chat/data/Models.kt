package com.capricorn.chat.data

/** A user-created palette (Openmi's Palette Maker output). */
data class CustomPalette(
    val id: String,
    val name: String,
    val primary: Int,
    val style: String = "balanced",
)

data class AppSettings(
    val theme: String = "system", // system | light | dusk | dark | oled
    val paletteId: String = "orion",
    val customPalettes: List<CustomPalette> = emptyList(),
    val appFont: String = "spaceGrotesk",
    val fontScale: Float = 1f,
    val dockStyle: String = "pill", // pill | labels | shapes | vibrant | bar
    val disableAnimations: Boolean = false,
    val selectedModel: String = "",
)

data class UserProfile(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val banned: Boolean = false,
    val role: String = "user",
    val freeTokens: Long = 0,
    val bundleTokens: Long = 0,
    val tokensUsed: Long = 0,
    val createdAt: Long = 0,
) {
    val isAdmin: Boolean get() = role == "admin"
    val totalTokens: Long get() = freeTokens + bundleTokens
}

data class TokenBundle(
    val id: String = "",
    val tokens: Long = 0,
    val remaining: Long = 0,
    val expiresAt: Long = 0,
    val source: String = "manual",
    val grantedAt: Long = 0,
)

data class Conversation(
    val id: String = "",
    val title: String = "New chat",
    val modelId: String = "",
    val updatedAt: Long = 0,
    val messageCount: Int = 0,
    val pinned: Boolean = false,
)

data class Message(
    val id: String = "",
    val role: String = "user", // user | assistant | system
    val text: String = "",
    val modelId: String = "",
    val createdAt: Long = 0,
    val tokens: Long = 0,
    val streaming: Boolean = false,
    val error: Boolean = false,
)

data class ChatModel(
    val id: String = "",
    val name: String = "",
    val provider: String = "openrouter",
    val paidOnly: Boolean = false,
    val contextK: Int = 0,
)

data class PlanBundle(
    val id: String = "",
    val label: String = "",
    val tokens: Long = 0,
    val priceMyr: Double = 0.0,
    val days: Int = 30,
)

data class PlanConfig(
    val starterTokens: Long = 1_000_000L,
    val bundles: List<PlanBundle> = emptyList(),
    val sociabuzzUrl: String = "",
    val maxMessagesPerDay: Int = 0,
)

data class TokenOrder(
    val id: String = "",
    val uid: String = "",
    val email: String = "",
    val planId: String = "",
    val label: String = "",
    val tokens: Long = 0,
    val priceMyr: Double = 0.0,
    val days: Int = 30,
    val status: String = "pending", // pending | submitted | credited | rejected
    val reference: String = "",
    val paymentRef: String = "",
    val createdAt: Long = 0,
) {
    val needsCredit: Boolean get() = status == "pending" || status == "submitted"
}

data class Checkout(val order: TokenOrder, val url: String = "")

data class Announcement(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val active: Boolean = true,
    val createdAt: Long = 0,
)

data class AuditEntry(
    val id: String = "",
    val actor: String = "",
    val action: String = "",
    val target: String = "",
    val detail: String = "",
    val at: Long = 0,
)

data class AdminStats(
    val users: Int = 0,
    val conversations: Int = 0,
    val messages: Int = 0,
    val tokensUsed: Long = 0,
    val banned: Int = 0,
    val admins: Int = 0,
)

/** Global configuration the admin panel writes and every client reads. */
data class GlobalConfig(
    val defaultModelId: String = "",
    val systemPrompt: String = "",
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val models: List<ChatModel> = emptyList(),
    val temperature: Double = 0.7,
    val maxTokens: Int = 1024,
    val signupGrant: Long = 1_000_000L,
    val plans: List<PlanBundle> = DEFAULT_PLANS,
    val sociabuzzUrl: String = "",
)

val DEFAULT_PLANS = listOf(
    PlanBundle("p5", "Starter", 5_000_000L, 15.0, 30),
    PlanBundle("p10", "Plus", 10_000_000L, 25.0, 30),
    PlanBundle("p15", "Pro", 15_000_000L, 35.0, 30),
)

val AI_PROVIDER_PRESETS = listOf(
    "OpenRouter" to "https://openrouter.ai/api/v1",
    "OpenAI" to "https://api.openai.com/v1",
    "Google Gemini" to "https://generativelanguage.googleapis.com/v1beta/openai",
    "Anthropic" to "https://api.anthropic.com/v1",
    "DeepSeek" to "https://api.deepseek.com/v1",
    "Groq" to "https://api.groq.com/openai/v1",
    "Custom" to "",
)

fun formatTokens(n: Long): String = when {
    n >= 1_000_000 -> String.format("%.2fM", n / 1_000_000.0)
    n >= 1_000 -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}
