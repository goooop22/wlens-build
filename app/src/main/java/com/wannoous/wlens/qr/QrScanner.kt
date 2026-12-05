package com.wannoous.wlens.qr

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.InvertedLuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

/** Finds a QR code in a screenshot or a photo (ZXing, on-device, QR only). */
object QrScanner {
    private const val MAX_DIM = 1600
    private val hints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
    )

    /** True when the bitmap holds a readable QR code (also light-on-dark ones). */
    fun hasQr(b: Bitmap): Boolean {
        return try {
            var bm = b
            val m = maxOf(b.width, b.height)
            if (m > MAX_DIM) {
                val s = MAX_DIM.toFloat() / m
                bm = Bitmap.createScaledBitmap(b, maxOf(1, (b.width * s).toInt()), maxOf(1, (b.height * s).toInt()), true)
            }
            val px = IntArray(bm.width * bm.height)
            bm.getPixels(px, 0, bm.width, 0, 0, bm.width, bm.height)
            val w = bm.width; val h = bm.height
            if (bm !== b) bm.recycle()
            hasQr(px, w, h)
        } catch (e: Throwable) { false }
    }

    /** Pure part (no Android classes), unit-tested. */
    fun hasQr(px: IntArray, w: Int, h: Int): Boolean {
        if (decode(px, w, h)) return true
        // Light ink on white paper (red print, a faded label, a washed-out phone photo) leaves the
        // binariser too little luminance between ink and paper, so retry once with the contrast
        // stretched over the whole range. Codes like that are readable to the eye but not to ZXing.
        return decode(stretched(px), w, h)
    }

    private fun decode(px: IntArray, w: Int, h: Int): Boolean {
        val src = RGBLuminanceSource(w, h, px)
        for (s in listOf(src, InvertedLuminanceSource(src))) {
            try {
                MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(s)), hints)
                return true
            } catch (e: Exception) { /* not found in this polarity */ }
        }
        return false
    }

    /** Luminance as grey pixels, with its 2%..98% percentile range stretched to 0..255. */
    internal fun stretched(px: IntArray): IntArray {
        val lum = IntArray(px.size)
        val hist = IntArray(256)
        for (i in px.indices) {
            val p = px[i]
            val v = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            lum[i] = v
            hist[v]++
        }
        val cut = px.size / 50
        var acc = 0
        var lo = 0
        for (i in 0..255) { acc += hist[i]; if (acc > cut) { lo = i; break } }
        acc = 0
        var hi = 255
        for (i in 255 downTo 0) { acc += hist[i]; if (acc > cut) { hi = i; break } }
        if (hi - lo < 8) return px
        val scale = 255.0 / (hi - lo)
        return IntArray(px.size) {
            var v = ((lum[it] - lo) * scale).toInt()
            if (v < 0) v = 0 else if (v > 255) v = 255
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
    }
}
