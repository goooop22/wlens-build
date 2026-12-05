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

    /** Red ink on white paper shot on a phone: ink and paper only ~47 levels apart, then soft. */
    private fun renderPrintedLowContrast(text: String, size: Int, pad: Int): Triple<IntArray, Int, Int> {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val w = size + 2 * pad
        val ink = 0xFF9C8A86.toInt()
        val paper = 0xFFC2BFBA.toInt()
        val raw = IntArray(w * w) { paper }
        for (y in 0 until size) for (x in 0 until size) if (m.get(x, y)) raw[(y + pad) * w + x + pad] = ink
        val px = IntArray(w * w)
        for (y in 0 until w) for (x in 0 until w) {
            var r = 0; var g = 0; var b = 0; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val yy = y + dy; val xx = x + dx
                if (yy < 0 || xx < 0 || yy >= w || xx >= w) continue
                val p = raw[yy * w + xx]
                r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
            }
            px[y * w + x] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        return Triple(px, w, w)
    }

    @Test fun findsPrintedLowContrastCode() {
        val text = "BEGIN:VCARD\nVERSION:3.0\nFN:Test Center\nN:Center;Test\nTEL;TYPE=CELL:01000000000\n" +
            "ADR:;;Test Street;Assiut;;;Egypt\nNOTE:low contrast print regression test\nEND:VCARD"
        val (px, w, h) = renderPrintedLowContrast(text, 260, 12)
        assertTrue(QrScanner.hasQr(px, w, h))
    }
}
