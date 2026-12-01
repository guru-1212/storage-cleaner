package com.cleanspace.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanspace.scan.Fmt
import com.cleanspace.scan.Kind
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BinScreen(vm: MainViewModel) {
    val entries by vm.bin.collectAsStateWithLifecycle()
    val binDays by vm.binDays.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val extra = LocalExtra.current
    val now = System.currentTimeMillis()
    val chosen = entries.filter { it.id in selected }

    Scaffold(
        bottomBar = {
            if (chosen.isNotEmpty()) {
                Surface(shadowElevation = 8.dp) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { vm.restore(selected); selected = emptySet() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) { Text("↩ Restore ${chosen.size}") }
                        Button(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) { Text("Delete forever") }
                    }
                }
            }
        },
    ) { inner ->
        LazyColumn(
            Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Column {
                ScreenHeader("Recycle bin") {
                    if (entries.isNotEmpty()) TextButton(onClick = { confirmEmpty = true }) { Text("Empty") }
                }
                SmallText(
                    if (binDays > 0) {
                        "${entries.size} items · ${Fmt.bytes(entries.sumOf { it.size })}. Items are deleted for good after $binDays days."
                    } else {
                        "The Recycle bin is off in Settings: cleaned items are deleted right away."
                    },
                )
                }
            }
            if (entries.isEmpty()) {
                item { PCard { SmallText("The Recycle bin is empty.") } }
            } else {
                item {
                    Row {
                        TextButton(onClick = { selected = entries.map { it.id }.toSet() }) { Text("Select all") }
                        TextButton(onClick = { selected = emptySet() }) { Text("Clear") }
                    }
                }
            }
            items(entries, key = { it.id }) { e ->
                val kind = runCatching { Kind.valueOf(e.kind) }.getOrDefault(Kind.OTHER)
                val daysLeft = (binDays - ((now - e.deletedAt) / 86_400_000L).toInt()).coerceAtLeast(0)
                val on = e.id in selected
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable { selected = if (on) selected - e.id else selected + e.id }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Thumb(e.binPath, kind, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)), maxPx = 160)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.originalPath.substringAfterLast('/'), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        SmallText(
                            "${Fmt.bytes(e.size)} · from ${e.originalPath.substringBeforeLast('/').substringAfterLast('/')} · " +
                                if (binDays > 0) "$daysLeft days left" else "deleting",
                            color = if (daysLeft <= 1) extra.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Checkbox(checked = on, onCheckedChange = { selected = if (on) selected - e.id else selected + e.id })
                }
            }
        }
    }

    if (confirmEmpty || confirmDelete) {
        val list = if (confirmEmpty) entries else chosen
        AlertDialog(
            onDismissRequest = { confirmEmpty = false; confirmDelete = false },
            title = { Text("Delete for good?") },
            text = { Text("${list.size} items (${Fmt.bytes(list.sumOf { it.size })}) will be deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    if (confirmEmpty) vm.emptyBin() else vm.deleteForever(selected)
                    selected = emptySet()
                    confirmEmpty = false
                    confirmDelete = false
                }) { Text("Delete", color = extra.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false; confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private val historyFmt = SimpleDateFormat("d MMM yyyy · h:mm a", Locale.ENGLISH)

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val history by vm.history.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenHeader("History") }
        item {
            PCard(color = cs.primaryContainer) {
                SmallText("Total cleaned with CleanSpace", color = cs.onPrimaryContainer.copy(alpha = 0.8f))
                Text(Fmt.bytes(history.sumOf { it.bytes }), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
                SmallText("${history.size} clean-ups · ${history.sumOf { it.items }} items", color = cs.onPrimaryContainer.copy(alpha = 0.8f))
            }
        }
        if (history.isEmpty()) {
            item { PCard { SmallText("No clean-ups yet. Run a Smart Scan from Home.") } }
        }
        items(history, key = { it.id }) { h ->
            PCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(h.category, fontWeight = FontWeight.SemiBold)
                        SmallText("${historyFmt.format(Date(h.time))} · ${h.items} items")
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Fmt.bytes(h.bytes), fontWeight = FontWeight.Bold, color = cs.primary)
                        SmallText(if (h.toBin) "to Recycle bin" else "deleted")
                    }
                }
            }
        }
    }
}
