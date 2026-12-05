package com.minetallest.capri.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minetallest.capri.R
import com.minetallest.capri.platform.AiProvider
import com.minetallest.capri.platform.CapriAi
import kotlinx.coroutines.delay

/** The shape set the chat orb cycles through: M3 Expressive polygons, the same family the rest of the app draws with. */
private val ORB_SHAPES = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Gem, MaterialShapes.Flower, MaterialShapes.SoftBurst)

/** Wider windows keep the conversation in a readable column instead of running text edge to edge. */
private val ChatTop @Composable get() = WindowInsets.statusBarsIgnoringVisibility.union(WindowInsets.displayCutout.only(WindowInsetsSides.Top))

@Composable
private fun ChatOrb(size: androidx.compose.ui.unit.Dp, fast: Boolean) {
    val cs = MaterialTheme.colorScheme; val still = LocalS.current.calm
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(fast, still) { if (!still) while (true) { delay(if (fast) 700 else 2600); i++ } }
    MorphBlob(ORB_SHAPES, i, size, cs.primaryContainer) { Icon(Sym.AutoAwesome, null, Modifier.size(size * .5f), tint = cs.onPrimaryContainer) }
}

/** The whole app: one conversation, an empty screen that offers a few ways in, and an input that becomes Stop. */
@Composable
fun ChatScreen(vm: ChatViewModel, onKey: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val list = rememberLazyListState()
    var input by rememberSaveable { mutableStateOf("") }
    val last = vm.messages.lastOrNull()?.text
    LaunchedEffect(vm.messages.size, last) { if (vm.messages.isNotEmpty()) list.animateScrollToItem(vm.messages.lastIndex) }
    fun send(t: String) { if (vm.ready) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); vm.send(t); input = "" } else onKey() }

    Column(Modifier.fillMaxSize().background(cs.surface).windowInsetsPadding(ChatTop)
        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))) {
        ChatHeader(vm, onKey)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(40.dp)) }
                !vm.ready -> ChatSetup(vm, onKey)
                vm.messages.isEmpty() -> ChatWelcome(vm) { send(it) }
                else -> LazyColumn(Modifier.fillMaxSize().readableWidth(), list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(vm.messages, key = { i, _ -> i }) { i, m ->
                        Entrance(m) {
                            when {
                                m.user -> UserBubble(m.text)
                                else -> ReplyBubble(m, streaming = vm.busy && i == vm.messages.lastIndex)
                            }
                        }
                    }
                }
            }
        }
        ChatInput(input, { input = it }, vm.busy, vm::stop, vm.ready) { send(input) }
    }
}

@Composable
private fun ChatHeader(vm: ChatViewModel, onKey: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val p = vm.provider
    val fromFirebase = vm.config?.let { it.key.isNotBlank() || it.base.isNotBlank() } == true
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ChatOrb(40.dp, vm.busy); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.chat_title), style = MaterialTheme.typography.titleLargeEmphasized)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (fromFirebase) { Icon(Sym.Cloud, null, Modifier.size(14.dp), tint = cs.primary); Spacer(Modifier.width(4.dp)) }
                val dev = stringResource(R.string.developer_name)
                Text(if (vm.ready) stringResource(R.string.chat_subtitle_ready, "$dev · ${p.label} · ${vm.model}")
                    else "$dev · ${stringResource(R.string.chat_subtitle_off)}",
                    style = MaterialTheme.typography.labelMedium, color = if (vm.ready) cs.onSurfaceVariant else cs.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        AnimatedVisibility(vm.messages.isNotEmpty(), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            IconButton(vm::newChat) { Icon(Sym.RestartAlt, stringResource(R.string.chat_new)) }
        }
        IconButton(onKey) { Icon(Sym.Key, stringResource(R.string.chat_key_title)) }
    }
}

/** Nothing to answer yet: the orb, one line of intent, and starters in the app's corner-rounding style. */
@Composable
private fun ChatWelcome(vm: ChatViewModel, onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val starters = stringArrayResource(R.array.chat_starters).toList()
    Column(Modifier.fillMaxSize().readableWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        ChatOrb(88.dp, false)
        Text(vm.greeting().ifBlank { stringResource(R.string.chat_empty_title) }, Modifier.padding(horizontal = 28.dp).padding(top = 24.dp),
            style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center)
        Text(stringResource(R.string.chat_empty_body), Modifier.padding(horizontal = 28.dp).padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 28.dp).fillMaxWidth()) {
            starters.forEachIndexed { i, q ->
                Row(Modifier.fillMaxWidth().padding(bottom = 2.dp).springClick(colShape(i, starters.size)) { onPick(q) }
                    .background(cs.surfaceContainer).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(q, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Icon(Sym.NorthEast, null, Modifier.size(18.dp), tint = cs.primary)
                }
            }
        }
    }
}

/** No key anywhere: say where it comes from and offer the two ways forward. */
@Composable
private fun ChatSetup(vm: ChatViewModel, onKey: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().readableWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(88.dp).background(cs.errorContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
            Icon(Sym.Key, null, Modifier.size(40.dp), tint = cs.onErrorContainer)
        }
        Text(stringResource(R.string.chat_setup_title), Modifier.padding(horizontal = 28.dp).padding(top = 24.dp), style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        Text(stringResource(R.string.chat_setup_body), Modifier.padding(horizontal = 28.dp).padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        CtaButton(stringResource(R.string.chat_setup_action), onKey, Modifier.padding(horizontal = 28.dp).padding(top = 20.dp), icon = Sym.Key)
        if (com.minetallest.capri.platform.FirebaseAiConfig.DATABASE_URL.isNotBlank())
            TextButton(vm::refresh) { Icon(Sym.Cloud, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.chat_retry_remote)) }
    }
}

/** New messages spring into place once; the same row scrolled back into view just appears. */
@Composable
private fun Entrance(m: ChatMsg, content: @Composable () -> Unit) {
    val k = remember { Animatable(if (m.shown) 1f else 0f) }; val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) { m.shown = true; k.animateTo(1f, spec) }
    Box(Modifier.fillMaxWidth().graphicsLayer {
        alpha = k.value.coerceIn(0f, 1f); translationY = (1 - k.value) * 32.dp.toPx(); scaleX = .92f + .08f * k.value; scaleY = scaleX
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (m.user) 1f else 0f, 1f)
    }) { content() }
}

@Composable
private fun UserBubble(text: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text(text, Modifier.padding(start = 48.dp).clip(RoundedCornerShape(24.dp, 24.dp, 6.dp, 24.dp)).background(cs.primaryContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge, color = cs.onPrimaryContainer)
    }
}

@Composable
private fun ReplyBubble(m: ChatMsg, streaming: Boolean) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth()) {
        Box(Modifier.size(32.dp).background(cs.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
            Icon(Sym.AutoAwesome, null, Modifier.size(18.dp), tint = cs.onSecondaryContainer)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Box(Modifier.padding(end = 24.dp).clip(RoundedCornerShape(6.dp, 24.dp, 24.dp, 24.dp))
                .background(if (m.error) cs.errorContainer else cs.surfaceContainerHigh).animateContentSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                when {
                    m.text.isNotEmpty() -> Text(m.text + if (streaming) " ▌" else "", style = MaterialTheme.typography.bodyLarge,
                        color = if (m.error) cs.onErrorContainer else cs.onSurface)
                    else -> Waiting()
                }
            }
            if (m.stopped) Text(stringResource(R.string.chat_stopped), Modifier.padding(start = 12.dp, top = 4.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        }
    }
}

/** While the first words are on their way. */
@Composable
private fun Waiting() {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        LoadingIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.chat_thinking), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
    }
}

/** Text field plus one round button that sends, and turns into Stop while a reply is coming in. */
@Composable
private fun ChatInput(text: String, onText: (String) -> Unit, busy: Boolean, onStop: () -> Unit, ready: Boolean, onSend: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.readableWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
        BasicTextField(text, onText, Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(cs.surfaceContainerHigh)
            .padding(horizontal = 20.dp, vertical = 16.dp), textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface), cursorBrush = SolidColor(cs.primary),
            maxLines = 6, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (!busy && text.isNotBlank()) onSend() }),
            decorationBox = { f ->
                Box { if (text.isEmpty()) Text(stringResource(R.string.chat_hint), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant); f() }
            })
        Spacer(Modifier.width(8.dp))
        FilledIconButton({ if (busy) onStop() else onSend() }, modifier = Modifier.size(56.dp), enabled = busy || text.isNotBlank() || !ready,
            shapes = IconButtonDefaults.shapes(),
            colors = if (busy) IconButtonDefaults.filledIconButtonColors(containerColor = cs.tertiaryContainer, contentColor = cs.onTertiaryContainer)
            else IconButtonDefaults.filledIconButtonColors()) {
            AnimatedContent(busy, label = "send") { b ->
                if (b) Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(LocalContentColor.current))
                else Icon(Sym.ArrowUpward, stringResource(R.string.chat_send))
            }
        }
    }
}

/**
 * A key typed on this phone, for the stretch before the Firebase node exists. Firebase wins whenever it has a key,
 * so nothing here can shadow it by accident.
 */
@Composable
fun ChatKeySheet(vm: ChatViewModel, onDismiss: () -> Unit) = CapriSheet(onDismiss) {
    val close = LocalSheetClose.current
    val cs = MaterialTheme.colorScheme
    val s = LocalS.current
    var prov by rememberSaveable { mutableStateOf(CapriAi.provider(s.aiProvider).id) }
    var key by remember(prov) { mutableStateOf(s.aiKeys[prov].orEmpty()) }
    var model by remember(prov) { mutableStateOf(s.aiModels[prov].orEmpty()) }
    var base by remember(prov) { mutableStateOf(s.aiBaseUrl) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SheetTitle(stringResource(R.string.chat_key_title), Sym.Key, stringResource(R.string.chat_key_subtitle))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (AiProvider.entries - AiProvider.LOCAL).forEach { e ->
                    FilterChip(prov == e.id, { prov = e.id }, label = { Text(e.label) })
                }
            }
            OutlinedTextField(key, { key = it.trim() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.chat_key_label)) },
                placeholder = { Text(CapriAi.provider(prov).keyHint) }, singleLine = true, shape = RoundedCornerShape(20.dp))
            OutlinedTextField(model, { model = it.trim() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.chat_key_model)) },
                placeholder = { Text(CapriAi.provider(prov).model) }, singleLine = true, shape = RoundedCornerShape(20.dp),
                supportingText = { Text(stringResource(R.string.chat_key_model_hint)) })
            if (prov == AiProvider.CUSTOM.id) OutlinedTextField(base, { base = it.trim() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.chat_key_base)) },
                placeholder = { Text("https://my-server/v1") }, singleLine = true, shape = RoundedCornerShape(20.dp),
                supportingText = { Text(stringResource(R.string.chat_key_base_hint)) })
            if (vm.config?.key?.isNotBlank() == true) Text(stringResource(R.string.chat_config_loaded), style = MaterialTheme.typography.labelMedium, color = cs.primary)
            CtaButton(stringResource(R.string.chat_key_save), { vm.saveLocalKey(prov, key, model, base); close() }, icon = Sym.Check)
        }
    }
}
