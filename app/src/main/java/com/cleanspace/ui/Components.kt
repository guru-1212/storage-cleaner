package com.cleanspace.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanspace.scan.Kind
import com.cleanspace.scan.Thumbs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PCard(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    color: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    var m = modifier.fillMaxWidth().clip(shape).background(color)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).padding(start = if (onBack == null) 4.dp else 0.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun SmallText(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape)
            .background(if (selected) cs.primary else cs.surface)
            .border(1.dp, if (selected) cs.primary else cs.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
    ) {
        Text(text, color = if (selected) cs.onPrimary else cs.onSurface, style = MaterialTheme.typography.labelLarge)
    }
}

/** Green below 75%, orange below 90%, red above. */
@Composable
fun usageColor(fraction: Float): Color {
    val extra = LocalExtra.current
    return when {
        fraction >= 0.9f -> extra.danger
        fraction >= 0.75f -> extra.warn
        else -> MaterialTheme.colorScheme.primary
    }
}

/** The big storage ring. */
@Composable
fun StorageRing(fraction: Float, color: Color, modifier: Modifier = Modifier, center: @Composable () -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.11f
            val d = size.minDimension - stroke
            val tl = Offset((size.width - d) / 2f, (size.height - d) / 2f)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(stroke))
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        center()
    }
}

/** One bar split into coloured parts, with a legend below. */
@Composable
fun StackedBar(parts: List<Pair<String, Long>>, total: Long, colors: List<Color>) {
    val sum = total.coerceAtLeast(1L).toFloat()
    Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        parts.forEachIndexed { i, (_, v) ->
            val w = v / sum
            if (w > 0.002f) Box(Modifier.weight(w).fillMaxHeightCompat().background(colors[i % colors.size]))
        }
        val rest = 1f - parts.sumOf { it.second } / sum
        if (rest > 0.002f) Box(Modifier.weight(rest))
    }
}

private fun Modifier.fillMaxHeightCompat(): Modifier = this.then(Modifier.height(12.dp))

@Composable
fun Legend(parts: List<Pair<String, Long>>, colors: List<Color>) {
    Column {
        parts.chunked(2).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                row.forEachIndexed { j, (name, v) ->
                    val i = rowIndex * 2 + j
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(colors[i % colors.size]))
                        Text(
                            "  $name",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            com.cleanspace.scan.Fmt.bytes(v) + "  ",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** Photo / video preview, or a file-type icon. */
@Composable
fun Thumb(path: String, kind: Kind, modifier: Modifier, maxPx: Int = 300, crop: Boolean = true) {
    val bitmap by produceState<Bitmap?>(initialValue = null, path, maxPx) {
        value = if (kind == Kind.IMAGE || kind == Kind.VIDEO) {
            withContext(Dispatchers.IO) { Thumbs.load(path, kind, maxPx) }
        } else {
            null
        }
    }
    val b = bitmap
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (b != null) {
            Image(
                b.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
            )
            if (kind == Kind.VIDEO) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) { Text("▶", color = Color.White, fontSize = 12.sp) }
            }
        } else {
            Text(kind.emoji, fontSize = 20.sp)
        }
    }
}

/** Round tick in the corner of a photo. */
@Composable
fun CheckDot(checked: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.size(24.dp).clip(CircleShape)
            .background(if (checked) cs.primary else Color.Black.copy(alpha = 0.25f))
            .border(2.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Text("✓", color = cs.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Badge(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(text, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SpacerW(w: Dp) = Box(Modifier.width(w))
