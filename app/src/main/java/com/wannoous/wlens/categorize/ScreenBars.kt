package com.wannoous.wlens.categorize

/** Status-bar / navigation-bar handling that does not depend on one phone model. */
object ScreenBars {
    /**
     * Pixel height of the status bar inside a screenshot of width [imgW] and height [imgH].
     * [devStatusPx] / [devWidthPx] come from the phone's own resources; when they do not fit the image
     * (screenshot from another device) a typical 24dp bar at 360dp wide is assumed.
     */
    fun statusPx(imgW: Int, imgH: Int, devStatusPx: Int, devWidthPx: Int): Int {
        val fallback = (imgW * 24f / 360f).toInt()
        if (devStatusPx <= 0 || devWidthPx <= 0) return fallback.coerceAtMost((imgH * 0.06f).toInt())
        val s = imgW.toFloat() / devWidthPx
        val px = if (s in 0.3f..4f) (devStatusPx * s).toInt() else fallback
        return px.coerceIn(0, (imgH * 0.08f).toInt())
    }

    /** True when the bottom [navPx] rows are a plain bar: one dominant colour that differs from the content above. */
    fun navLooksLikeBar(pix: IntArray, w: Int, h: Int, navPx: Int): Boolean {
        if (navPx <= 4 || navPx * 8 > h) return false
        fun chan(c: Int, sh: Int) = (c shr sh) and 0xFF
        fun median(y0: Int, y1: Int): Triple<Int, Int, Int> {
            val r = ArrayList<Int>(); val g = ArrayList<Int>(); val b = ArrayList<Int>()
            var y = y0
            while (y < y1) { var x = 0; while (x < w) { val c = pix[y * w + x]; r.add(chan(c, 16)); g.add(chan(c, 8)); b.add(chan(c, 0)); x += 3 }; y += 2 }
            r.sort(); g.sort(); b.sort()
            return Triple(r[r.size / 2], g[g.size / 2], b[b.size / 2])
        }
        val bar = median(h - navPx, h)
        val above = median(h - 2 * navPx, h - navPx)
        val diff = Math.abs(bar.first - above.first) + Math.abs(bar.second - above.second) + Math.abs(bar.third - above.third)
        if (diff < 8) return false
        var same = 0; var n = 0
        var y = h - navPx
        while (y < h) {
            var x = 0
            while (x < w) {
                val c = pix[y * w + x]
                n++
                if (Math.abs(chan(c, 16) - bar.first) + Math.abs(chan(c, 8) - bar.second) + Math.abs(chan(c, 0) - bar.third) <= 30) same++
                x += 3
            }
            y += 2
        }
        return n > 0 && same.toFloat() / n >= 0.85f
    }
}
