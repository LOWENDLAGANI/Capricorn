package com.minetallest.capri

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Surface
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.minetallest.capri.data.Device
import com.minetallest.capri.ui.ChatRoot
import com.minetallest.capri.ui.ChatViewModel
import com.minetallest.capri.data.Store
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CapriActivity : ComponentActivity() {
    private val vm: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        Store.init(applicationContext)
        installSplashScreen().run {
            // Hold the splash only while the first Firebase read is in flight (capped), so the app never opens on a spinner.
            val t0 = SystemClock.uptimeMillis()
            setKeepOnScreenCondition { vm.loading && SystemClock.uptimeMillis() - t0 < 1200 }
            setOnExitAnimationListener { p ->
                val emphasized = PathInterpolator(.3f, 0f, .8f, .15f) // M3 emphasized accelerate
                runCatching { p.iconView.animate().scaleX(1.6f).scaleY(1.6f).setInterpolator(emphasized).setDuration(320).start() }
                p.view.animate().alpha(0f).setInterpolator(emphasized).setDuration(320).withEndAction(p::remove).start()
            }
        }
        // Fully transparent bars on every Android version: the app paints behind both and pads with insets.
        val clear = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        if (Build.VERSION.SDK_INT >= 29) { window.isNavigationBarContrastEnforced = false; window.isStatusBarContrastEnforced = false }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        super.onCreate(savedInstanceState)
        // Phones stay portrait; tablets, foldables and TVs follow their screen.
        lockOrientation()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { Store.settings.flow.map { it.immersive }.distinctUntilChanged().collect { applyBars(it) } }
        }
        setContent { ChatRoot(vm) }
        // Compose paints every pixel from the first frame on, so the window background underneath is never seen.
        window.decorView.post { window.setBackgroundDrawable(null) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent) }

    private fun lockOrientation() {
        requestedOrientation = if (phoneShaped()) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig); lockOrientation()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        lockOrientation()
    }

    override fun onStop() { Store.flush(); vm.save(); super.onStop() }

    // Full screen (Settings, on by default): status bar hidden, a swipe from the top peeks it.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyBars(Store.settings.flow.value.immersive)
    }

    private fun applyBars(immersive: Boolean) = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (immersive) hide(WindowInsetsCompat.Type.statusBars()) else show(WindowInsetsCompat.Type.statusBars())
    }

    /** A small touch screen that is portrait at its natural rotation; TVs and split-screen windows never lock. */
    private fun phoneShaped(): Boolean {
        val c = resources.configuration
        if (Build.VERSION.SDK_INT >= 24 && isInMultiWindowMode) return false
        val smallest = if (Build.VERSION.SDK_INT >= 30) windowManager.maximumWindowMetrics.bounds.let { minOf(it.width(), it.height()) / resources.displayMetrics.density }.toInt()
            else c.smallestScreenWidthDp
        if (Device.isTv || !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) || smallest >= 600) return false
        @Suppress("DEPRECATION") val rot = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay)?.rotation ?: Surface.ROTATION_0
        val sideways = rot == Surface.ROTATION_90 || rot == Surface.ROTATION_270
        return (c.orientation == Configuration.ORIENTATION_LANDSCAPE) == sideways
    }
}
