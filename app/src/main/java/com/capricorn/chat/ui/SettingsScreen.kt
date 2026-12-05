package com.capricorn.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.capricorn.chat.BuildConfig
import com.capricorn.chat.data.CustomPalette
import com.capricorn.chat.data.formatTokens
import com.capricorn.chat.ui.theme.APP_FONTS
import com.capricorn.chat.ui.theme.PALETTE_SPECS
import com.capricorn.chat.ui.theme.SEED_COLORS
import com.capricorn.chat.ui.theme.buildPalette
import com.capricorn.chat.ui.theme.palette

@Composable
fun SettingsScreen(vm: MainViewModel, contentPadding: PaddingValues) {
    val s by vm.settings.collectAsState()
    val user by vm.user.collectAsState()
    val cs = MaterialTheme.colorScheme
    var showFonts by remember { mutableStateOf(false) }
    var showMaker by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        // account
        Surface(shape = RoundedCornerShape(24.dp), color = cs.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).background(cs.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        (user?.displayName?.firstOrNull() ?: user?.email?.firstOrNull() ?: 'C').uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        user?.displayName?.ifBlank { "Capricorn user" } ?: "Capricorn user",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        user?.email?.ifBlank { "demo@capricorn.app" } ?: "demo@capricorn.app",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Surface(shape = CircleShape, color = if (user?.isAdmin == true) cs.tertiaryContainer else cs.secondaryContainer) {
                        Text(
                            (user?.role ?: "user").uppercase() + " · " + formatTokens(user?.totalTokens ?: 0L),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (vm.configured) {
                    Surface(
                        onClick = { vm.signOut() },
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Sym.lock, "Sign out", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (!vm.configured) {
            Spacer(Modifier.height(10.dp))
            Surface(shape = RoundedCornerShape(18.dp), color = cs.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Sym.error, null, tint = cs.onSecondaryContainer, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Demo mode — add your Firebase values to local.properties to go live.",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSecondaryContainer,
                    )
                }
            }
        }

        SectionTitle("Theme mode")
        SegmentedGroup(
            options = listOf(
                "system" to "Auto",
                "light" to "Light",
                "dusk" to "Dusk",
                "dark" to "Dark",
                "oled" to "OLED",
            ),
            selected = s.theme,
        ) { vm.setTheme(it) }

        SectionTitle("Palette", "${PALETTE_SPECS.size + s.customPalettes.size} available")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PALETTE_SPECS.forEach { (id, label, _) ->
                PaletteSwatch(id, label, s.paletteId == id) { vm.setPalette(id) }
            }
            s.customPalettes.forEach { cp ->
                PaletteSwatch(cp.id, cp.name, s.paletteId == cp.id, color = Color(cp.primary)) { vm.setPalette(cp.id) }
            }
        }
        Spacer(Modifier.height(14.dp))
        CtaButton("Palette Maker", icon = Sym.palette, tonal = true) { showMaker = true }

        SectionTitle("Typography")
        GroupCard(index = 0, count = 1, onClick = { showFonts = true }) {
            Icon(Sym.edit, null, tint = cs.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("App font", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    APP_FONTS.firstOrNull { it.first == s.appFont }?.second ?: "Space Grotesk",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Icon(Sym.chevron, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Font scale ${(s.fontScale * 100).toInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant,
        )
        Slider(
            value = s.fontScale,
            onValueChange = { v -> vm.updateSettings { it.copy(fontScale = v) } },
            valueRange = 0.8f..1.35f,
            steps = 10,
        )

        SectionTitle("Navigation dock")
        SegmentedGroup(
            options = listOf(
                "pill" to "Pill",
                "labels" to "Labels",
                "shapes" to "Shapes",
                "vibrant" to "Vibrant",
                "bar" to "Bar",
            ),
            selected = s.dockStyle,
        ) { vm.setDock(it) }

        SectionTitle("Motion")
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Reduce motion", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Swap expressive springs for instant transitions",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Switch(
                checked = s.disableAnimations,
                onCheckedChange = { v -> vm.updateSettings { it.copy(disableAnimations = v) } },
            )
        }

        SectionTitle("About")
        GroupCard(index = 0, count = 1, onClick = { showAbout = true }) {
            Icon(Sym.about, null, tint = cs.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("About Capricorn", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Icon(Sym.chevron, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }

        Spacer(Modifier.height(contentPadding.calculateBottomPadding() + 24.dp))
    }

    if (showFonts) {
        CapricornSheet("App font", onDismiss = { showFonts = false }, icon = Sym.edit, subtitle = "Downloads and caches the font") {
            APP_FONTS.forEachIndexed { i, (id, label) ->
                GroupCard(index = i, count = APP_FONTS.size, selected = s.appFont == id, onClick = {
                    vm.updateSettings { it.copy(appFont = id) }
                    showFonts = false
                }) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (s.appFont == id) Icon(Sym.check, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }

    if (showMaker) PaletteMakerSheet(vm) { showMaker = false }

    if (showAbout) {
        CapricornSheet(
            "About Capricorn",
            onDismiss = { showAbout = false },
            icon = Sym.about,
            subtitle = "v${BuildConfig.VERSION_NAME}",
        ) {
            Text(
                "An AI chat client with Openmi's Material 3 Expressive design language, backed by Firebase Auth, " +
                    "Firestore, Cloud Functions and an admin panel.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "UI design language, 14 Orion palettes and the OKLCH Palette Maker adapted from Openmi-Android " +
                    "(LOWENDLAGANI), itself adapted from Orion-Store — both AGPL-3.0.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("Backend", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Text(
                        if (vm.configured) "Firebase connected · ${BuildConfig.FB_PROJECT_ID}" else "Demo mode (no Firebase config)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun PaletteSwatch(id: String, label: String, selected: Boolean, color: Color? = null, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val p = remember(id) { runCatching { palette(id).dark }.getOrNull() }
    val tint = color ?: p?.primary ?: cs.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
        Box(
            Modifier
                .size(48.dp)
                .background(Brush.linearGradient(listOf(tint, p?.tertiary ?: tint)), CircleShape)
                .border(if (selected) 3.dp else 1.dp, if (selected) cs.onSurface else cs.outlineVariant, CircleShape)
                .clickable { onClick() },
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Sym.check, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) cs.onSurface else cs.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(top = 0.dp),
        )
    }
}

@Composable
fun PaletteMakerSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("My Palette") }
    var seed by remember { mutableStateOf(SEED_COLORS[0]) }
    var style by remember { mutableStateOf("balanced") }
    var mode by remember { mutableStateOf("dark") }
    val preview = remember(seed, style) { buildPalette("preview", "preview", seed, style) }
    val pc = preview.scheme(mode)
    val cs = MaterialTheme.colorScheme

    CapricornSheet(
        "Palette Maker",
        onDismiss = onDismiss,
        icon = Sym.palette,
        subtitle = "Pick a seed colour and style, preview all four modes",
    ) {
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (name.isEmpty()) {
                    Text("Palette name", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Seed colour", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SEED_COLORS.forEach { c ->
                val on = c == seed
                Box(
                    Modifier
                        .size(38.dp)
                        .background(Color(c), CircleShape)
                        .border(if (on) 3.dp else 0.dp, cs.onSurface, CircleShape)
                        .clickable { seed = c },
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) Icon(Sym.check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SegmentedGroup(
            options = listOf("soft" to "Soft", "balanced" to "Balanced", "vivid" to "Vivid"),
            selected = style,
        ) { style = it }

        Spacer(Modifier.height(6.dp))
        SegmentedGroup(
            options = listOf("light" to "Light", "dusk" to "Dusk", "dark" to "Dark", "oled" to "OLED"),
            selected = mode,
        ) { mode = it }

        Spacer(Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = pc.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, pc.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(26.dp).background(pc.primary, CircleShape))
                    Box(Modifier.size(26.dp).background(pc.secondary, CircleShape))
                    Box(Modifier.size(26.dp).background(pc.tertiary, CircleShape))
                    Spacer(Modifier.weight(1f))
                    Surface(shape = CircleShape, color = pc.primaryContainer) {
                        Text(
                            name.ifBlank { "Capricorn" },
                            style = MaterialTheme.typography.labelSmall,
                            color = pc.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(14.dp), color = pc.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "> echo \"Expressive Material 3\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = pc.onSurface,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        CtaButton("Save & apply palette", icon = Sym.check) {
            val id = "custom_${System.currentTimeMillis()}"
            vm.saveCustomPalette(CustomPalette(id, name.trim().ifBlank { "Custom" }, seed, style))
            onDismiss()
        }
    }
}
