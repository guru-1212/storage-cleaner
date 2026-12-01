package com.cleanspace.scan

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.os.StatFs
import com.cleanspace.data.BinEntry
import com.cleanspace.data.CleanDb
import com.cleanspace.data.CleanHistory
import com.cleanspace.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class CleanOutcome(
    val category: String,
    val count: Int,
    val bytes: Long,
    val failed: Int,
    val toBin: Boolean,
    val totalBytes: Long,
    val freeBefore: Long,
    val freeAfter: Long,
    val binIds: List<Long>,
    val cleanedPaths: Set<String>,
)

/** Phone storage numbers. */
object Storage {
    /** Total and free bytes of the phone's internal storage. */
    fun stat(): Pair<Long, Long> = runCatching {
        val s = StatFs(Environment.getDataDirectory().path)
        s.totalBytes to s.availableBytes
    }.getOrDefault(0L to 0L)
}

/** Moves files to the Recycle bin (or deletes them), restores them, and empties the bin. */
class Cleaner(private val context: Context, private val db: CleanDb, private val settings: Settings) {

    private fun binDir(): File = File(context.getExternalFilesDir(null) ?: context.filesDir, "bin").apply { mkdirs() }

    suspend fun clean(category: Category, items: List<CleanItem>): CleanOutcome = withContext(Dispatchers.IO) {
        val (total, freeBefore) = Storage.stat()
        val useBin = settings.binDays > 0
        val now = System.currentTimeMillis()
        val cleaned = HashSet<String>()
        val binIds = ArrayList<Long>()
        val touched = ArrayList<String>()
        var bytes = 0L
        var failed = 0

        // Folders last, so a folder emptied by this clean can go too.
        for (item in items.sortedBy { if (it.kind == Kind.FOLDER) 1 else 0 }) {
            val file = File(item.path)
            if (!file.exists()) {
                cleaned.add(item.path)
                continue
            }
            if (item.kind == Kind.FOLDER) {
                if (file.listFiles().isNullOrEmpty() && file.delete()) cleaned.add(item.path) else failed++
                continue
            }
            val ok = if (useBin) {
                val target = File(binDir(), UUID.randomUUID().toString().take(8) + "_" + file.name)
                if (move(file, target)) {
                    binIds.add(
                        db.bin().insert(BinEntry(0, item.path, target.absolutePath, item.size, now, item.kind.name)),
                    )
                    true
                } else {
                    false
                }
            } else {
                file.delete()
            }
            if (ok) {
                cleaned.add(item.path)
                touched.add(item.path)
                bytes += item.size
            } else {
                failed++
            }
        }
        rescan(touched)
        db.history().insert(CleanHistory(0, now, cleaned.size, bytes, useBin, category.title))
        val freeAfter = Storage.stat().second
        CleanOutcome(category.title, cleaned.size, bytes, failed, useBin, total, freeBefore, freeAfter, binIds, cleaned)
    }

    /** Puts files back where they were. Returns how many were restored. */
    suspend fun restore(entries: List<BinEntry>): Int = withContext(Dispatchers.IO) {
        var ok = 0
        val done = ArrayList<Long>()
        val touched = ArrayList<String>()
        for (e in entries) {
            val src = File(e.binPath)
            if (!src.exists()) {
                done.add(e.id)
                continue
            }
            var dst = File(e.originalPath)
            dst.parentFile?.mkdirs()
            if (dst.exists()) dst = File(dst.parentFile, dst.nameWithoutExtension + " (restored)." + dst.extension)
            if (move(src, dst)) {
                ok++
                done.add(e.id)
                touched.add(dst.absolutePath)
            }
        }
        db.bin().deleteIds(done)
        rescan(touched)
        ok
    }

    suspend fun deleteForever(entries: List<BinEntry>) = withContext(Dispatchers.IO) {
        entries.forEach { File(it.binPath).delete() }
        db.bin().deleteIds(entries.map { it.id })
    }

    /** Removes files whose bin time is over. Called when the app starts. */
    suspend fun purgeExpired() {
        val days = settings.binDays
        val cutoff = System.currentTimeMillis() - (if (days <= 0) 0L else days * 86_400_000L)
        deleteForever(db.bin().olderThan(cutoff))
    }

    private fun move(src: File, dst: File): Boolean {
        if (src.renameTo(dst)) return true
        return runCatching {
            src.copyTo(dst, overwrite = true)
            if (!src.delete()) {
                dst.delete()
                false
            } else {
                true
            }
        }.getOrDefault(false)
    }

    /** Tells the Gallery that files were removed or came back. */
    private fun rescan(paths: List<String>) {
        if (paths.isEmpty()) return
        // The media scanner removes entries for missing files and adds restored ones.
        runCatching { MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null) }
    }
}
