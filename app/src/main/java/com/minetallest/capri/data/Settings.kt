package com.minetallest.capri.data

import android.content.Context
import androidx.core.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; isLenient = true; encodeDefaults = true }

object Device {
    @Volatile var isTv = false
    @Volatile var lowEnd = false
}

/** A font file the user imported, referenced by [Settings.appFont] as "custom:<id>". */
@Serializable data class CustomFont(val id: String, val name: String, val fileName: String, val mimeType: String, val path: String, val addedAt: Long)

/** Everything the app remembers across launches: its look, and the AI setup used when Firebase has none. */
@Serializable data class Settings(
    /** light, dark, dusk, oled or system. */
    val theme: String = "light",
    val palette: String = "capri",
    val appFont: String = "spaceGrotesk",
    val fontScale: Float = 1f,
    val customFonts: List<CustomFont> = emptyList(),
    val isOled: Boolean = false,
    val materialYouEnabled: Boolean = false,
    /** Every M3 and app motion token snaps. */
    val disableAnimations: Boolean = false,
    /** auto, lite, balanced or boost. Auto is Lite on low-end phones, Balanced elsewhere. */
    val perfMode: String = "auto",
    /** Status bar hidden while the app is open; a swipe from the top peeks it. */
    val immersive: Boolean = true,
    /** A key saved on this phone, by provider id. A key from Firebase wins over it. */
    val aiProvider: String = "aimlapi",
    val aiKeys: Map<String, String> = emptyMap(),
    val aiModels: Map<String, String> = emptyMap(),
    val aiBaseUrl: String = "",
) {
    val perf get() = if (perfMode == "auto") (if (Device.lowEnd) "lite" else "balanced") else perfMode
    /** Endless decorative motion (turning shapes, pulses) stops in Lite and with animations off. */
    val calm get() = disableAnimations || perf == "lite"
}

object Defaults {
    val FONTS = listOf(
        "spaceGrotesk" to "Space Grotesk", "inter" to "Inter", "poppins" to "Poppins", "manrope" to "Manrope", "outfit" to "Outfit",
        "dmSans" to "DM Sans", "plusJakartaSans" to "Plus Jakarta Sans", "rubik" to "Rubik", "nunitoSans" to "Nunito Sans",
        "publicSans" to "Public Sans", "systemDefault" to "System Default",
    )
}

/** A JSON file behind a StateFlow: read once, written 250ms after the last change. */
class Persisted<T>(file: File, private val serializer: KSerializer<T>, default: T, scope: CoroutineScope) {
    private val atomic = AtomicFile(file)
    val flow = MutableStateFlow(runCatching { json.decodeFromString(serializer, atomic.readFully().decodeToString()) }.getOrDefault(default))
    val value: T get() = flow.value
    fun update(fn: (T) -> T) = flow.update(fn)

    /** Writes now, for shutdown: the process may die before the debounced write lands. */
    fun save(state: T = value) = synchronized(atomic) {
        val text = json.encodeToString(serializer, state)
        if (text == written) return@synchronized
        val out = atomic.startWrite()
        runCatching { out.write(text.toByteArray()); atomic.finishWrite(out); written = text }.onFailure { atomic.failWrite(out) }
    }
    private var written: String? = null

    init {
        @OptIn(FlowPreview::class)
        scope.launch(Dispatchers.IO) { flow.drop(1).debounce(250).collect { save(it) } }
    }
}

/** Process-wide settings, readable from any layer without a Context. */
object Store {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var settings: Persisted<Settings>
    fun init(ctx: Context) {
        if (::settings.isInitialized) return
        settings = Persisted(File(ctx.filesDir, "settings.json"), Settings.serializer(), Settings(), scope)
    }
    fun flush() { if (::settings.isInitialized) scope.launch { runCatching { settings.save() } } }
}
