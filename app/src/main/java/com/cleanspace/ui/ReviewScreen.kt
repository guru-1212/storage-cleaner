package com.cleanspace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanspace.scan.Category
import com.cleanspace.scan.CleanItem
import com.cleanspace.scan.Fmt
import com.cleanspace.scan.Kind
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH)
private val waTypes = listOf("Images", "Videos", "Voice notes", "Audio", "Documents", "Stickers", "GIFs", "Status", "Other")

@Composable
fun ReviewScreen(
    vm: MainViewModel,
    category: Category,
    onBack: () -> Unit,
    openPreview: (String) -> Unit,
    openAccess: () -> Unit,
) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    val selectionMap by vm.selection.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    val binDays by vm.binDays.collectAsStateWithLifecycle()
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme

    val all = (scan as? ScanState.Done)?.result?.categories?.get(category).orEmpty()
    val selected = selectionMap[category].orEmpty()

    var sort by rememberSaveable { mutableStateOf(if (category == Category.SCREENSHOTS) "old" else "size") }
    var ageDays by rememberSaveable { mutableIntStateOf(0) }
    var waType by rememberSaveable { mutableStateOf("All") }
    var confirm by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val visible = remember(all, sort, ageDays, waType) {
        all.filter { ageDays == 0 || category.grouped || it.modified < now - ageDays * 86_400_000L }
            .filter { waType == "All" || (it.label ?: "").startsWith(waType) }
            .let { list ->
                if (category.grouped) list else when (sort) {
                    "new" -> list.sortedByDescending { it.modified }
                    "old" -> list.sortedBy { it.modified }
                    else -> list.sortedByDescending { it.size }
                }
            }
    }
    val chosen = all.filter { it.path in selected }
    val chosenSize = chosen.sumOf { it.size }

    Scaffold(
        bottomBar = {
            Surface(shadowElevation = 8.dp, color = cs.surface) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Selected ${chosen.size}", fontWeight = FontWeight.SemiBold)
                        Text(Fmt.bytes(chosenSize), color = cs.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                    if (access.full) {
                        Button(
                            onClick = { confirm = true },
                            enabled = chosen.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(50.dp),
                        ) { Text(if (binDays > 0) "🗑  Clean" else "Delete", fontWeight = FontWeight.SemiBold) }
                    } else {
                        Button(onClick = openAccess, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(50.dp)) {
                            Text("Allow access to clean")
                        }
                    }
                }
            }
        },
    ) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val full: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }

            item(span = full) {
                Column {
                    ScreenHeader(category.title, onBack = onBack)
                    SmallText("${all.size} items · ${Fmt.bytes(all.sumOf { it.size })}. ${category.hint}")
                }
            }

            // Filters
            item(span = full) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    if (category == Category.WHATSAPP) {
                        val present = waTypes.filter { t -> all.any { (it.label ?: "").startsWith(t) } }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Pill("All · ${Fmt.bytes(all.sumOf { it.size })}", waType == "All") { waType = "All" }
                            present.forEach { t ->
                                val size = all.filter { (it.label ?: "").startsWith(t) }.sumOf { it.size }
                                Pill("$t · ${Fmt.bytes(size)}", waType == t) { waType = t }
                            }
                        }
                    }
                    if (!category.grouped) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Pill("Biggest", sort == "size") { sort = "size" }
                            Pill("Newest", sort == "new") { sort = "new" }
                            Pill("Oldest", sort == "old") { sort = "old" }
                            Spacer(Modifier.width(6.dp))
                            listOf(0 to "Any age", 30 to "1 month+", 90 to "3 months+", 180 to "6 months+", 365 to "1 year+")
                                .forEach { (d, label) -> Pill(label, ageDays == d) { ageDays = d } }
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (category.grouped) {
                            Pill("Keep best, select rest", false) {
                                vm.setSelection(category, all.filter { !it.keep }.map { it.path }.toSet())
                            }
                        } else {
                            Pill("Select all shown", false) { vm.setSelection(category, selected + visible.map { it.path }) }
                        }
                        Pill("Clear", false) { vm.setSelection(category, selected - visible.map { it.path }.toSet()) }
                    }
                }
            }

            if (visible.isEmpty()) {
                item(span = full) { PCard { SmallText("Nothing here with these filters.") } }
            }

            when {
                category.grouped -> {
                    val groups = visible.groupBy { it.group }.values.sortedByDescending { g -> g.sumOf { it.size } }
                    groups.forEach { g ->
                        item(span = full, key = "g" + g.first().group) {
                            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${g.size} ${if (category == Category.DUPLICATES) "copies" else "similar"} · ${Fmt.bytes(g.sumOf { it.size })}",
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                SmallText("keeping 1")
                            }
                        }
                        items(g, key = { "${it.group}:${it.path}" }) { item ->
                            PhotoCell(item, item.path in selected, { vm.toggle(category, item.path) }, { openPreview(item.path) })
                        }
                    }
                }
                category.grid -> {
                    items(visible, key = { it.path }) { item ->
                        PhotoCell(item, item.path in selected, { vm.toggle(category, item.path) }, { openPreview(item.path) })
                    }
                }
                else -> {
                    items(visible, key = { it.path }, span = { GridItemSpan(maxLineSpan) }) { item ->
                        FileRow(item, item.path in selected, { vm.toggle(category, item.path) }, { openPreview(item.path) })
                    }
                }
            }
        }
    }

    if (confirm) {
        val toBin = binDays > 0
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (toBin) "Move to Recycle bin?" else "Delete for good?") },
            text = {
                Text(
                    if (toBin) {
                        "${chosen.size} items (${Fmt.bytes(chosenSize)}) will go to the Recycle bin. " +
                            "You can restore them for $binDays days."
                    } else {
                        "${chosen.size} items (${Fmt.bytes(chosenSize)}) will be deleted. The Recycle bin is off, so this cannot be undone."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    vm.clean(category)
                }) { Text(if (toBin) "Move ${Fmt.bytes(chosenSize)}" else "Delete", color = if (toBin) cs.primary else extra.danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PhotoCell(item: CleanItem, checked: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme
    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))) {
        Thumb(item.path, item.kind, Modifier.fillMaxSize().clickable(onClick = onOpen))
        if (checked) Box(Modifier.fillMaxSize().background(cs.primary.copy(alpha = 0.18f)))
        Box(
            Modifier.align(Alignment.TopEnd).size(44.dp).clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) { CheckDot(checked) }
        when {
            item.keep -> Badge("KEEP ✓", extra.ok, Color.White, Modifier.align(Alignment.BottomStart).padding(5.dp))
            item.label != null -> Badge(item.label, Color.Black.copy(alpha = 0.55f), Color.White, Modifier.align(Alignment.BottomStart).padding(5.dp))
        }
    }
}

@Composable
private fun FileRow(item: CleanItem, checked: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val media = item.kind == Kind.IMAGE || item.kind == Kind.VIDEO
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onToggle).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Thumb(
                item.path,
                item.kind,
                Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).then(if (media) Modifier.clickable(onClick = onOpen) else Modifier),
                maxPx = 160,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SmallText(listOfNotNull(Fmt.bytes(item.size), item.label, item.folder.takeIf { it.isNotBlank() }).joinToString(" · "))
            }
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Full-screen look at one photo or video; swipe left/right for the next one. */
@Composable
fun PreviewScreen(vm: MainViewModel, category: Category, startPath: String, onBack: () -> Unit) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    val selectionMap by vm.selection.collectAsStateWithLifecycle()
    val list = (scan as? ScanState.Done)?.result?.categories?.get(category).orEmpty()
        .filter { it.kind == Kind.IMAGE || it.kind == Kind.VIDEO }
    var index by rememberSaveable { mutableIntStateOf(list.indexOfFirst { it.path == startPath }.coerceAtLeast(0)) }
    if (list.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val i = index.coerceIn(0, list.lastIndex)
    val item = list[i]
    val checked = item.path in selectionMap[category].orEmpty()
    var drag by remember { mutableFloatStateOf(0f) }
    val cs = MaterialTheme.colorScheme

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(list.size) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (drag < -120f && index < list.lastIndex) index++
                    if (drag > 120f && index > 0) index--
                    drag = 0f
                },
                onHorizontalDrag = { _, amount -> drag += amount },
            )
        },
    ) {
        Thumb(item.path, item.kind, Modifier.fillMaxSize(), maxPx = 1600, crop = false)
        Row(
            Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(top = 32.dp, start = 4.dp, end = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("‹ Back", color = Color.White) }
            Spacer(Modifier.weight(1f))
            Text("${i + 1} / ${list.size}", color = Color.White)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(Fmt.bytes(item.size), dateFmt.format(Date(item.modified)), item.label, if (item.keep) "Best in group" else null)
                    .joinToString(" · "),
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodySmall,
            )
            item.score?.let {
                Text("Sharpness ${it.toInt()}", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
            }
            Text(item.path.substringBeforeLast('/'), color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { if (index > 0) index-- }, enabled = i > 0) { Text("‹", color = Color.White) }
                Button(
                    onClick = { vm.toggle(category, item.path) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = if (checked) cs.primary else Color.White.copy(alpha = 0.2f),
                    ),
                ) { Text(if (checked) "✓ Selected to clean" else "Keep (tap to select)") }
                OutlinedButton(onClick = { if (index < list.lastIndex) index++ }, enabled = i < list.lastIndex) { Text("›", color = Color.White) }
            }
        }
    }
}
