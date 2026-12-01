package com.cleanspace.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat

class Settings(context: Context) {
    private val sp = context.getSharedPreferences("cleanspace", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboardingDone", false)
        set(v) = sp.edit().putBoolean("onboardingDone", v).apply()

    /** Days files stay in the Recycle bin. 0 = bin off (delete right away). */
    var binDays: Int
        get() = sp.getInt("binDays", 7)
        set(v) = sp.edit().putInt("binDays", v).apply()

    /** 0 relaxed, 1 normal, 2 strict. */
    var blurLevel: Int
        get() = sp.getInt("blurLevel", 1)
        set(v) = sp.edit().putInt("blurLevel", v).apply()

    var screenshotDays: Int
        get() = sp.getInt("screenshotDays", 30)
        set(v) = sp.edit().putInt("screenshotDays", v).apply()

    var largeMb: Int
        get() = sp.getInt("largeMb", 100)
        set(v) = sp.edit().putInt("largeMb", v).apply()

    var downloadDays: Int
        get() = sp.getInt("downloadDays", 60)
        set(v) = sp.edit().putInt("downloadDays", v).apply()

    /** "system", "light" or "dark". */
    var theme: String
        get() = sp.getString("theme", "system") ?: "system"
        set(v) = sp.edit().putString("theme", v).apply()

    /** Folders that are never scanned or cleaned (full paths). */
    var protectedFolders: Set<String>
        get() = sp.getStringSet("protected", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("protected", v.toSet()).apply()
}

/** What the app may read and delete right now. */
data class Access(val full: Boolean, val media: Boolean) {
    companion object {
        fun read(context: Context): Access {
            fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
            val full = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                granted(Manifest.permission.READ_EXTERNAL_STORAGE) && granted(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            val media = full || if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                granted(Manifest.permission.READ_MEDIA_IMAGES)
            } else {
                granted(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            return Access(full, media)
        }
    }
}
