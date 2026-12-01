package com.cleanspace.ui

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanspace.scan.Category
import com.cleanspace.scan.Fmt

@Composable
fun HomeScreen(vm: MainViewModel, openCategory: (Category) -> Unit, openAccess: () -> Unit) {
    val context = LocalContext.current
    val breakdown by vm.breakdown.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader("CleanSpace") }

        // Storage card
        item {
            val b = breakdown
            PCard {
                if (b == null || b.total <= 0) {
                    SmallText("Reading storage…")
                } else {
                    val fraction = b.used.toFloat() / b.total
                    val color = usageColor(fraction)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StorageRing(fraction, color, Modifier.size(118.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${(fraction * 100).toInt()}%", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                SmallText("used")
                            }
                        }
                        Spacer(Modifier.width(18.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${Fmt.bytes(b.used)} used", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            SmallText("of ${Fmt.bytes(b.total)}")
                            Text(
                                "${Fmt.bytes(b.free)} free",
                                color = color,
                                fontWeight = FontWeight.SemiBold,
                            )
                            SmallText(
                                when {
                                    fraction >= 0.9f -> "Storage almost full"
                                    fraction >= 0.75f -> "Getting full"
                                    else -> "Looking good"
                                },
                                color = color,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    StackedBar(b.parts, b.total, extra.parts)
                    Legend(b.parts, extra.parts)
                }
            }
        }

        // Access banner
        if (!access.full) {
            item {
                PCard(color = extra.warnBg, onClick = openAccess) {
                    Text("Photos-only mode", fontWeight = FontWeight.SemiBold, color = extra.warn)
                    SmallText(
                        "Allow \"All files access\" to also clean WhatsApp, large files, downloads and junk, and to delete. Tap to allow.",
                        color = extra.warn,
                    )
                }
            }
        }

        // Scan
        when (val s = scan) {
            is ScanState.Idle -> item {
                PCard(color = cs.primaryContainer) {
                    Text("Smart Scan", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = cs.onPrimaryContainer)
                    SmallText(
                        "Finds duplicates, similar and blurry photos, old screenshots, WhatsApp junk, big files and more. Nothing is deleted.",
                        color = cs.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { vm.startScan() },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("🔍  Scan now", fontWeight = FontWeight.SemiBold) }
                }
            }
            is ScanState.Running -> item {
                PCard {
                    Text("Scanning…", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    SmallText(if (s.total > 0) "${s.phase} ${s.done} / ${s.total}" else if (s.done > 0) "${s.phase} ${s.done}" else s.phase)
                    Spacer(Modifier.height(12.dp))
                    if (s.total > 0) {
                        LinearProgressIndicator(
                            progress = { s.done.toFloat() / s.total },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        )
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
                    }
                    Spacer(Modifier.height(10.dp))
                    SmallText("The first scan checks every photo and takes a little longer. Later scans are quick.")
                    TextButton(onClick = { vm.cancelScan() }) { Text("Cancel") }
                }
            }
            is ScanState.Failed -> item {
                PCard {
                    Text("Scan did not finish", fontWeight = FontWeight.SemiBold, color = extra.danger)
                    SmallText(s.message)
                    TextButton(onClick = { vm.startScan() }) { Text("Try again") }
                }
            }
            is ScanState.Done -> {
                val cats = s.result.categories
                val recommended = cats.entries.flatMap { (cat, items) ->
                    val sel = selection[cat].orEmpty()
                    items.filter { it.path in sel }
                }.distinctBy { it.path }.sumOf { it.size }
                item {
                    PCard(color = cs.primaryContainer) {
                        SmallText("Recommended to clean", color = cs.onPrimaryContainer.copy(alpha = 0.8f))
                        Text(
                            Fmt.bytes(recommended),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.onPrimaryContainer,
                        )
                        SmallText(
                            "Open each card below to check and clean. Scanned ${Fmt.daysAgo(s.result.time)}.",
                            color = cs.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
                if (cats.isEmpty()) {
                    item { PCard { SmallText("Nothing to clean. Your phone is tidy! 🎉") } }
                }
                val list = Category.entries.filter { cats.containsKey(it) }
                list.chunked(2).forEach { row ->
                    item(key = "row-" + row.first().name) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { cat ->
                                val items = cats[cat].orEmpty()
                                CategoryCard(
                                    cat,
                                    count = items.size,
                                    size = items.sumOf { it.size },
                                    selectedSize = items.filter { it.path in selection[cat].orEmpty() }.sumOf { it.size },
                                    modifier = Modifier.weight(1f),
                                ) { openCategory(cat) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (s.result.photosOnly) {
                    item {
                        SmallText("WhatsApp, large files, downloads and junk need \"All files access\".")
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { vm.startScan() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Scan again") }
                }
            }
        }

        // Last clean
        if (history.isNotEmpty()) {
            item {
                val last = history.first()
                PCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("✨", fontSize = 22.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Last cleaned ${Fmt.daysAgo(last.time)}", fontWeight = FontWeight.SemiBold)
                            SmallText("${Fmt.bytes(last.bytes)} · total cleaned ${Fmt.bytes(history.sumOf { it.bytes })}")
                        }
                    }
                }
            }
        }

        // App cache tip
        item {
            PCard {
                Text("App cache", fontWeight = FontWeight.SemiBold)
                SmallText(
                    "Android only lets you clear other apps' cache yourself: Settings → Apps → (app) → Storage → Clear cache. " +
                        "Big ones are usually Instagram, YouTube, Chrome and WhatsApp.",
                )
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
                }) { Text("Open storage settings") }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: Category,
    count: Int,
    size: Long,
    selectedSize: Long,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    PCard(modifier = modifier, onClick = onClick) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(cs.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(category.emoji, fontSize = 20.sp) }
        Spacer(Modifier.height(10.dp))
        Text(category.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
        SmallText("$count items · ${Fmt.bytes(size)}")
        Spacer(Modifier.height(4.dp))
        Text(
            if (selectedSize > 0) "Clean ${Fmt.bytes(selectedSize)} ›" else "Review ›",
            color = cs.primary,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
