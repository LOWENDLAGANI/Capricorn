package com.minetallest.capri.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/**
 * The chat app's root: the Capri theme, palettes, motion and type exactly as they were, with the conversation as
 * the only screen. Nothing else is mounted, so no catalog, downloads or installs are ever started.
 */
@Composable
fun ChatRoot(vm: ChatViewModel) {
    val s by vm.settings.collectAsState()
    val win = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    var keySheet by remember { mutableStateOf(false) }
    CapriTheme(s) {
        CompositionLocalProvider(LocalS provides s, LocalWidthClass provides widthClassOf(win)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                ChatScreen(vm, onKey = { keySheet = true })
            }
            if (keySheet) ChatKeySheet(vm) { keySheet = false }
        }
    }
}
