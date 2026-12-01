package com.cleanspace.scan

import java.util.Locale

enum class Category(
    val title: String,
    val emoji: String,
    val hint: String,
    /** Shown as a photo grid (true) or a file list (false). */
    val grid: Boolean,
    /** Items come in groups with one "best" photo to keep. */
    val grouped: Boolean,
    /** Needs "All files access" to be found. */
    val needsFullAccess: Boolean,
) {
    DUPLICATES("Duplicate photos", "🧬", "Exact copies. The original in each group is kept.", true, true, false),
    SIMILAR("Similar photos", "🖼️", "Burst and look-alike shots. The sharpest one in each group is kept.", true, true, false),
    BLURRY("Blurry photos", "🌫️", "Out-of-focus or shaky photos, by blur level.", true, false, false),
    DARK("Dark photos", "🌑", "Black or pocket shots taken by mistake.", true, false, false),
    SCREENSHOTS("Screenshots", "📱", "Old screenshots are selected; recent ones are not.", true, false, false),
    WHATSAPP("WhatsApp", "💬", "Forwards, videos, voice notes and statuses. Sent copies and old statuses are selected.", false, false, true),
    LARGE_FILES("Large files", "📦", "Big files and videos, biggest first. Nothing is selected for you.", false, false, true),
    DOWNLOADS("Old downloads", "⬇️", "APK installers are selected; other old downloads are for you to pick.", false, false, true),
    JUNK("Empty folders & junk", "🧹", "Empty folders, empty files and thumbnail cache. Safe to remove.", false, false, true),
}

enum class Kind(val emoji: String) {
    IMAGE("🖼️"), VIDEO("🎬"), AUDIO("🎵"), DOC("📄"), APK("📦"), ARCHIVE("🗜️"), FOLDER("📁"), OTHER("📎")
}

data class CleanItem(
    val path: String,
    val size: Long,
    /** Last modified, milliseconds. */
    val modified: Long,
    val kind: Kind,
    /** Group number for duplicates / similar photos, else -1. */
    val group: Int = -1,
    /** The photo kept in its group. */
    val keep: Boolean = false,
    /** Sharpness score (higher = sharper). */
    val score: Float? = null,
    /** e.g. "High blur", "Voice notes · Sent", "APK file". */
    val label: String? = null,
) {
    val name: String get() = path.substringAfterLast('/')
    val folder: String get() = path.substringBeforeLast('/').substringAfterLast('/')
}

data class ScanResult(
    val time: Long,
    val categories: Map<Category, List<CleanItem>>,
    val preselected: Map<Category, Set<String>>,
    val photosOnly: Boolean,
)

/** Pure helpers for sorting files into types. Unit-tested. */
object Classify {
    private val images = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")
    private val videos = setOf("mp4", "mkv", "3gp", "mov", "avi", "webm", "m4v")
    private val audio = setOf("mp3", "m4a", "aac", "opus", "ogg", "wav", "amr", "flac")
    private val docs = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "odt")
    private val archives = setOf("zip", "rar", "7z", "tar", "gz")

    fun kindOf(name: String): Kind {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            in images -> Kind.IMAGE
            in videos -> Kind.VIDEO
            in audio -> Kind.AUDIO
            in docs -> Kind.DOC
            in archives -> Kind.ARCHIVE
            "apk", "xapk", "apks" -> Kind.APK
            else -> Kind.OTHER
        }
    }

    fun isScreenshot(path: String): Boolean {
        val p = path.lowercase(Locale.ROOT)
        return "/screenshots/" in p || p.substringAfterLast('/').startsWith("screenshot")
    }

    /** "Images", "Voice notes · Sent", "Status"… or null if the file is not WhatsApp media. */
    fun whatsappLabel(path: String): String? {
        val marker = listOf("/WhatsApp/Media/", "/WhatsApp Business/Media/").firstOrNull { path.contains(it) } ?: return null
        val rest = path.substringAfter(marker)
        val folder = rest.substringBefore('/')
        if (path.endsWith("/.nomedia")) return null
        val base = when (folder) {
            "WhatsApp Images", "WhatsApp Business Images" -> "Images"
            "WhatsApp Video", "WhatsApp Business Video" -> "Videos"
            "WhatsApp Voice Notes", "WhatsApp Business Voice Notes" -> "Voice notes"
            "WhatsApp Audio", "WhatsApp Business Audio" -> "Audio"
            "WhatsApp Documents", "WhatsApp Business Documents" -> "Documents"
            "WhatsApp Stickers", "WhatsApp Business Stickers" -> "Stickers"
            "WhatsApp Animated Gifs", "WhatsApp Business Animated Gifs" -> "GIFs"
            ".Statuses" -> "Status"
            else -> "Other"
        }
        return if ("/Sent/" in rest) "$base · Sent" else base
    }

    /** WhatsApp items that are safe to pre-select: statuses others posted, and copies of things you sent. */
    fun whatsappPreselect(label: String): Boolean = label == "Status" || label.endsWith("· Sent")
}
