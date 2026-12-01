package com.cleanspace

import com.cleanspace.scan.Classify
import com.cleanspace.scan.Fmt
import com.cleanspace.scan.ImageMath
import com.cleanspace.scan.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanLogicTest {

    private fun flat(w: Int, h: Int, v: Int) = IntArray(w * h) { v }

    private fun checker(w: Int, h: Int, cell: Int) = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        if ((x / cell + y / cell) % 2 == 0) 0 else 255
    }

    @Test
    fun sharpnessFlatVsDetailed() {
        assertEquals(0.0, ImageMath.laplacianVariance(flat(64, 64, 128), 64, 64), 0.0001)
        assertTrue(ImageMath.laplacianVariance(checker(64, 64, 4), 64, 64) > 1000.0)
    }

    @Test
    fun blurLabels() {
        val t = ImageMath.blurThreshold(1)
        assertEquals("High blur", ImageMath.blurLabel(5.0, t))
        assertEquals("Medium blur", ImageMath.blurLabel(t * 0.5, t))
        assertEquals("Low blur", ImageMath.blurLabel(t * 0.9, t))
        assertNull(ImageMath.blurLabel(t * 2, t))
        assertTrue(ImageMath.blurThreshold(2) > ImageMath.blurThreshold(0))
    }

    @Test
    fun darkPhoto() {
        val (mean, std) = ImageMath.meanAndStd(flat(10, 10, 5))
        assertTrue(ImageMath.isDark(mean, std))
        val (m2, s2) = ImageMath.meanAndStd(checker(10, 10, 2))
        assertFalse(ImageMath.isDark(m2, s2))
    }

    @Test
    fun lookAlikeHash() {
        val a = checker(90, 80, 10)
        val b = a.copyOf().also { it[0] = 10 } // tiny change
        val c = checker(90, 80, 30)
        val ha = ImageMath.dHash(a, 90, 80)
        assertTrue(ImageMath.hamming(ha, ImageMath.dHash(b, 90, 80)) <= 2)
        assertTrue(ImageMath.hamming(ha, ImageMath.dHash(c, 90, 80)) > 6)
        // Very small images must not crash.
        ImageMath.dHash(flat(3, 3, 1), 3, 3)
    }

    @Test
    fun fileKinds() {
        assertEquals(Kind.IMAGE, Classify.kindOf("IMG_001.JPG"))
        assertEquals(Kind.VIDEO, Classify.kindOf("VID.mp4"))
        assertEquals(Kind.APK, Classify.kindOf("app.apk"))
        assertEquals(Kind.DOC, Classify.kindOf("bill.pdf"))
        assertEquals(Kind.OTHER, Classify.kindOf("noext"))
    }

    @Test
    fun screenshots() {
        assertTrue(Classify.isScreenshot("/storage/emulated/0/Pictures/Screenshots/a.png"))
        assertTrue(Classify.isScreenshot("/storage/emulated/0/DCIM/Screenshot_2026.jpg"))
        assertFalse(Classify.isScreenshot("/storage/emulated/0/DCIM/Camera/IMG_1.jpg"))
    }

    @Test
    fun whatsappLabels() {
        val base = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media"
        assertEquals("Images", Classify.whatsappLabel("$base/WhatsApp Images/IMG-1.jpg"))
        assertEquals("Images · Sent", Classify.whatsappLabel("$base/WhatsApp Images/Sent/IMG-2.jpg"))
        assertEquals("Voice notes", Classify.whatsappLabel("$base/WhatsApp Voice Notes/202648/PTT-1.opus"))
        assertEquals("Status", Classify.whatsappLabel("$base/.Statuses/abc.jpg"))
        assertNull(Classify.whatsappLabel("$base/WhatsApp Images/.nomedia"))
        assertNull(Classify.whatsappLabel("/storage/emulated/0/DCIM/Camera/a.jpg"))
        assertTrue(Classify.whatsappPreselect("Status"))
        assertTrue(Classify.whatsappPreselect("Videos · Sent"))
        assertFalse(Classify.whatsappPreselect("Images"))
    }

    @Test
    fun sizes() {
        assertEquals("512 B", Fmt.bytes(512))
        assertEquals("2 KB", Fmt.bytes(2048))
        assertEquals("1.5 MB", Fmt.bytes(1_572_864))
        assertEquals("640 MB", Fmt.bytes(640L * 1024 * 1024))
        assertEquals("1.8 GB", Fmt.bytes((1.8 * 1024 * 1024 * 1024).toLong()))
    }
}
