package com.capricorn.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.capricorn.chat.data.AI_PROVIDER_PRESETS
import com.capricorn.chat.data.Announcement
import com.capricorn.chat.data.AuditEntry
import com.capricorn.chat.data.TokenOrder
import com.capricorn.chat.data.formatTokens
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.rememberCoroutineScope

private enum class AdminTab(val label: String) {
    DASH("Dashboard"),
    USERS("Users"),
    ORDERS("Orders"),
    AI("AI config"),
    LOOK("Plans & look"),
    NOTICES("Notices"),
    AUDIT("Audit"),
}

@Composable
fun AdminScreen(vm: MainViewModel, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var tab by remember { mutableStateOf(AdminTab.DASH) }

    Column(Modifier.fillMaxSize().background(cs.surface)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(onClick = { vm.lockAdmin(); onClose() }, shape = CircleShape, color = cs.surfaceContainerHigh, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Sym.back, "Close admin", Modifier.size(18.dp)) }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Admin portal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (vm.configured) "Signed in as ${vm.uid}" else "Demo mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Surface(onClick = { vm.loadAdmin() }, shape = CircleShape, color = cs.surfaceContainerHigh, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Sym.refresh, "Refresh", Modifier.size(18.dp)) }
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AdminTab.entries.forEach { t ->
                val on = t == tab
                Surface(
                    onClick = { tab = t },
                    shape = CircleShape,
                    color = if (on) cs.primary else cs.surfaceContainerHigh,
                    contentColor = if (on) cs.onPrimary else cs.onSurfaceVariant,
                ) {
                    Text(
                        t.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f)) {
            when (tab) {
                AdminTab.DASH -> DashboardTab(vm)
                AdminTab.USERS -> UsersTab(vm)
                AdminTab.ORDERS -> OrdersTab(vm)
                AdminTab.AI -> AiTab(vm)
                AdminTab.LOOK -> LookTab(vm)
                AdminTab.NOTICES -> NoticesTab(vm)
                AdminTab.AUDIT -> AuditTab(vm)
            }
        }
    }
}

@Composable
private fun DashboardTab(vm: MainViewModel) {
    val stats by vm.adminStats.collectAsState()
    val s = stats
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        val cs = MaterialTheme.colorScheme
        val cards = listOf(
            "Users" to "${s?.users ?: 0}",
            "Conversations" to "${s?.conversations ?: 0}",
            "Messages" to "${s?.messages ?: 0}",
            "Tokens used" to formatTokens(s?.tokensUsed ?: 0),
            "Banned" to "${s?.banned ?: 0}",
            "Admins" to "${s?.admins ?: 0}",
        )
        cards.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, value) ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfaceContainerLow,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        SectionTitle("Quick actions")
        CtaButton("Refresh stats", icon = Sym.refresh, tonal = true) { vm.loadAdmin() }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun UsersTab(vm: MainViewModel) {
    val users by vm.adminUsers.collectAsState()
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var grantTarget by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        SearchField(query, { query = it; vm.searchUsers(it) }, "Search by email or name")
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (users.isEmpty()) {
                EmptyState(Sym.users, "No users", "Accounts appear here after sign-up.")
            }
            users.forEachIndexed { i, u ->
                GroupCard(index = i, count = users.size) {
                    Box(
                        Modifier.size(34.dp).background(cs.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (u.email.firstOrNull() ?: 'U').uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            u.email.ifBlank { u.uid },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            "${u.role} · ${formatTokens(u.freeTokens + u.bundleTokens)} tok · ${formatTokens(u.tokensUsed)} used",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = { grantTarget = u.uid },
                            shape = CircleShape,
                            color = cs.secondaryContainer,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Sym.diamond, "Grant tokens", tint = cs.onSecondaryContainer, modifier = Modifier.size(15.dp))
                            }
                        }
                        Surface(
                            onClick = {
                                vm.adminAction(
                                    "ban",
                                    JSONObject().put("uid", u.uid).put("banned", !u.banned),
                                    if (u.banned) "User unbanned" else "User banned",
                                )
                            },
                            shape = CircleShape,
                            color = if (u.banned) cs.errorContainer else cs.surfaceContainerHigh,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Sym.block, "Ban", tint = if (u.banned) cs.onErrorContainer else cs.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            }
                        }
                        Surface(
                            onClick = {
                                vm.adminAction(
                                    "role",
                                    JSONObject().put("uid", u.uid).put("role", if (u.role == "admin") "user" else "admin"),
                                    "Role updated",
                                )
                            },
                            shape = CircleShape,
                            color = if (u.role == "admin") cs.tertiaryContainer else cs.surfaceContainerHigh,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Sym.admin, "Role", tint = cs.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    grantTarget?.let { uid ->
        GrantSheet(vm, uid) { grantTarget = null }
    }
}

@Composable
private fun GrantSheet(vm: MainViewModel, uid: String, onDismiss: () -> Unit) {
    var tokens by remember { mutableStateOf("5000000") }
    var days by remember { mutableStateOf("30") }
    CapricornSheet("Grant tokens", onDismiss = onDismiss, icon = Sym.diamond, subtitle = "Adds a FIFO bundle to $uid") {
        AdminField("Tokens", tokens) { tokens = it.filter { c -> c.isDigit() } }
        Spacer(Modifier.height(8.dp))
        AdminField("Valid for (days)", days) { days = it.filter { c -> c.isDigit() } }
        Spacer(Modifier.height(14.dp))
        CtaButton("Grant bundle", icon = Sym.check) {
            vm.adminAction(
                "grant",
                JSONObject().put("uid", uid).put("tokens", tokens.toLongOrNull() ?: 0L).put("days", days.toIntOrNull() ?: 30),
                "Bundle granted",
            )
            onDismiss()
        }
    }
}

@Composable
private fun OrdersTab(vm: MainViewModel) {
    val orders by vm.adminOrders.collectAsState()
    val cs = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        Text(
            "Each order is a paid bundle waiting for its payment reference to be checked. Crediting writes the bundle and the balance in one transaction.",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
        )
        SectionTitle("Awaiting credit", "${orders.size}")
        if (orders.isEmpty()) {
            EmptyState(Sym.diamond, "No pending orders", "Bundle purchases that need verification show up here.")
        }
        orders.forEachIndexed { i, o ->
            GroupCard(index = i, count = orders.size) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${o.label} · ${formatTokens(o.tokens)} tokens",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        o.email.ifBlank { o.uid },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        "${o.status} · ${o.reference}${if (o.paymentRef.isNotBlank()) " · ${o.paymentRef}" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { vm.creditOrder(o.id) },
                        shape = CircleShape,
                        color = cs.tertiaryContainer,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Sym.check, "Credit bundle", tint = cs.onTertiaryContainer, modifier = Modifier.size(15.dp))
                        }
                    }
                    Surface(
                        onClick = { vm.rejectOrder(o.id) },
                        shape = CircleShape,
                        color = cs.errorContainer,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Sym.close, "Reject order", tint = cs.onErrorContainer, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AiTab(vm: MainViewModel) {
    val config by vm.config.collectAsState()
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var baseUrl by remember { mutableStateOf(config.baseUrl) }
    var defaultModel by remember { mutableStateOf(config.defaultModelId) }
    var systemPrompt by remember { mutableStateOf(config.systemPrompt) }
    var maxTokens by remember { mutableStateOf(config.maxTokens.toString()) }
    var temperature by remember { mutableStateOf(config.temperature.toString()) }

    LaunchedEffect(config) {
        baseUrl = config.baseUrl
        defaultModel = config.defaultModelId
        systemPrompt = config.systemPrompt
        maxTokens = config.maxTokens.toString()
        temperature = config.temperature.toString()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        Text(
            "These values live in settings/global and are read by every client and the chat function.",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
        )
        SectionTitle("Provider")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AI_PROVIDER_PRESETS.forEach { (label, url) ->
                val on = baseUrl == url
                Surface(
                    onClick = { if (url.isNotBlank()) baseUrl = url },
                    shape = CircleShape,
                    color = if (on) cs.secondaryContainer else cs.surfaceContainerHigh,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        AdminField("Base URL (OpenAI-compatible)", baseUrl) { baseUrl = it }
        Spacer(Modifier.height(8.dp))
        AdminField("Default model id", defaultModel) { defaultModel = it }
        Text(
            "The provider API key is a Functions secret (PROVIDER_API_KEY) and never reaches the app.",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )

        SectionTitle("Behaviour")
        AdminField("System prompt", systemPrompt, singleLine = false) { systemPrompt = it }
        Spacer(Modifier.height(8.dp))
        AdminField("Max output tokens", maxTokens) { maxTokens = it.filter { c -> c.isDigit() } }
        Spacer(Modifier.height(8.dp))
        AdminField("Temperature", temperature) { temperature = it }

        Spacer(Modifier.height(14.dp))
        CtaButton("Save AI config", icon = Sym.check) {
            scope.launch {
                vm.repo.saveGlobal(
                    mapOf(
                        "baseUrl" to baseUrl,
                        "defaultModelId" to defaultModel,
                        "systemPrompt" to systemPrompt,
                        "maxTokens" to (maxTokens.toIntOrNull() ?: 1024),
                        "temperature" to (temperature.toDoubleOrNull() ?: 0.7),
                    ),
                )
                vm.toast("AI config saved")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LookTab(vm: MainViewModel) {
    val config by vm.config.collectAsState()
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var starter by remember { mutableStateOf(config.signupGrant.toString()) }
    var sociabuzz by remember { mutableStateOf(config.sociabuzzUrl) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        SectionTitle("Tokens & plans")
        AdminField("Starter grant (tokens)", starter) { starter = it.filter { c -> c.isDigit() } }
        Text(
            "Applied to every new account at sign-up.",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
        config.plans.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${p.label} · ${formatTokens(p.tokens)}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                )
                Text("MYR ${p.priceMyr.toInt()}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        AdminField("SociaBuzz checkout URL", sociabuzz) { sociabuzz = it }

        Spacer(Modifier.height(14.dp))
        CtaButton("Save plans", icon = Sym.check) {
            scope.launch {
                vm.repo.saveGlobal(
                    mapOf(
                        "signupGrant" to (starter.toLongOrNull() ?: 1_000_000L),
                        "sociabuzzUrl" to sociabuzz,
                        "plans" to JSONArray().apply {
                            config.plans.forEach { p ->
                                put(
                                    JSONObject()
                                        .put("id", p.id)
                                        .put("label", p.label)
                                        .put("tokens", p.tokens)
                                        .put("priceMyr", p.priceMyr)
                                        .put("days", p.days),
                                )
                            }
                        },
                    ),
                )
                vm.toast("Plans saved")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun NoticesTab(vm: MainViewModel) {
    val announcements by vm.announcements.collectAsState()
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        SectionTitle("New announcement")
        AdminField("Title", title) { title = it }
        Spacer(Modifier.height(8.dp))
        AdminField("Body", body, singleLine = false) { body = it }
        Spacer(Modifier.height(10.dp))
        CtaButton("Publish", icon = Sym.campaign) {
            if (title.isBlank()) {
                vm.toast("Title required")
            } else {
                scope.launch {
                    vm.repo.saveAnnouncement(Announcement(title = title, body = body, active = true))
                    title = ""
                    body = ""
                    vm.toast("Announcement published")
                }
            }
        }

        SectionTitle("Live", "${announcements.size}")
        if (announcements.isEmpty()) {
            EmptyState(Sym.campaign, "No announcements", "Published notices appear in the app banner.")
        }
        announcements.forEachIndexed { i, a ->
            GroupCard(index = i, count = announcements.size) {
                Column(Modifier.weight(1f)) {
                    Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(a.body, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 2)
                }
                Surface(
                    onClick = { scope.launch { vm.repo.deleteAnnouncement(a.id); vm.toast("Removed") } },
                    shape = CircleShape,
                    color = cs.errorContainer,
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Sym.delete, "Delete", tint = cs.onErrorContainer, modifier = Modifier.size(15.dp))
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AuditTab(vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    var entries by remember { mutableStateOf<List<AuditEntry>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        entries = vm.repo.auditLog()
        loaded = true
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        SectionTitle("Admin audit log", "${entries.size} entries")
        if (loaded && entries.isEmpty()) {
            EmptyState(Sym.history, "Nothing logged yet", "Role changes, bans and grants are recorded here.")
        }
        entries.forEachIndexed { i, e ->
            GroupCard(index = i, count = entries.size) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${e.action} · ${e.target}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${e.actor} · ${e.detail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun AdminField(label: String, value: String, singleLine: Boolean = true, onChange: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 4,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                cursorBrush = SolidColor(cs.primary),
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            )
        }
    }
}

@Suppress("unused")
@Composable
private fun SecretField(label: String, value: String, onChange: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.Unspecified),
                cursorBrush = SolidColor(cs.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
