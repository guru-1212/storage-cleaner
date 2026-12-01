package com.cleanspace.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanspace.scan.CleanOutcome
import com.cleanspace.scan.Fmt

/** Before / after result with the storage ring animating down. */
@Composable
fun SuccessScreen(out: CleanOutcome, binDays: Int, onFreeNow: () -> Unit, onDone: () -> Unit) {
    val total = out.totalBytes.coerceAtLeast(1L)
    val usedBefore = (total - out.freeBefore).coerceAtLeast(0L)
    val usedAfter = (total - out.freeAfter).coerceAtLeast(0L)
    val beforeFraction = usedBefore.toFloat() / total
    val afterFraction = usedAfter.toFloat() / total
    val measuredFreed = (out.freeAfter - out.freeBefore).coerceAtLeast(0L)
    val freed = if (out.toBin) 0L else maxOf(measuredFreed, out.bytes)

    val ring = remember(out) { Animatable(beforeFraction) }
    LaunchedEffect(out) {
        ring.snapTo(beforeFraction)
        ring.animateTo(afterFraction, tween(durationMillis = 1600, delayMillis = 300, easing = FastOutSlowInEasing))
    }
    val cs = MaterialTheme.colorScheme

    Scaffold { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            StorageRing(ring.value, usageColor(ring.value), Modifier.size(190.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(ring.value * 100).toInt()}%", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    SmallText("used")
                }
            }
            if (out.toBin) {
                Text("Moved to Recycle bin", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(Fmt.bytes(out.bytes), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = cs.primary)
                SmallText(
                    "${out.count} items from ${out.category}. The space is freed when the bin is emptied " +
                        "(automatically after $binDays days), or free it right now.",
                    Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = onFreeNow,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Free ${Fmt.bytes(out.bytes)} now", fontWeight = FontWeight.SemiBold) }
            } else {
                Text("You freed", style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant)
                Text("${Fmt.bytes(freed)} 🎉", fontSize = 38.sp, fontWeight = FontWeight.Bold, color = cs.primary, textAlign = TextAlign.Center)
            }
            PCard {
                InfoLine("Used before", Fmt.bytes(usedBefore))
                InfoLine("Used now", Fmt.bytes(usedAfter))
                InfoLine("Free now", Fmt.bytes(out.freeAfter))
                InfoLine("Items cleaned", out.count.toString())
                if (out.failed > 0) InfoLine("Could not remove", out.failed.toString())
            }
            OutlinedButton(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Done") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}
