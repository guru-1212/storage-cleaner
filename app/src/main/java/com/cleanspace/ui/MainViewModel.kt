package com.cleanspace.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cleanspace.CleanApp
import com.cleanspace.data.Access
import com.cleanspace.data.BinEntry
import com.cleanspace.data.CleanHistory
import com.cleanspace.scan.Breakdown
import com.cleanspace.scan.Category
import com.cleanspace.scan.CleanItem
import com.cleanspace.scan.CleanOutcome
import com.cleanspace.scan.Cleaner
import com.cleanspace.scan.ScanResult
import com.cleanspace.scan.Scanner
import com.cleanspace.scan.Storage
import com.cleanspace.scan.StorageBreakdown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ScanState {
    data object Idle : ScanState
    data class Running(val phase: String, val done: Int, val total: Int) : ScanState
    data class Done(val result: ScanResult) : ScanState
    data class Failed(val message: String) : ScanState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CleanApp
    val settings = app.settings
    private val db = app.db
    private val scanner = Scanner(application, db, settings)
    private val cleaner = Cleaner(application, db, settings)

    val onboardingDone = MutableStateFlow(settings.onboardingDone)
    val access = MutableStateFlow(Access.read(application))
    val breakdown = MutableStateFlow<Breakdown?>(null)
    val scan = MutableStateFlow<ScanState>(ScanState.Idle)
    val selection = MutableStateFlow<Map<Category, Set<String>>>(emptyMap())
    val cleaning = MutableStateFlow(false)
    val lastClean = MutableStateFlow<CleanOutcome?>(null)
    val message = MutableStateFlow<String?>(null)

    val theme = MutableStateFlow(settings.theme)
    val binDays = MutableStateFlow(settings.binDays)
    val blurLevel = MutableStateFlow(settings.blurLevel)
    val screenshotDays = MutableStateFlow(settings.screenshotDays)
    val largeMb = MutableStateFlow(settings.largeMb)
    val downloadDays = MutableStateFlow(settings.downloadDays)
    val protectedFolders = MutableStateFlow(settings.protectedFolders)

    val bin: StateFlow<List<BinEntry>> = db.bin().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val history: StateFlow<List<CleanHistory>> =
        db.history().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var scanJob: Job? = null

    init {
        viewModelScope.launch { runCatching { cleaner.purgeExpired() } }
        refreshStorage()
    }

    fun refreshAccess() {
        val before = access.value
        access.value = Access.read(getApplication<Application>())
        if (before != access.value) refreshStorage()
    }

    fun refreshStorage() {
        viewModelScope.launch {
            breakdown.value = runCatching { StorageBreakdown.load(getApplication<Application>()) }.getOrNull()
        }
    }

    fun finishOnboarding() {
        settings.onboardingDone = true
        onboardingDone.value = true
    }

    // ---- Scan ----
    fun startScan() {
        if (scanJob?.isActive == true) return
        scan.value = ScanState.Running("Starting…", 0, 0)
        scanJob = viewModelScope.launch {
            try {
                val result = scanner.scan(access.value.full) { p -> scan.value = ScanState.Running(p.phase, p.done, p.total) }
                selection.value = result.preselected
                scan.value = ScanState.Done(result)
            } catch (e: CancellationException) {
                scan.value = ScanState.Idle
                throw e
            } catch (e: Exception) {
                scan.value = ScanState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scan.value = ScanState.Idle
    }

    fun items(category: Category): List<CleanItem> =
        (scan.value as? ScanState.Done)?.result?.categories?.get(category).orEmpty()

    fun selected(category: Category): Set<String> = selection.value[category].orEmpty()

    fun toggle(category: Category, path: String) {
        val cur = selected(category)
        setSelection(category, if (path in cur) cur - path else cur + path)
    }

    fun setSelection(category: Category, paths: Set<String>) {
        selection.value = selection.value + (category to paths)
    }

    // ---- Clean ----
    fun clean(category: Category) {
        val chosen = selected(category)
        val items = items(category).filter { it.path in chosen }
        if (items.isEmpty() || cleaning.value) return
        viewModelScope.launch {
            cleaning.value = true
            try {
                val out = cleaner.clean(category, items)
                removeFromResults(out.cleanedPaths)
                lastClean.value = out
                if (out.failed > 0) message.value = "${out.failed} items could not be removed."
            } catch (e: Exception) {
                message.value = "Clean failed: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                cleaning.value = false
                refreshStorage()
            }
        }
    }

    /** Empties the bin entries of the last clean, so the space is really freed. */
    fun freeNow() {
        val out = lastClean.value ?: return
        viewModelScope.launch {
            cleaning.value = true
            try {
                val entries = db.bin().byIds(out.binIds)
                cleaner.deleteForever(entries)
                val after = withContext(Dispatchers.IO) { Storage.stat().second }
                lastClean.value = out.copy(toBin = false, freeAfter = after)
            } finally {
                cleaning.value = false
                refreshStorage()
            }
        }
    }

    fun dismissSuccess() {
        lastClean.value = null
    }

    private fun removeFromResults(paths: Set<String>) {
        val done = scan.value as? ScanState.Done ?: return
        val r = done.result
        val cats = r.categories.mapValues { (_, list) -> list.filter { it.path !in paths } }.filterValues { it.isNotEmpty() }
        scan.value = ScanState.Done(r.copy(categories = cats))
        selection.value = selection.value.mapValues { (_, set) -> set - paths }
    }

    // ---- Recycle bin ----
    fun restore(ids: Set<Long>) {
        viewModelScope.launch {
            val n = cleaner.restore(db.bin().byIds(ids.toList()))
            message.value = "$n items restored."
            refreshStorage()
        }
    }

    fun deleteForever(ids: Set<Long>) {
        viewModelScope.launch {
            cleaner.deleteForever(db.bin().byIds(ids.toList()))
            message.value = "Deleted for good."
            refreshStorage()
        }
    }

    fun emptyBin() {
        viewModelScope.launch {
            cleaner.deleteForever(db.bin().all())
            message.value = "Recycle bin emptied."
            refreshStorage()
        }
    }

    // ---- Settings ----
    fun setTheme(v: String) { settings.theme = v; theme.value = v }
    fun setBinDays(v: Int) { settings.binDays = v; binDays.value = v }
    fun setBlurLevel(v: Int) { settings.blurLevel = v; blurLevel.value = v }
    fun setScreenshotDays(v: Int) { settings.screenshotDays = v; screenshotDays.value = v }
    fun setLargeMb(v: Int) { settings.largeMb = v; largeMb.value = v }
    fun setDownloadDays(v: Int) { settings.downloadDays = v; downloadDays.value = v }

    fun setProtected(path: String, on: Boolean) {
        val set = protectedFolders.value.toMutableSet()
        if (on) set.add(path) else set.remove(path)
        settings.protectedFolders = set
        protectedFolders.value = set.toSet()
    }
}
