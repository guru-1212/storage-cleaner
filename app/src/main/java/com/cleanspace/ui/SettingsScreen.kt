package com.cleanspace.ui

import android.content.Intent
import android.os.Environment
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun ChoiceCard(title: String, subtitle: String, options: List<Pair<Int, String>>, value: Int, onPick: (Int) -> Unit) {
    PCard {
        Text(title, fontWeight = FontWeight.SemiBold)
        SmallText(subtitle)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (v, label) -> Pill(label, value == v) { onPick(v) } }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, openProtected: () -> Unit, openAccess: () -> Unit) {
    val context = LocalContext.current
    val binDays by vm.binDays.collectAsStateWithLifecycle()
    val blur by vm.blurLevel.collectAsStateWithLifecycle()
    val shots by vm.screenshotDays.collectAsStateWithLifecycle()
    val large by vm.largeMb.collectAsStateWithLifecycle()
    val downloads by vm.downloadDays.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val protected by vm.protectedFolders.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader("Settings") }
        item {
            ChoiceCard(
                "Recycle bin",
                "How long cleaned items can be restored. Off = delete right away.",
                listOf(0 to "Off", 3 to "3 days", 7 to "7 days", 30 to "30 days"),
                binDays,
            ) { vm.setBinDays(it) }
        }
        item {
            ChoiceCard(
                "Blur sensitivity",
                "Strict finds more photos, including slightly soft ones. Takes effect on the next scan.",
                listOf(0 to "Relaxed", 1 to "Normal", 2 to "Strict"),
                blur,
            ) { vm.setBlurLevel(it) }
        }
        item {
            ChoiceCard(
                "Select screenshots older than",
                "Newer screenshots are shown but not selected.",
                listOf(7 to "7 days", 30 to "30 days", 90 to "90 days"),
                shots,
            ) { vm.setScreenshotDays(it) }
        }
        item {
            ChoiceCard("Large file size", "Files bigger than this appear under Large files.",
                listOf(50 to "50 MB", 100 to "100 MB", 500 to "500 MB"), large) { vm.setLargeMb(it) }
        }
        item {
            ChoiceCard("Old downloads", "Downloads older than this appear under Old downloads.",
                listOf(30 to "30 days", 60 to "60 days", 90 to "90 days"), downloads) { vm.setDownloadDays(it) }
        }
        item {
            PCard(onClick = openProtected) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Protected folders", fontWeight = FontWeight.SemiBold)
                        SmallText(if (protected.isEmpty()) "None. Tap to choose folders that are never scanned." else "${protected.size} folders never scanned")
                    }
                    Text("›", color = cs.onSurfaceVariant)
                }
            }
        }
        item {
            PCard {
                Text("Theme", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Follow phone", theme == "system") { vm.setTheme("system") }
                    Pill("Light", theme == "light") { vm.setTheme("light") }
                    Pill("Dark", theme == "dark") { vm.setTheme("dark") }
                }
            }
        }
        item {
            PCard(onClick = openAccess) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Storage access", fontWeight = FontWeight.SemiBold)
                        SmallText(
                            when {
                                access.full -> "Full access ✓"
                                access.media -> "Photos only. Tap to allow full access."
                                else -> "No access. Tap to allow."
                            },
                        )
                    }
                    Text("›", color = cs.onSurfaceVariant)
                }
            }
        }
        item {
            PCard(color = cs.primaryContainer) {
                Text("🔒 Private by design", fontWeight = FontWeight.SemiBold, color = cs.onPrimaryContainer)
                SmallText(
                    "CleanSpace has no internet permission, no ads and no account. Nothing leaves your phone.",
                    color = cs.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
        }
        item { SmallText("CleanSpace $version", Modifier.padding(start = 4.dp)) }
    }
}

/** Lets the user mark folders that are never scanned or cleaned. */
@Composable
fun ProtectedFoldersScreen(vm: MainViewModel, onBack: () -> Unit) {
    val protected by vm.protectedFolders.collectAsStateWithLifecycle()
    val folders by produceState(initialValue = emptyList<String>()) {
        value = withContext(Dispatchers.IO) { listFolders() }
    }
    Scaffold { inner ->
        LazyColumn(
            Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Column {
                    ScreenHeader("Protected folders", onBack = onBack)
                    SmallText("Turned-on folders are never scanned, so nothing in them can be cleaned. Good for family photos or work documents.")
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (folders.isEmpty()) item { SmallText("Loading folders… (needs storage access)") }
            val root = Environment.getExternalStorageDirectory().absolutePath
            items(folders, key = { it }) { path ->
                val on = path in protected
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(path.removePrefix("$root/"), fontWeight = if (path.count { it == '/' } - root.count { it == '/' } == 1) FontWeight.SemiBold else FontWeight.Normal)
                    }
                    Switch(checked = on, onCheckedChange = { vm.setProtected(path, it) })
                }
            }
            if (protected.any { it !in folders } && folders.isNotEmpty()) {
                item {
                    TextButton(onClick = { protected.filter { it !in folders }.forEach { vm.setProtected(it, false) } }) {
                        Text("Remove folders that no longer exist")
                    }
                }
            }
        }
    }
}

/** Top-level folders and one level below them (e.g. "DCIM", "DCIM/Camera"). */
private fun listFolders(): List<String> {
    val root = Environment.getExternalStorageDirectory()
    val out = ArrayList<String>()
    root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") && it.name != "Android" }?.sortedBy { it.name.lowercase() }
        ?.forEach { top ->
            out.add(top.absolutePath)
            top.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() }
                ?.forEach { out.add(it.absolutePath) }
        }
    // WhatsApp lives under Android/media
    listOf("Android/media/com.whatsapp/WhatsApp/Media", "Android/media/com.whatsapp.w4b/WhatsApp Business/Media")
        .map { File(root, it) }.filter { it.isDirectory }
        .forEach { wa -> wa.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.forEach { out.add(it.absolutePath) } }
    return out
}
