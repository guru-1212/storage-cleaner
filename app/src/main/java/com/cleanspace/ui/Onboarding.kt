package com.cleanspace.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private data class Slide(val emoji: String, val title: String, val text: String)

private val slides = listOf(
    Slide("🧹", "Free up space in one tap", "Finds duplicate and blurry photos, old screenshots, WhatsApp junk, big files and more."),
    Slide("🛡️", "Nothing is deleted without your OK", "You see every photo and file first. Deleted items wait 7 days in the Recycle bin, so you can undo."),
    Slide("🔒", "Private by design", "No internet permission, no ads, no account. Your photos never leave your phone."),
)

@Composable
fun OnboardingFlow(vm: MainViewModel) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    if (page < slides.size) {
        Scaffold { inner ->
            Column(
                Modifier.fillMaxSize().padding(inner).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { page = slides.size }) { Text("Skip") }
                }
                Spacer(Modifier.weight(1f))
                Crossfade(targetState = page, label = "slide") { p ->
                    val s = slides[p]
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(120.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) { Text(s.emoji, fontSize = 52.sp) }
                        Spacer(Modifier.height(28.dp))
                        Text(
                            s.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            s.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    slides.indices.forEach { i ->
                        Box(
                            Modifier.height(8.dp).width(if (i == page) 22.dp else 8.dp).clip(RoundedCornerShape(50))
                                .background(
                                    if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = { page++ },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text(if (page == slides.lastIndex) "Get started" else "Next", fontWeight = FontWeight.SemiBold) }
            }
        }
    } else {
        PermissionScreen(vm, onDone = { vm.finishOnboarding() })
    }
}

fun openAllFilesAccess(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    try {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")),
        )
    } catch (e: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
    }
}

/** Asks for storage access and explains why. Used on first launch and from Settings. */
@Composable
fun PermissionScreen(vm: MainViewModel, onDone: () -> Unit, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val access by vm.access.collectAsStateWithLifecycle()
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshAccess()
    }
    val legacyFull = Build.VERSION.SDK_INT < Build.VERSION_CODES.R

    Scaffold { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (onBack != null) ScreenHeader("Storage access", onBack = onBack) else Spacer(Modifier.height(24.dp))
            Box(
                Modifier.size(84.dp).clip(RoundedCornerShape(26.dp)).background(cs.primaryContainer).align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center,
            ) { Text("📂", fontSize = 38.sp) }
            Text(
                "Let CleanSpace see your files",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            SmallText(
                "CleanSpace needs to read your storage to find what can be removed. It only deletes what you select, " +
                    "and it has no internet access.",
                Modifier.fillMaxWidth(),
            )

            PCard(color = if (access.full) cs.primaryContainer else cs.surface) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (access.full) "✅" else "⭐", fontSize = 22.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Full clean (recommended)", fontWeight = FontWeight.SemiBold)
                        SmallText(
                            if (legacyFull) "Allow storage access: photos, WhatsApp, large files, downloads and junk."
                            else "\"All files access\": photos, WhatsApp, large files, downloads and junk. " +
                                "Needed to delete files.",
                        )
                    }
                }
                if (!access.full) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (legacyFull) {
                                launcher.launch(
                                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
                                )
                            } else {
                                openAllFilesAccess(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text(if (legacyFull) "Allow storage access" else "Allow All files access") }
                    if (!legacyFull) {
                        SmallText(
                            "On the next screen, find CleanSpace and turn on \"Allow access to manage all files\". Then come back.",
                            Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            if (!access.full && !legacyFull) {
                PCard(color = if (access.media) cs.primaryContainer else cs.surface) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (access.media) "✅" else "🖼️", fontSize = 22.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Photos only", fontWeight = FontWeight.SemiBold)
                            SmallText("Finds duplicate, similar, blurry and dark photos and screenshots. Cleaning still needs full access.")
                        }
                    }
                    if (!access.media) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                launcher.launch(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                                    } else {
                                        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                                    },
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Allow photos only") }
                    }
                }
            }

            PCard(color = extra.warnBg) {
                Text("🛡️  Your safety", fontWeight = FontWeight.SemiBold, color = extra.warn)
                SmallText(
                    "Nothing is deleted automatically. Removed items stay in the Recycle bin for 7 days. " +
                        "System files and app data are never touched.",
                    color = extra.warn,
                )
            }

            Button(
                onClick = onDone,
                enabled = access.media,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (access.media) "Continue" else "Allow access to continue", fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(16.dp))
        }
    }
}
