package com.capricorn.chat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import com.capricorn.chat.data.Message
import com.capricorn.chat.data.formatTokens

private val SUGGESTIONS = listOf(
    "Explain Material 3 Expressive in 3 bullets",
    "Draft a launch tweet for my app",
    "Review this Kotlin function",
    "Plan my week around 3 priorities",
)

@Composable
fun ChatScreen(vm: MainViewModel, contentPadding: PaddingValues) {
    val messages by vm.messages.collectAsState()
    val streaming by vm.streamingText.collectAsState()
    val user by vm.user.collectAsState()
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }

    LaunchedEffect(messages.size, streaming?.length) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty() && streaming == null) {
                item { ChatEmptyState(onPick = { input = it }) }
            }
            items(messages) { m -> MessageRow(m) }
            if (streaming != null) {
                item { StreamingRow(streaming.orEmpty()) }
            }
        }

        Composer(
            value = input,
            onValueChange = { input = it },
            onSend = {
                val t = input
                input = ""
                vm.send(t)
            },
            streaming = streaming != null,
            tokens = user?.totalTokens ?: 0,
            padBottom = contentPadding.calculateBottomPadding(),
        )
    }
}

@Composable
private fun ChatEmptyState(onPick: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Sym.chat, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "How can I help?",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Streaming answers from the model your admin configured.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 30.dp),
        )
        Spacer(Modifier.height(18.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SUGGESTIONS.forEach { s ->
                Surface(
                    onClick = { onPick(s) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        s,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageRow(m: Message) {
    val cs = MaterialTheme.colorScheme
    val mine = m.role == "user"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            if (!mine) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(18.dp).background(cs.primary, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        m.modelId.ifBlank { "assistant" },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                    if (m.tokens > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${formatTokens(m.tokens)} tok",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.outline,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (mine) 20.dp else 6.dp,
                    bottomEnd = if (mine) 6.dp else 20.dp,
                ),
                color = if (mine) cs.primary else cs.surfaceContainerLow,
                contentColor = if (mine) cs.onPrimary else cs.onSurface,
            ) {
                Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (mine) {
                        Text(m.text, style = MaterialTheme.typography.bodyMedium, color = cs.onPrimary)
                    } else {
                        MarkdownText(m.text)
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingRow(text: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Column(Modifier.widthIn(max = 320.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulseDot()
                Spacer(Modifier.width(6.dp))
                Text("thinking", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp),
                color = cs.surfaceContainerLow,
            ) {
                Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (text.isEmpty()) {
                        WavyProgress()
                    } else {
                        MarkdownText(text)
                    }
                }
            }
        }
    }
}

@Composable
private fun PulseDot() {
    val cs = MaterialTheme.colorScheme
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(
        initialValue = .35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "a",
    )
    Box(Modifier.size(8.dp).background(cs.primary.copy(alpha = a), CircleShape))
}

/** Openmi's wavy progress indicator, simplified to three animated bars. */
@Composable
private fun WavyProgress() {
    val cs = MaterialTheme.colorScheme
    val t = rememberInfiniteTransition(label = "wave")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(3) { i ->
            val h by t.animateFloat(
                initialValue = 6f,
                targetValue = 16f,
                animationSpec = infiniteRepeatable(
                    tween(520 + i * 90, easing = LinearEasing),
                    RepeatMode.Reverse,
                ),
                label = "h$i",
            )
            Box(
                Modifier
                    .width(4.dp)
                    .height(h.dp)
                    .background(cs.primary.copy(alpha = .8f), CircleShape),
            )
        }
    }
}

@Composable
private fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    streaming: Boolean,
    tokens: Long,
    padBottom: androidx.compose.ui.unit.Dp,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                "${formatTokens(tokens)} tokens",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            AnimatedVisibility(visible = streaming, enter = fadeIn(), exit = fadeOut()) {
                Text("streaming…", style = MaterialTheme.typography.labelSmall, color = cs.primary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cs.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    if (value.isEmpty()) {
                        Text(
                            "Message Capricorn…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                        cursorBrush = SolidColor(cs.primary),
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                val enabled = value.isNotBlank() && !streaming
                Surface(
                    onClick = { if (enabled) onSend() },
                    enabled = enabled,
                    shape = CircleShape,
                    color = if (enabled) cs.primary else cs.surfaceContainerHighest,
                    contentColor = if (enabled) cs.onPrimary else cs.outline,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Sym.send, "Send", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Spacer(Modifier.height(padBottom))
    }
}
