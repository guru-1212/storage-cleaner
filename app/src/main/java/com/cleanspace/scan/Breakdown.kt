package com.cleanspace.scan

import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What is using the storage, for the bar on the Home screen. */
data class Breakdown(val total: Long, val used: Long, val free: Long, val parts: List<Pair<String, Long>>)

object StorageBreakdown {

    suspend fun load(context: Context): Breakdown = withContext(Dispatchers.IO) {
        val (total, free) = Storage.stat()
        val used = (total - free).coerceAtLeast(0L)
        var photos = 0L
        var videos = 0L
        var audio = 0L
        var whatsapp = 0L
        var files = 0L
        runCatching {
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf("_data", "_size", "media_type"),
                null,
                null,
                null,
            )
        }.getOrNull()?.use { c ->
            val iPath = c.getColumnIndex("_data")
            val iSize = c.getColumnIndex("_size")
            val iType = c.getColumnIndex("media_type")
            while (c.moveToNext()) {
                val size = if (iSize >= 0) c.getLong(iSize) else 0L
                if (size <= 0) continue
                val path = if (iPath >= 0) c.getString(iPath) ?: "" else ""
                if (path.contains("/Android/data/")) continue
                when {
                    path.contains("/WhatsApp") -> whatsapp += size
                    else -> when (if (iType >= 0) c.getInt(iType) else 0) {
                        1 -> photos += size
                        3 -> videos += size
                        2 -> audio += size
                        else -> files += size
                    }
                }
            }
        }
        val known = photos + videos + audio + whatsapp + files
        val other = (used - known).coerceAtLeast(0L)
        Breakdown(
            total, used, free,
            listOf(
                "Photos" to photos,
                "Videos" to videos,
                "WhatsApp" to whatsapp,
                "Audio" to audio,
                "Documents & files" to files,
                "Apps & system" to other,
            ),
        )
    }
}
