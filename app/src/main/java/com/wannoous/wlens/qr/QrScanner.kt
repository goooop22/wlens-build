package com.wannoous.wlens.qr

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.InvertedLuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

/** Finds a QR code in a screenshot (ZXing, on-device, QR only). */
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
        val src = RGBLuminanceSource(w, h, px)
        for (s in listOf(src, InvertedLuminanceSource(src))) {
            try {
                MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(s)), hints)
                return true
            } catch (e: Exception) { /* not found in this polarity */ }
        }
        return false
    }
}
