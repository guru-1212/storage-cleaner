package com.cleanspace.scan

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Photo checks done on the phone, no AI service. Pure Kotlin so it can be unit-tested.
 * All functions take a grayscale image: one 0–255 value per pixel, row by row.
 */
object ImageMath {

    fun toGray(argb: IntArray): IntArray = IntArray(argb.size) { i ->
        val c = argb[i]
        (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
    }

    /** Sharpness: variance of the Laplacian (edge strength). Blurry photos have few strong edges, so a low value. */
    fun laplacianVariance(gray: IntArray, w: Int, h: Int): Double {
        if (w < 3 || h < 3) return 0.0
        var sum = 0.0
        var sumSq = 0.0
        var n = 0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val v = (4 * gray[i] - gray[i - 1] - gray[i + 1] - gray[i - w] - gray[i + w]).toDouble()
                sum += v
                sumSq += v * v
                n++
            }
        }
        val mean = sum / n
        return sumSq / n - mean * mean
    }

    /** Average brightness and contrast (standard deviation). */
    fun meanAndStd(gray: IntArray): Pair<Double, Double> {
        if (gray.isEmpty()) return 0.0 to 0.0
        var sum = 0.0
        var sumSq = 0.0
        for (g in gray) {
            sum += g
            sumSq += g.toDouble() * g
        }
        val mean = sum / gray.size
        return mean to sqrt(max(0.0, sumSq / gray.size - mean * mean))
    }

    /**
     * Difference hash: shrinks the photo to 9×8 and records whether each pixel is brighter than its neighbour.
     * Look-alike photos get hashes that differ in only a few bits.
     */
    fun dHash(gray: IntArray, w: Int, h: Int): Long {
        val small = IntArray(72)
        for (by in 0 until 8) {
            for (bx in 0 until 9) {
                val x0 = min(w - 1, bx * w / 9)
                val x1 = min(w, max(x0 + 1, (bx + 1) * w / 9))
                val y0 = min(h - 1, by * h / 8)
                val y1 = min(h, max(y0 + 1, (by + 1) * h / 8))
                var s = 0L
                var c = 0
                for (y in y0 until y1) for (x in x0 until x1) {
                    s += gray[y * w + x]
                    c++
                }
                small[by * 9 + bx] = if (c == 0) 0 else (s / c).toInt()
            }
        }
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                if (small[y * 9 + x] < small[y * 9 + x + 1]) hash = hash or (1L shl bit)
                bit++
            }
        }
        return hash
    }

    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /** 0 = relaxed (only very blurry), 1 = normal, 2 = strict. Calibrated for a 512-pixel-wide copy. */
    fun blurThreshold(level: Int): Double = when (level) {
        0 -> 40.0
        2 -> 110.0
        else -> 70.0
    }

    /** "High blur" / "Medium blur" / "Low blur", or null if the photo is sharp enough. */
    fun blurLabel(score: Double, threshold: Double): String? = when {
        score < threshold * 0.4 -> "High blur"
        score < threshold * 0.7 -> "Medium blur"
        score < threshold -> "Low blur"
        else -> null
    }

    fun isDark(mean: Double, std: Double): Boolean = mean < 22.0 && std < 18.0
}

/** Human-friendly sizes and dates. */
object Fmt {
    fun bytes(b: Long): String {
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        return when {
            b < kb -> "$b B"
            b < mb -> String.format(java.util.Locale.US, "%.0f KB", b / kb)
            b < 100 * mb -> String.format(java.util.Locale.US, "%.1f MB", b / mb)
            b < gb -> String.format(java.util.Locale.US, "%.0f MB", b / mb)
            b < 100 * gb -> String.format(java.util.Locale.US, "%.1f GB", b / gb)
            else -> String.format(java.util.Locale.US, "%.0f GB", b / gb)
        }
    }

    fun daysAgo(time: Long, now: Long = System.currentTimeMillis()): String {
        val days = ((now - time) / 86_400_000L).toInt()
        return when {
            days <= 0 -> "today"
            days == 1 -> "yesterday"
            days < 30 -> "$days days ago"
            days < 365 -> "${days / 30} months ago"
            else -> "${days / 365} years ago"
        }
    }
}
