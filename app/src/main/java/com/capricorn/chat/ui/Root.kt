package com.capricorn.chat.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.capricorn.chat.data.formatTokens
import com.capricorn.chat.ui.theme.CapricornTheme
import com.capricorn.chat.ui.theme.LocalMotion

enum class Tab(val label: String, val icon: ImageVector) {
    CHAT("Chat", Sym.chat),
    CHATS("Chats", Sym.chats),
    TOKENS("Tokens", Sym.tokens),
    SETTINGS("Settings", Sym.settings),
}

@Composable
fun CapricornRoot(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    CapricornTheme(settings) {
        val auth by vm.authUser.collectAsState()
        val snack by vm.snack.collectAsState()
        val host = remember { SnackbarHostState() }

        LaunchedEffect(snack) {
            if (snack != null) {
                host.showSnackbar(snack!!)
                vm.clearSnack()
            }
        }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            if (vm.configured && auth == null) {
                AuthScreen(vm)
            } else {
                MainShell(vm)
            }
            SnackbarHost(
                host,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp, start = 16.dp, end = 16.dp),
            )
        }
    }
}

@Composable
private fun MainShell(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val user by vm.user.collectAsState()
    val announcements by vm.announcements.collectAsState()
    val adminUnlocked by vm.adminUnlocked.collectAsState()
    val motion = LocalMotion.current
    val cs = MaterialTheme.colorScheme

    var tab by remember { mutableStateOf(Tab.CHAT) }
    var showGate by remember { mutableStateOf(false) }
    var showAdmin by remember { mutableStateOf(false) }
    var noticeDismissed by remember { mutableStateOf(false) }

    val dockPadding = PaddingValues(bottom = 104.dp)

    Column(Modifier.fillMaxSize()) {
        TopBar(vm, tab, onTenTaps = { showGate = true })

        if (announcements.isNotEmpty() && !noticeDismissed) {
            val a = announcements.first()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cs.secondaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Sym.campaign, null, tint = cs.onSecondaryContainer, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            a.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSecondaryContainer,
                        )
                        if (a.body.isNotBlank()) {
                            Text(
                                a.body,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSecondaryContainer,
                                maxLines = 2,
                            )
                        }
                    }
                    Surface(
                        onClick = { noticeDismissed = true },
                        shape = CircleShape,
                        color = cs.surface.copy(alpha = .35f),
                        modifier = Modifier.size(26.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Sym.close, "Dismiss", tint = cs.onSecondaryContainer, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    (fadeIn(motion.effects()) + scaleIn(motion.fastSpatial(), .98f)).togetherWith(fadeOut(motion.effects()))
                },
                label = "tab",
            ) { t ->
                when (t) {
                    Tab.CHAT -> ChatScreen(vm, dockPadding)
                    Tab.CHATS -> ChatsScreen(vm, dockPadding)
                    Tab.TOKENS -> TokensScreen(vm, dockPadding)
                    Tab.SETTINGS -> SettingsScreen(vm, dockPadding)
                }
            }

            FloatingDock(
                current = tab,
                style = settings.dockStyle,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { tab = it }
        }
    }

    if (showGate) {
        AdminGateSheet(vm, onDismiss = { showGate = false }) {
            showGate = false
            showAdmin = true
        }
    }

    AnimatedVisibility(visible = showAdmin && adminUnlocked, enter = fadeIn() + scaleIn(initialScale = 1.02f), exit = fadeOut()) {
        AdminScreen(vm) { showAdmin = false }
    }

    // Keep the admin overlay closed if the admin session is lost.
    LaunchedEffect(adminUnlocked) {
        if (!adminUnlocked) showAdmin = false
    }
}

@Composable
private fun TopBar(vm: MainViewModel, tab: Tab, onTenTaps: () -> Unit) {
    val user by vm.user.collectAsState()
    val cs = MaterialTheme.colorScheme
    val title = when (tab) {
        Tab.CHAT -> "Capricorn"
        Tab.CHATS -> "Conversations"
        Tab.TOKENS -> "Tokens & bundles"
        Tab.SETTINGS -> "Settings"
    }
    val subtitle = when (tab) {
        Tab.CHAT -> vm.activeModel()
        Tab.CHATS -> "${user?.totalTokens?.let { formatTokens(it) } ?: "0"} tokens left"
        Tab.TOKENS -> "Bundles expire after 30 days"
        Tab.SETTINGS -> "Theme, palette and typography"
    }

    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoMark(onTenTaps)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
        }
        if (tab == Tab.CHAT) {
            Surface(
                onClick = { vm.newChat() },
                shape = CircleShape,
                color = cs.surfaceContainerHigh,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Sym.add, "New chat", Modifier.size(18.dp)) }
            }
            Spacer(Modifier.width(8.dp))
        }
        Surface(shape = CircleShape, color = cs.primaryContainer) {
            Text(
                formatTokens(user?.totalTokens ?: 0L),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * The app logo. Tapping it ten times within three seconds opens the admin gate —
 * there is no visible affordance, exactly like Openmi's hidden Admin Portal.
 */
@Composable
private fun LogoMark(onTenTaps: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var taps by remember { mutableIntStateOf(0) }
    var firstTap by remember { mutableLongStateOf(0L) }

    Surface(
        onClick = {
            val now = System.currentTimeMillis()
            if (now - firstTap > 3000L) {
                firstTap = now
                taps = 0
            }
            taps++
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (taps >= 10) {
                taps = 0
                firstTap = 0L
                onTenTaps()
            }
        },
        shape = CircleShape,
        color = cs.primary,
        modifier = Modifier.size(42.dp),
    ) {
        Box(
            Modifier.background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "C",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = cs.onPrimary,
            )
        }
    }
}

@Composable
private fun FloatingDock(current: Tab, style: String, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val tabs = Tab.entries

    if (style == "bar") {
        Surface(color = cs.surfaceContainer, modifier = modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                tabs.forEach { t ->
                    DockItem(t, t == current, "labels", onSelect)
                }
            }
        }
        return
    }

    val container = if (style == "vibrant") cs.surfaceContainerHigh.copy(alpha = .96f) else cs.surfaceContainerHigh.copy(alpha = .96f)
    Surface(
        shape = if (style == "labels") RoundedCornerShape(28.dp) else CircleShape,
        color = container,
        shadowElevation = 10.dp,
        modifier = modifier.navigationBarsPadding().padding(bottom = 12.dp),
    ) {
        Row(
            Modifier.padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (style == "pill") 2.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { t ->
                DockItem(t, t == current, style, onSelect)
            }
        }
    }
}

@Composable
private fun DockItem(t: Tab, on: Boolean, style: String, onSelect: (Tab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (on) cs.secondaryContainer else cs.surfaceContainerHigh.copy(alpha = 0f),
        tween(200),
        label = "dockbg",
    )
    val fg by animateColorAsState(
        if (on) cs.onSecondaryContainer else cs.onSurfaceVariant,
        tween(200),
        label = "dockfg",
    )

    when (style) {
        "labels", "bar" -> Surface(
            onClick = { onSelect(t) },
            shape = CircleShape,
            color = bg,
            modifier = Modifier.width(if (style == "bar") 72.dp else 62.dp),
        ) {
            Column(
                Modifier.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(20.dp))
                Text(t.label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
            }
        }

        "shapes" -> {
            val radius by animateDpAsState(if (on) 14.dp else 26.dp, label = "shape")
            Surface(
                onClick = { onSelect(t) },
                shape = RoundedCornerShape(radius),
                color = if (on) cs.secondaryContainer else cs.surfaceContainerHigh.copy(alpha = 0f),
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(20.dp))
                }
            }
        }

        "vibrant" -> Surface(
            onClick = { onSelect(t) },
            shape = CircleShape,
            color = if (on) cs.primary else cs.surfaceContainerLow,
            contentColor = if (on) cs.onPrimary else cs.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(t.icon, t.label, tint = if (on) cs.onPrimary else cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }

        else -> Surface(
            onClick = { onSelect(t) },
            shape = CircleShape,
            color = bg,
            modifier = Modifier.height(52.dp),
        ) {
            Row(
                Modifier.height(52.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(20.dp))
                AnimatedVisibility(
                    visible = on,
                    enter = expandHorizontally(LocalMotion.current.fastSpatial()) + fadeIn(),
                    exit = shrinkHorizontally(LocalMotion.current.fastSpatial()) + fadeOut(),
                ) {
                    Text(
                        t.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fg,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminGateSheet(vm: MainViewModel, onDismiss: () -> Unit, onUnlocked: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val busy by vm.busy.collectAsState()
    var pass by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    CapricornSheet(
        "Admin portal",
        onDismiss = onDismiss,
        icon = Sym.shield,
        subtitle = "Requires a Firebase admin account and the admin passphrase",
    ) {
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Sym.key, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (pass.isEmpty()) {
                        Text("Admin passphrase", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                    BasicTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                        cursorBrush = SolidColor(cs.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, style = MaterialTheme.typography.labelSmall, color = cs.error)
        }
        Spacer(Modifier.height(12.dp))
        CtaButton(if (busy) "Verifying…" else "Unlock", icon = Sym.lock, enabled = !busy && pass.isNotBlank()) {
            vm.unlockAdmin(pass) { ok ->
                if (ok) {
                    error = null
                    onUnlocked()
                } else {
                    error = "Not authorised."
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Admins are granted with the admin custom claim (or an allowlisted email) and verified server-side.",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Start,
        )
    }
}

@Composable
private fun AuthScreen(vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val busy by vm.busy.collectAsState()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var signUp by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("C", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = cs.onPrimary)
        }
        Spacer(Modifier.height(14.dp))
        Text("Capricorn", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            if (signUp) "Create your account" else "Sign in to continue",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(22.dp))

        if (signUp) {
            AdminField("Name", name) { name = it }
            Spacer(Modifier.height(8.dp))
        }
        AdminField("Email", email) { email = it }
        Spacer(Modifier.height(8.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text("Password", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                BasicTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        CtaButton(if (busy) "Please wait…" else if (signUp) "Create account" else "Sign in", enabled = !busy) {
            if (signUp) vm.signUp(email.trim(), password, name.trim()) else vm.signIn(email.trim(), password)
        }
        Spacer(Modifier.height(10.dp))
        Surface(
            onClick = { signUp = !signUp },
            shape = CircleShape,
            color = cs.surfaceContainerHigh,
        ) {
            Text(
                if (signUp) "I already have an account" else "Create an account",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
