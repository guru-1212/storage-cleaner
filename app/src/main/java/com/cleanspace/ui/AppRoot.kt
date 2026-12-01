package com.cleanspace.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanspace.scan.Category

enum class Tab { HOME, BIN, HISTORY, SETTINGS }

@Composable
fun AppRoot(vm: MainViewModel) {
    val context = LocalContext.current
    val onboardingDone by vm.onboardingDone.collectAsStateWithLifecycle()
    val lastClean by vm.lastClean.collectAsStateWithLifecycle()
    val cleaning by vm.cleaning.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val binDays by vm.binDays.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshAccess() }
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.message.value = null
        }
    }

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var reviewCat by rememberSaveable { mutableStateOf<String?>(null) }
    var previewPath by rememberSaveable { mutableStateOf<String?>(null) }
    var showProtected by rememberSaveable { mutableStateOf(false) }
    var showAccess by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        val out = lastClean
        val review = reviewCat?.let { name -> Category.entries.firstOrNull { it.name == name } }
        val preview = previewPath
        when {
            !onboardingDone -> OnboardingFlow(vm)
            out != null -> {
                BackHandler { vm.dismissSuccess() }
                SuccessScreen(out, binDays, onFreeNow = { vm.freeNow() }, onDone = {
                    vm.dismissSuccess()
                    previewPath = null
                })
            }
            showAccess -> {
                BackHandler { showAccess = false }
                PermissionScreen(vm, onDone = { showAccess = false }, onBack = { showAccess = false })
            }
            review != null && preview != null -> {
                BackHandler { previewPath = null }
                PreviewScreen(vm, review, preview, onBack = { previewPath = null })
            }
            review != null -> {
                BackHandler { reviewCat = null }
                ReviewScreen(
                    vm,
                    review,
                    onBack = { reviewCat = null },
                    openPreview = { previewPath = it },
                    openAccess = { showAccess = true },
                )
            }
            showProtected -> {
                BackHandler { showProtected = false }
                ProtectedFoldersScreen(vm, onBack = { showProtected = false })
            }
            else -> {
                BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }
                Tabs(
                    vm,
                    tab,
                    onTab = { tab = it },
                    openCategory = { reviewCat = it.name },
                    openProtected = { showProtected = true },
                    openAccess = { showAccess = true },
                )
            }
        }

        if (cleaning) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface).padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(14.dp))
                    Text("Cleaning…")
                }
            }
        }
    }
}

@Composable
private fun Tabs(
    vm: MainViewModel,
    tab: Tab,
    onTab: (Tab) -> Unit,
    openCategory: (Category) -> Unit,
    openProtected: () -> Unit,
    openAccess: () -> Unit,
) {
    val bin by vm.bin.collectAsStateWithLifecycle()
    val items: List<Triple<Tab, String, ImageVector>> = listOf(
        Triple(Tab.HOME, "Home", Icons.Filled.Home),
        Triple(Tab.BIN, if (bin.isEmpty()) "Bin" else "Bin (${bin.size})", Icons.Filled.Delete),
        Triple(Tab.HISTORY, "History", Icons.AutoMirrored.Filled.List),
        Triple(Tab.SETTINGS, "Settings", Icons.Filled.Settings),
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                items.forEach { (t, label, icon) ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { onTab(t) },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (tab) {
                Tab.HOME -> HomeScreen(vm, openCategory, openAccess)
                Tab.BIN -> BinScreen(vm)
                Tab.HISTORY -> HistoryScreen(vm)
                Tab.SETTINGS -> SettingsScreen(vm, openProtected, openAccess)
            }
        }
    }
}
