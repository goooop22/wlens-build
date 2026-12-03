package com.wannoous.wlens

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.wannoous.wlens.qr.QrScanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrTest {
    private fun render(text: String, size: Int, pad: Int, dark: Int, light: Int): Triple<IntArray, Int, Int> {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val w = size + 2 * pad
        val px = IntArray(w * w) { light }
        for (y in 0 until size) for (x in 0 until size) if (m.get(x, y)) px[(y + pad) * w + x + pad] = dark
        return Triple(px, w, w)
    }

    @Test fun findsQr() {
        val (px, w, h) = render("https://example.com/pay?id=123", 300, 40, 0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        assertTrue(QrScanner.hasQr(px, w, h))
    }

    @Test fun findsLightOnDark() {
        val (px, w, h) = render("WIFI:S:home;T:WPA;P:secret;;", 300, 40, 0xFFFFFFFF.toInt(), 0xFF101010.toInt())
        assertTrue(QrScanner.hasQr(px, w, h))
    }

    @Test fun plainImageHasNone() {
        val w = 300; val h = 300
        val px = IntArray(w * h) { if ((it % w + it / w) % 7 < 3) 0xFF202020.toInt() else 0xFFE0E0E0.toInt() }
        assertFalse(QrScanner.hasQr(px, w, h))
    }
}
