// Theme system ported from Openmi-Android's ui/Theme.kt: Light / Dusk / Dark / OLED modes,
// Google-font loading with an on-disk cache, global font scaling and expressive spring motion.
package com.capricorn.chat.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.capricorn.chat.data.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

val Safe = androidx.compose.ui.graphics.Color(0xFF10B981)
val Caution = androidx.compose.ui.graphics.Color(0xFFF59E0B)

val APP_FONTS: List<Pair<String, String>> = listOf(
    "spaceGrotesk" to "Space Grotesk",
    "outfit" to "Outfit",
    "plusJakarta" to "Plus Jakarta Sans",
    "inter" to "Inter",
    "dmSans" to "DM Sans",
    "manrope" to "Manrope",
    "poppins" to "Poppins",
    "rubik" to "Rubik",
    "nunitoSans" to "Nunito Sans",
    "jetbrains" to "JetBrains Mono",
    "systemDefault" to "System Default",
)

object Fonts {
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private val weights = listOf(400, 500, 600, 700)

    // An old UA makes Google Fonts serve TTF (Android cannot load woff/woff2).
    private const val UA =
        "Mozilla/5.0 (Linux; U; Android 2.3.7; en-us; Nexus One Build/FRF91) AppleWebKit/533.1"

    private fun family(files: List<Pair<Int, File>>): FontFamily =
        FontFamily(files.map { (w, f) -> Font(f, FontWeight(w)) })

    fun cached(ctx: Context, id: String): FontFamily? = when (id) {
        "systemDefault" -> FontFamily.Default
        else -> weights.map { it to File(ctx.filesDir, "fonts/${id}_$it.ttf") }
            .takeIf { l -> l.all { it.second.length() > 0 } }
            ?.let(::family)
    }

    suspend fun load(ctx: Context, id: String): FontFamily? = withContext(Dispatchers.IO) {
        runCatching {
            if (id == "systemDefault") return@runCatching FontFamily.Default
            val name = APP_FONTS.firstOrNull { it.first == id }?.second ?: return@runCatching null
            val dir = File(ctx.filesDir, "fonts").apply { mkdirs() }
            val existing = weights.map { it to File(dir, "${id}_$it.ttf") }
            if (existing.all { it.second.length() > 0 }) return@runCatching family(existing)

            val cssUrl =
                "https://fonts.googleapis.com/css2?family=${name.replace(" ", "+")}:wght@${weights.joinToString(";")}"
            val css = http.newCall(
                Request.Builder().url(cssUrl).header("User-Agent", UA).build(),
            ).execute().use { it.body.string() }

            val urls = Regex("""font-weight:\s*(\d+);[\s\S]*?url\((https://[^)]+\.ttf)\)""")
                .findAll(css)
                .associate { it.groupValues[1].toInt() to it.groupValues[2] }

            val got = weights.mapNotNull { w ->
                val u = urls[w] ?: return@mapNotNull null
                val f = File(dir, "${id}_$w.ttf")
                if (f.length() == 0L) {
                    http.newCall(Request.Builder().url(u).header("User-Agent", UA).build())
                        .execute().use { r ->
                            r.body.byteStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                        }
                }
                w to f
            }
            got.takeIf { it.isNotEmpty() }?.let(::family)
        }.getOrNull()
    }
}

val LocalFontScale = compositionLocalOf { 1f }

/** Spring specs replacing Material 3's MotionScheme; [instant] implements "reduce motion". */
class ExpressiveMotion(private val instant: Boolean = false) {
    fun <T> spatial(): FiniteAnimationSpec<T> =
        if (instant) snap() else spring(dampingRatio = .72f, stiffness = Spring.StiffnessLow)

    fun <T> fastSpatial(): FiniteAnimationSpec<T> =
        if (instant) snap() else spring(dampingRatio = .8f, stiffness = Spring.StiffnessMedium)

    fun effects(): FiniteAnimationSpec<Float> =
        if (instant) snap() else tween(180, easing = FastOutSlowInEasing)
}

val LocalMotion = compositionLocalOf { ExpressiveMotion() }

private fun TextStyle.f(ff: FontFamily?, scale: Float = 1f): TextStyle {
    var out = if (ff == null) this else copy(fontFamily = ff)
    if (scale != 1f) {
        val fs = out.fontSize
        val lh = out.lineHeight
        out = out.copy(
            fontSize = if (fs.type == TextUnitType.Sp) fs * scale else fs,
            lineHeight = if (lh.type == TextUnitType.Sp) lh * scale else lh,
        )
    }
    return out
}

private fun buildTypography(ff: FontFamily?, scale: Float = 1f) = Typography().run {
    Typography(
        displayLarge = displayLarge.f(ff, scale),
        displayMedium = displayMedium.f(ff, scale),
        displaySmall = displaySmall.f(ff, scale),
        headlineLarge = headlineLarge.f(ff, scale),
        headlineMedium = headlineMedium.f(ff, scale),
        headlineSmall = headlineSmall.f(ff, scale),
        titleLarge = titleLarge.f(ff, scale),
        titleMedium = titleMedium.f(ff, scale),
        titleSmall = titleSmall.f(ff, scale),
        bodyLarge = bodyLarge.f(ff, scale),
        bodyMedium = bodyMedium.f(ff, scale),
        bodySmall = bodySmall.f(ff, scale),
        labelLarge = labelLarge.f(ff, scale),
        labelMedium = labelMedium.f(ff, scale),
        labelSmall = labelSmall.f(ff, scale),
    )
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CapricornTheme(s: AppSettings, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val theme = if (s.theme == "system") {
        if (isSystemInDarkTheme()) "dark" else "light"
    } else {
        s.theme
    }
    val colors = remember(theme, s.paletteId, s.customPalettes) {
        palette(s.paletteId, s.customPalettes).scheme(theme)
    }
    val first = remember(s.appFont) { Fonts.cached(ctx, s.appFont) }
    val ff by produceState(first, s.appFont) { value = Fonts.load(ctx, s.appFont) }
    val fontScale = (s.fontScale.takeIf { it.isFinite() } ?: 1f).coerceIn(.80f, 1.35f)
    val type = remember(ff, fontScale) { buildTypography(ff, fontScale) }
    val motion = remember(s.disableAnimations) { ExpressiveMotion(s.disableAnimations) }

    val view = LocalView.current
    val light = theme == "light"
    if (!view.isInEditMode) {
        SideEffect {
            (view.context as? Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
        }
    }

    CompositionLocalProvider(LocalFontScale provides fontScale, LocalMotion provides motion) {
        MaterialTheme(colorScheme = colors, typography = type, shapes = AppShapes, content = content)
    }
}
