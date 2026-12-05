package com.capricorn.chat.ui

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.capricorn.chat.data.Checkout
import com.capricorn.chat.data.PlanBundle
import com.capricorn.chat.data.TokenOrder
import com.capricorn.chat.data.formatTokens
import kotlinx.coroutines.launch

@Composable
fun TokensScreen(vm: MainViewModel, contentPadding: PaddingValues) {
    val user by vm.user.collectAsState()
    val bundles by vm.bundles.collectAsState()
    val config by vm.config.collectAsState()
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var busyPlan by remember { mutableStateOf<String?>(null) }
    var checkout by remember { mutableStateOf<Checkout?>(null) }
    var orders by remember { mutableStateOf<List<TokenOrder>>(emptyList()) }

    LaunchedEffect(user?.uid) {
        orders = runCatching { vm.repo.myOrders() }.getOrDefault(emptyList())
    }

    fun buy(plan: PlanBundle) {
        if (busyPlan != null) return
        busyPlan = plan.id
        scope.launch {
            runCatching { vm.repo.createOrder(plan) }
                .onSuccess { res ->
                    orders = runCatching { vm.repo.myOrders() }.getOrDefault(orders)
                    if (res.order.status == "credited") {
                        vm.toast("${plan.label} bundle credited")
                    } else {
                        checkout = res
                        if (res.url.isNotBlank()) {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.url))) }
                        }
                    }
                }
                .onFailure { vm.toast(it.message?.take(160) ?: "Could not start the purchase") }
            busyPlan = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        // balance
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Sym.wallet, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Token balance", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    formatTokens(user?.totalTokens ?: 0L),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Free grant ${formatTokens(user?.freeTokens ?: 0L)} · bundles ${formatTokens(user?.bundleTokens ?: 0L)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
                val used = user?.tokensUsed ?: 0L
                val total = used + (user?.totalTokens ?: 0L)
                LinearProgressIndicator(
                    progress = { if (total <= 0) 0f else used.toFloat() / total },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = cs.primary,
                    trackColor = cs.primary.copy(alpha = .2f),
                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${formatTokens(used)} used so far",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        SectionTitle("Expiring bundles", "FIFO order")
        if (bundles.isEmpty()) {
            EmptyState(Sym.timer, "No bundles yet", "Bundles expire 30 days after purchase and are used before your free grant.")
        } else {
            bundles.forEachIndexed { i, b ->
                GroupCard(index = i, count = bundles.size) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${formatTokens(b.remaining)} of ${formatTokens(b.tokens)} left",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "expires ${DateUtils.getRelativeTimeSpanString(b.expiresAt)} · ${b.source}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Surface(shape = CircleShape, color = cs.secondaryContainer) {
                        Text(
                            "${pct(b.remaining, b.tokens)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (orders.isNotEmpty()) {
            SectionTitle("Your orders", "${orders.count { it.needsCredit }} awaiting credit")
            orders.take(4).forEachIndexed { i, o ->
                GroupCard(index = i, count = minOf(orders.size, 4)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${o.label} · ${formatTokens(o.tokens)} tokens",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${o.reference}${if (o.paymentRef.isNotBlank()) " · ${o.paymentRef}" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    val (label, color, on) = when (o.status) {
                        "credited" -> Triple("Credited", cs.tertiaryContainer, cs.onTertiaryContainer)
                        "submitted" -> Triple("Verifying", cs.secondaryContainer, cs.onSecondaryContainer)
                        "rejected" -> Triple("Rejected", cs.errorContainer, cs.onErrorContainer)
                        else -> Triple("Awaiting payment", cs.surfaceContainerHigh, cs.onSurfaceVariant)
                    }
                    Surface(shape = CircleShape, color = color) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = on,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }

        SectionTitle("Bundles")
        config.plans.forEach { plan ->
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cs.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).background(cs.tertiaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Sym.diamond, null, tint = cs.onTertiaryContainer, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${plan.label} · ${formatTokens(plan.tokens)} tokens",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${plan.days}-day bundle, stacks with your free grant",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Surface(
                        onClick = { buy(plan) },
                        enabled = busyPlan == null,
                        shape = CircleShape,
                        color = cs.primary,
                        contentColor = cs.onPrimary,
                    ) {
                        Text(
                            if (busyPlan == plan.id) "Opening…" else "MYR ${plan.priceMyr.toInt()}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        Text(
            "Bundles stack. Expiring tokens are consumed first and your one-time free grant is always preserved last.",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 10.dp),
        )
        Spacer(Modifier.height(contentPadding.calculateBottomPadding()))
        Spacer(Modifier.height(8.dp))
    }

    checkout?.let { c ->
        CheckoutSheet(vm, c) {
            checkout = null
            scope.launch { orders = runCatching { vm.repo.myOrders() }.getOrDefault(orders) }
        }
    }
}

@Composable
private fun CheckoutSheet(vm: MainViewModel, checkout: Checkout, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var paymentRef by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val order = checkout.order

    CapricornSheet(
        "Complete payment",
        onDismiss = onDismiss,
        icon = Sym.diamond,
        subtitle = "${order.label} · ${formatTokens(order.tokens)} tokens",
    ) {
        Surface(shape = RoundedCornerShape(18.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("Your reference", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Text(order.reference, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Pay MYR ${order.priceMyr.toInt()} on the checkout page and put this reference in the payment note.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                CtaButton("Open checkout", icon = Sym.chevron, tonal = true) {
                    if (checkout.url.isBlank()) {
                        vm.toast("Set the checkout URL in the admin panel")
                    } else {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(checkout.url))) }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        AdminField("Payment reference (from your receipt)", paymentRef) { paymentRef = it }
        Spacer(Modifier.height(12.dp))
        CtaButton(
            if (busy) "Submitting…" else "I've paid",
            icon = Sym.check,
            enabled = paymentRef.trim().length >= 3 && !busy,
        ) {
            busy = true
            scope.launch {
                runCatching { vm.repo.claimOrder(order.id, paymentRef.trim()) }
                    .onSuccess {
                        vm.toast("Payment submitted — the bundle is credited once verified")
                        onDismiss()
                    }
                    .onFailure { vm.toast(it.message?.take(160) ?: "Could not submit the payment") }
                busy = false
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "An admin checks the reference against the payment and credits the bundle to your account.",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
        )
    }
}
