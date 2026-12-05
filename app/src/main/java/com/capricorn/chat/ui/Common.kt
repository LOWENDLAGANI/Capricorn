package com.capricorn.chat.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.roundToInt

private fun glyph(name: String, path: String): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = PathParser().parsePathString(path).toNodes(),
    fill = SolidColor(Color.Black),
).build()

private val ChatGlyph = glyph("chat", "M3 4h18v12H8l-5 4z")
private val DiamondGlyph = glyph("diamond", "M12 2l7 10-7 10-7-10z")
private val BoltGlyph = glyph("bolt", "M13 2L4 14h6l-1 8 9-12h-6z")

/** Material Symbols used across the app (Openmi's Sym object). */
object Sym {
    val chat = ChatGlyph
    val chats = Icons.AutoMirrored.Filled.List
    val tokens = DiamondGlyph
    val settings = Icons.Filled.Settings
    val about = Icons.Filled.Info
    val add = Icons.Filled.Add
    val send = Icons.AutoMirrored.Filled.Send
    val delete = Icons.Filled.Delete
    val edit = Icons.Filled.Edit
    val check = Icons.Filled.Check
    val close = Icons.Filled.Close
    val lock = Icons.Filled.Lock
    val key = Icons.Filled.Lock
    val palette = Icons.Filled.Create
    val diamond = DiamondGlyph
    val bolt = BoltGlyph
    val person = Icons.Filled.Person
    val admin = Icons.Filled.AccountBox
    val dashboard = Icons.Filled.Home
    val users = Icons.Filled.AccountBox
    val campaign = Icons.Filled.Notifications
    val block = Icons.Filled.Clear
    val history = Icons.AutoMirrored.Filled.List
    val refresh = Icons.Filled.Refresh
    val search = Icons.Filled.Search
    val tune = Icons.Filled.Build
    val back = Icons.AutoMirrored.Filled.ArrowBack
    val wallet = DiamondGlyph
    val memory = Icons.Filled.Build
    val shield = Icons.Filled.Lock
    val copy = Icons.Filled.Create
    val timer = Icons.Filled.DateRange
    val chevron = Icons.Filled.KeyboardArrowRight
    val error = Icons.Filled.Warning
    val star = Icons.Filled.Star
    val email = Icons.Filled.Email
    val eye = Icons.Filled.Info
}

/** Press-squash: Openmi's expressive touch feedback. */
fun Modifier.pressSquash(source: MutableInteractionSource, scaleTo: Float = 0.955f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(
        targetValue = if (pressed) scaleTo else 1f,
        animationSpec = spring(dampingRatio = .55f, stiffness = Spring.StiffnessMedium),
        label = "squash",
    )
    graphicsLayer { scaleX = k; scaleY = k }
}

@Composable
fun CtaButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tonal: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (tonal) cs.secondaryContainer else cs.primary,
        contentColor = if (tonal) cs.onSecondaryContainer else cs.onPrimary,
        modifier = modifier.fillMaxWidth().height(52.dp).pressSquash(src),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/** Material 3 Expressive segmented group: 20dp outer, 4dp inner, 2dp gap. */
@Composable
fun GroupCard(
    index: Int,
    count: Int,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val top = index == 0
    val bottom = index == count - 1
    val shape = RoundedCornerShape(
        topStart = if (top) 20.dp else 4.dp,
        topEnd = if (top) 20.dp else 4.dp,
        bottomStart = if (bottom) 20.dp else 4.dp,
        bottomEnd = if (bottom) 20.dp else 4.dp,
    )
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = shape,
        color = if (selected) cs.secondaryContainer else cs.surfaceContainerLow,
        contentColor = if (selected) cs.onSecondaryContainer else cs.onSurface,
        modifier = Modifier.fillMaxWidth().pressSquash(src, .985f),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), content = content)
    }
}

/** Single-choice segmented control. */
@Composable
fun <T> SegmentedGroup(
    options: List<Pair<T, String>>,
    selected: T,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, (value, label) ->
            val on = value == selected
            val top = i == 0
            val bottom = i == options.lastIndex
            val shape = RoundedCornerShape(
                topStart = if (top) 20.dp else 4.dp,
                topEnd = if (top) 20.dp else 4.dp,
                bottomStart = if (bottom) 20.dp else 4.dp,
                bottomEnd = if (bottom) 20.dp else 4.dp,
            )
            val src = remember { MutableInteractionSource() }
            Surface(
                onClick = { onSelect(value) },
                shape = shape,
                color = if (on) cs.secondaryContainer else cs.surfaceContainerLow,
                contentColor = if (on) cs.onSecondaryContainer else cs.onSurfaceVariant,
                modifier = Modifier.weight(1f).pressSquash(src, .96f),
            ) {
                Box(Modifier.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun TonalIcon(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(
        Modifier.size(36.dp).background(tint.copy(alpha = .14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapricornSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    TonalIcon(icon)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

// ---------------- markdown ----------------

private sealed interface Block {
    data class Para(val text: String) : Block
    data class Heading(val text: String, val level: Int) : Block
    data class Bullet(val text: String, val ordered: Boolean, val number: Int) : Block
    data class Code(val code: String, val lang: String) : Block
}

private fun parseBlocks(src: String): List<Block> {
    val out = mutableListOf<Block>()
    val lines = src.split("\n")
    var i = 0
    val para = StringBuilder()

    fun flush() {
        if (para.isNotBlank()) out += Block.Para(para.toString().trim())
        para.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        when {
            line.trimStart().startsWith("```") -> {
                flush()
                val lang = line.trim().removePrefix("```").trim()
                val code = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                    code.append(lines[i]).append("\n")
                    i++
                }
                out += Block.Code(code.toString().trimEnd(), lang)
            }
            line.startsWith("### ") -> {
                flush(); out += Block.Heading(line.removePrefix("### "), 3)
            }
            line.startsWith("## ") -> {
                flush(); out += Block.Heading(line.removePrefix("## "), 2)
            }
            line.startsWith("# ") -> {
                flush(); out += Block.Heading(line.removePrefix("# "), 1)
            }
            line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                flush(); out += Block.Bullet(line.trim().drop(2), false, 0)
            }
            Regex("^\\s*\\d+\\.\\s").containsMatchIn(line) -> {
                flush()
                val num = line.trim().takeWhile { it.isDigit() }.toIntOrNull() ?: 1
                out += Block.Bullet(line.trim().substringAfter(". "), true, num)
            }
            line.isBlank() -> flush()
            else -> {
                if (para.isNotEmpty()) para.append("\n")
                para.append(line)
            }
        }
        i++
    }
    flush()
    return out
}

private fun inline(text: String, codeColor: Color, bold: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > 0) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append("**"); i += 2
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > 0) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeColor,
                            fontWeight = FontWeight.Medium,
                        ),
                    ) { append(" ${text.substring(i + 1, end)} ") }
                    i = end + 1
                } else {
                    append('`'); i++
                }
            }
            text.startsWith("*", i) && text.length > i + 2 -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append('*'); i++
                }
            }
            else -> {
                append(text[i]); i++
            }
        }
    }
}

@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val blocks = remember(text) { parseBlocks(text) }

    @Composable
    fun blockView(b: Block) {
        when (b) {
            is Block.Para -> Text(
                inline(b.text, cs.surfaceContainerHighest, cs.onSurface),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface,
            )
            is Block.Heading -> Text(
                inline(b.text, cs.surfaceContainerHighest, cs.onSurface),
                style = when (b.level) {
                    1 -> MaterialTheme.typography.titleLarge
                    2 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleSmall
                },
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
            )
            is Block.Bullet -> Row {
                Text(
                    if (b.ordered) "${b.number}." else "•",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.primary,
                    modifier = Modifier.width(20.dp),
                )
                Text(
                    inline(b.text, cs.surfaceContainerHighest, cs.onSurface),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface,
                )
            }
            is Block.Code -> CodeBlock(b.code, b.lang)
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { blockView(it) }
    }
}

@Composable
fun CodeBlock(code: String, lang: String) {
    val cs = MaterialTheme.colorScheme
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    lang.ifBlank { "code" },
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    },
                    shape = CircleShape,
                    color = Color.Transparent,
                ) {
                    Row(
                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (copied) Sym.check else Sym.copy,
                            null,
                            tint = cs.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (copied) "Copied" else "Copy",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                code,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = cs.onSurface,
            )
        }
    }
}

fun pct(a: Long, b: Long): Int = if (b <= 0) 0 else ((a.toDouble() / b) * 100).roundToInt()
