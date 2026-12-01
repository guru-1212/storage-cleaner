package com.cleanspace.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import com.cleanspace.data.CleanDb
import com.cleanspace.data.ImageAnalysis
import com.cleanspace.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt

class Scanner(private val context: Context, private val db: CleanDb, private val settings: Settings) {

    data class Progress(val phase: String, val done: Int, val total: Int)

    private data class Img(val path: String, val size: Long, val modified: Long, val taken: Long, val width: Int, val height: Int)

    suspend fun scan(fullAccess: Boolean, onProgress: (Progress) -> Unit): ScanResult = withContext(Dispatchers.IO) {
        val protectedDirs = settings.protectedFolders
        fun isProtected(p: String) = protectedDirs.any { p == it || p.startsWith("$it/") }
        val now = System.currentTimeMillis()
        val categories = LinkedHashMap<Category, List<CleanItem>>()
        val pre = HashMap<Category, Set<String>>()

        // ---- 1. Photos (MediaStore) ----
        onProgress(Progress("Finding photos…", 0, 0))
        val images = queryImages().filter { !isProtected(it.path) && !it.path.contains("/Android/data/") }

        // ---- 2. Check each photo (cached results are reused) ----
        val cache = db.analysis().all().associateBy { it.path }
        val analysis = HashMap<String, ImageAnalysis>()
        val todo = ArrayList<Img>()
        for (img in images) {
            val c = cache[img.path]
            if (c != null && c.size == img.size && c.modified == img.modified) analysis[img.path] = c else todo.add(img)
        }
        var done = 0
        val total = todo.size
        val fresh = ArrayList<ImageAnalysis>()
        for (chunk in todo.chunked(4)) {
            coroutineContext.ensureActive()
            val results = coroutineScope {
                chunk.map { img -> async(Dispatchers.Default) { analyze(img) } }.awaitAll()
            }
            results.filterNotNull().forEach {
                analysis[it.path] = it
                fresh.add(it)
            }
            done += chunk.size
            if (fresh.size >= 100) {
                db.analysis().putAll(fresh.toList())
                fresh.clear()
            }
            onProgress(Progress("Checking photos…", done, total))
        }
        if (fresh.isNotEmpty()) db.analysis().putAll(fresh)

        // ---- 3. Duplicates (same content) ----
        onProgress(Progress("Looking for duplicates…", 0, 0))
        val dupItems = ArrayList<CleanItem>()
        val dupRemoved = HashSet<String>()
        var groupNo = 0
        for ((_, sameSize) in images.filter { it.size > 0 }.groupBy { it.size }) {
            if (sameSize.size < 2) continue
            coroutineContext.ensureActive()
            val byHash = sameSize.mapNotNull { img -> md5(img.path)?.let { it to img } }.groupBy({ it.first }, { it.second })
            for ((_, group) in byHash) {
                if (group.size < 2) continue
                val keep = group.sortedWith(compareBy<Img>({ if ("/DCIM/" in it.path) 0 else 1 }, { it.modified })).first()
                for (img in group) {
                    val isKeep = img === keep
                    if (!isKeep) dupRemoved.add(img.path)
                    dupItems.add(CleanItem(img.path, img.size, img.modified, Kind.IMAGE, groupNo, isKeep, analysis[img.path]?.sharpness))
                }
                groupNo++
            }
        }
        add(categories, pre, Category.DUPLICATES, dupItems) { !it.keep }

        // ---- 4. Similar photos (look-alike, taken close in time) ----
        onProgress(Progress("Grouping similar photos…", 0, 0))
        val candidates = images.filter { it.path !in dupRemoved && analysis[it.path] != null && !Classify.isScreenshot(it.path) }
            .sortedBy { if (it.taken > 0) it.taken else it.modified }
        val parent = IntArray(candidates.size) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }
        for (i in candidates.indices) {
            val a = candidates[i]
            val ta = if (a.taken > 0) a.taken else a.modified
            val ha = analysis.getValue(a.path).dhash
            var j = i + 1
            while (j < candidates.size && j - i <= 40) {
                val b = candidates[j]
                val tb = if (b.taken > 0) b.taken else b.modified
                if (tb - ta > SIMILAR_WINDOW_MS) break
                if (ImageMath.hamming(ha, analysis.getValue(b.path).dhash) <= SIMILAR_MAX_BITS) {
                    parent[find(j)] = find(i)
                }
                j++
            }
        }
        val simItems = ArrayList<CleanItem>()
        candidates.indices.groupBy { find(it) }.values.filter { it.size >= 2 }.forEach { idx ->
            val group = idx.map { candidates[it] }
            val best = group.maxWith(
                compareBy<Img>({ analysis[it.path]?.sharpness ?: 0f }, { it.width.toLong() * it.height }),
            )
            for (img in group) {
                simItems.add(
                    CleanItem(img.path, img.size, img.modified, Kind.IMAGE, groupNo, img === best, analysis[img.path]?.sharpness),
                )
            }
            groupNo++
        }
        add(categories, pre, Category.SIMILAR, simItems) { !it.keep }

        // ---- 5. Blurry, dark, screenshots ----
        val threshold = ImageMath.blurThreshold(settings.blurLevel)
        val blurItems = ArrayList<CleanItem>()
        val darkItems = ArrayList<CleanItem>()
        val shotItems = ArrayList<CleanItem>()
        val shotCutoff = now - settings.screenshotDays * DAY_MS
        for (img in images) {
            if (Classify.isScreenshot(img.path)) {
                shotItems.add(CleanItem(img.path, img.size, img.modified, Kind.IMAGE, label = Fmt.daysAgo(img.modified, now)))
                continue
            }
            val a = analysis[img.path] ?: continue
            if (max(img.width, img.height) in 1 until 400) continue // icons, stickers
            if (ImageMath.isDark(a.brightness.toDouble(), a.contrast.toDouble())) {
                darkItems.add(CleanItem(img.path, img.size, img.modified, Kind.IMAGE, score = a.sharpness, label = "Dark"))
                continue
            }
            val label = ImageMath.blurLabel(a.sharpness.toDouble(), threshold) ?: continue
            blurItems.add(CleanItem(img.path, img.size, img.modified, Kind.IMAGE, score = a.sharpness, label = label))
        }
        blurItems.sortBy { it.score ?: 0f }
        add(categories, pre, Category.BLURRY, blurItems) { it.label == "High blur" || it.label == "Medium blur" }
        add(categories, pre, Category.DARK, darkItems) { true }
        shotItems.sortBy { it.modified }
        add(categories, pre, Category.SCREENSHOTS, shotItems) { it.modified < shotCutoff }

        // ---- 6. Files (needs All files access) ----
        if (fullAccess) walkFiles(now, ::isProtected, categories, pre, onProgress)

        ScanResult(now, categories, pre, photosOnly = !fullAccess)
    }

    private inline fun add(
        categories: MutableMap<Category, List<CleanItem>>,
        pre: MutableMap<Category, Set<String>>,
        category: Category,
        items: List<CleanItem>,
        preselect: (CleanItem) -> Boolean,
    ) {
        if (items.isEmpty()) return
        categories[category] = items
        pre[category] = items.filter(preselect).map { it.path }.toSet()
    }

    private suspend fun walkFiles(
        now: Long,
        isProtected: (String) -> Boolean,
        categories: MutableMap<Category, List<CleanItem>>,
        pre: MutableMap<Category, Set<String>>,
        onProgress: (Progress) -> Unit,
    ) {
        val root = Environment.getExternalStorageDirectory()
        val rootPath = root.absolutePath
        val skip = setOf("$rootPath/Android/data", "$rootPath/Android/obb")
        val keepEmpty = setOf("Alarms", "DCIM", "Documents", "Download", "Movies", "Music", "Notifications", "Pictures",
            "Podcasts", "Ringtones", "Recordings", "Audiobooks", "Android").map { "$rootPath/$it" }.toSet()
        val largeLimit = settings.largeMb * 1024L * 1024L
        val downloadCutoff = now - settings.downloadDays * DAY_MS
        val downloadDir = "$rootPath/Download/"

        val wa = ArrayList<CleanItem>()
        val large = ArrayList<CleanItem>()
        val downloads = ArrayList<CleanItem>()
        val junk = ArrayList<CleanItem>()

        val stack = ArrayDeque<Pair<File, Int>>()
        stack.addLast(root to 0)
        var files = 0
        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (dir, depth) = stack.removeLast()
            val children = dir.listFiles() ?: continue
            val dirPath = dir.absolutePath
            if (children.isEmpty() && dirPath != rootPath && dirPath !in keepEmpty) {
                junk.add(CleanItem(dirPath, 0, dir.lastModified(), Kind.FOLDER, label = "Empty folder"))
                continue
            }
            for (f in children) {
                val p = f.absolutePath
                if (f.isDirectory) {
                    val n = f.name
                    if (p in skip || isProtected(p) || depth > 14) continue
                    if (n.startsWith(".") && n != ".thumbnails" && n != ".Statuses") continue
                    stack.addLast(f to depth + 1)
                    continue
                }
                if (isProtected(p)) continue
                files++
                if (files % 200 == 0) onProgress(Progress("Checking files…", files, 0))
                val name = f.name
                if (name == ".nomedia") continue
                val size = f.length()
                val modified = f.lastModified()
                val kind = Classify.kindOf(name)

                val waLabel = Classify.whatsappLabel(p)
                if (waLabel != null) wa.add(CleanItem(p, size, modified, kind, label = waLabel))

                if (size >= largeLimit) large.add(CleanItem(p, size, modified, kind, label = Fmt.daysAgo(modified, now)))

                if (p.startsWith(downloadDir)) {
                    if (kind == Kind.APK) {
                        downloads.add(CleanItem(p, size, modified, kind, label = "APK installer"))
                    } else if (modified < downloadCutoff) {
                        downloads.add(CleanItem(p, size, modified, kind, label = "Downloaded ${Fmt.daysAgo(modified, now)}"))
                    }
                }

                if (size == 0L) {
                    junk.add(CleanItem(p, 0, modified, kind, label = "Empty file"))
                } else if ("/.thumbnails/" in p) {
                    junk.add(CleanItem(p, size, modified, kind, label = "Thumbnail cache"))
                }
            }
        }

        wa.sortByDescending { it.size }
        large.sortByDescending { it.size }
        downloads.sortByDescending { it.size }
        junk.sortByDescending { it.size }
        add(categories, pre, Category.WHATSAPP, wa) { Classify.whatsappPreselect(it.label ?: "") }
        add(categories, pre, Category.LARGE_FILES, large) { false }
        add(categories, pre, Category.DOWNLOADS, downloads) { it.kind == Kind.APK }
        add(categories, pre, Category.JUNK, junk) { true }
    }

    private fun queryImages(): List<Img> {
        val out = ArrayList<Img>()
        val projection = arrayOf("_data", "_size", "date_modified", "datetaken", "width", "height")
        runCatching {
            context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, null, null, null)
        }.getOrNull()?.use { c ->
            val iPath = c.getColumnIndex("_data")
            val iSize = c.getColumnIndex("_size")
            val iMod = c.getColumnIndex("date_modified")
            val iTaken = c.getColumnIndex("datetaken")
            val iW = c.getColumnIndex("width")
            val iH = c.getColumnIndex("height")
            if (iPath < 0) return out
            while (c.moveToNext()) {
                val path = c.getString(iPath) ?: continue
                out.add(
                    Img(
                        path = path,
                        size = if (iSize >= 0) c.getLong(iSize) else 0L,
                        modified = if (iMod >= 0) c.getLong(iMod) * 1000L else 0L,
                        taken = if (iTaken >= 0) c.getLong(iTaken) else 0L,
                        width = if (iW >= 0) c.getInt(iW) else 0,
                        height = if (iH >= 0) c.getInt(iH) else 0,
                    ),
                )
            }
        }
        return out
    }

    /** Decodes a small copy (512 px wide) and measures sharpness, brightness and the look-alike hash. */
    private fun analyze(img: Img): ImageAnalysis? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(img.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= WORK_SIZE) sample *= 2
        val decoded = BitmapFactory.decodeFile(img.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@runCatching null
        val scale = WORK_SIZE.toFloat() / max(decoded.width, decoded.height)
        val bmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                max(3, (decoded.width * scale).roundToInt()),
                max(3, (decoded.height * scale).roundToInt()),
                true,
            )
        } else {
            decoded
        }
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        if (bmp !== decoded) bmp.recycle()
        decoded.recycle()
        val gray = ImageMath.toGray(pixels)
        val (mean, std) = ImageMath.meanAndStd(gray)
        ImageAnalysis(
            path = img.path,
            size = img.size,
            modified = img.modified,
            sharpness = ImageMath.laplacianVariance(gray, w, h).toFloat(),
            brightness = mean.toFloat(),
            contrast = std.toFloat(),
            dhash = ImageMath.dHash(gray, w, h),
        )
    }.getOrNull()

    private fun md5(path: String): String? = runCatching {
        val md = MessageDigest.getInstance("MD5")
        File(path).inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private companion object {
        const val WORK_SIZE = 512
        const val DAY_MS = 86_400_000L
        const val SIMILAR_WINDOW_MS = 15 * 60 * 1000L
        const val SIMILAR_MAX_BITS = 6
    }
}
