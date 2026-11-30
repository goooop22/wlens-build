package com.wannoous.wlens.data

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * PP-OCRv5 mobile (Arabic rec) running fully on-device via ONNX Runtime.
 * Port of the parity-proven reference pipeline (/tmp/ref_pipeline.py):
 * det.onnx (DB text detector, 960 max side) + rec_ar.onnx (Arabic PP-OCRv5 rec, 48px height, CTC).
 * cv2 ops are hand-rolled: connected components (union-find), convex hull + rotating calipers
 * min-area rect, homography + bilinear perspective warp, bilinear resize.
 */
object PaddleOcr {
    private const val TAG = "WLensOCR"

    @Volatile private var env: OrtEnvironment? = null
    @Volatile private var det: OrtSession? = null
    @Volatile private var rec: OrtSession? = null
    @Volatile private var dict: List<String> = emptyList()
    @Volatile var available = false
        private set

    @Synchronized
    fun init(context: Context): Boolean {
        if (available) return true
        if (det != null) return false // already tried and failed
        return try {
            val e = OrtEnvironment.getEnvironment()
            val so = OrtSession.SessionOptions().apply { setIntraOpNumThreads(4) }
            val detBytes = context.assets.open("paddle/det.onnx").use { it.readBytes() }
            val recBytes = context.assets.open("paddle/rec_ar.onnx").use { it.readBytes() }
            val d = e.createSession(detBytes, so) // mark attempted before rec, so a rec failure still counts as tried
            det = d
            val dictJson = context.assets.open("paddle/arabic_dict.json").use { it.readBytes().toString(Charsets.UTF_8) }
            val arr = JSONArray(dictJson)
            dict = (0 until arr.length()).map { arr.getString(it) }
            rec = e.createSession(recBytes, so)
            env = e
            available = true
            Log.i(TAG, "paddle ready: det=${detBytes.size}B rec=${recBytes.size}B dict=${dict.size} chars")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "paddle init failed: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    /** Full OCR of one bitmap; returns lines joined with \n, sorted top-to-bottom, right-to-left. */
    fun ocr(bmp: Bitmap): String {
        val d = det ?: return ""
        val r = rec ?: return ""
        val w0 = bmp.width
        val h0 = bmp.height
        val all = IntArray(w0 * h0)
        bmp.getPixels(all, 0, w0, 0, 0, w0, h0)
        val lines = ArrayList<String>()
        for (box in detect(d, all, w0, h0)) {
            val crop = cropQuad(all, w0, h0, box) ?: continue
            val t = recognize(r, crop.first, crop.second, crop.third).trim()
            if (t.isNotEmpty()) lines.add(t)
        }
        return lines.joinToString("\n")
    }

    /** ONNX Runtime JNI requires DIRECT buffers; FloatBuffer.wrap(array) aborts the process. */
    private fun directFloats(data: FloatArray): FloatBuffer {
        val fb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(data)
        fb.flip()
        return fb
    }

    // ---------- detection ----------

    /** Returns up to 1000 boxes, each 8 floats (x1,y1..x4,y4) in original image coords. */
    private fun detect(sess: OrtSession, pix: IntArray, w0: Int, h0: Int): List<FloatArray> {
        val e = env ?: return emptyList()
        val scale = 960f / max(w0, h0)
        val sw: Int
        val sh: Int
        val small: IntArray
        if (scale < 1f) {
            sw = (w0 * scale).toInt().coerceAtLeast(1)
            sh = (h0 * scale).toInt().coerceAtLeast(1)
            small = resizeBilinear(pix, w0, h0, sw, sh)
        } else {
            sw = w0; sh = h0; small = pix
        }
        val rows = ceil(sh / 32.0).toInt() * 32
        val cols = ceil(sw / 32.0).toInt() * 32
        val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
        val std = floatArrayOf(0.229f, 0.224f, 0.225f)
        // channel order B,G,R to replicate the parity-proven cv2 pipeline
        val input = FloatArray(3 * rows * cols)
        for (y in 0 until sh) {
            val off = y * sw
            val coff = y * cols
            for (x in 0 until sw) {
                val c = small[off + x]
                val idx = coff + x
                input[idx] = (((c and 0xFF) / 255f) - mean[0]) / std[0]
                input[rows * cols + idx] = ((((c shr 8) and 0xFF) / 255f) - mean[1]) / std[1]
                input[2 * rows * cols + idx] = ((((c shr 16) and 0xFF) / 255f) - mean[2]) / std[2]
            }
        }
        val prob = FloatArray(rows * cols)
        OnnxTensor.createTensor(e, directFloats(input), longArrayOf(1, 3, rows.toLong(), cols.toLong())).use { tensor ->
            sess.run(mapOf("x" to tensor)).use { result ->
                val ot = result[0] as OnnxTensor
                ot.floatBuffer.get(prob)
            }
        }

        // binary mask over the real (unpadded) area
        val mask = ByteArray(sw * sh)
        for (y in 0 until sh) {
            val off = y * sw
            val poff = y * cols
            for (x in 0 until sw) if (prob[poff + x] > 0.3f) mask[off + x] = 1
        }

        // connected components, 4-connectivity, union-find
        val parent = IntArray(sw * sh) { it }
        fun find(a: Int): Int {
            var r = a
            while (parent[r] != r) r = parent[r]
            var c = a
            while (parent[c] != r) { val n = parent[c]; parent[c] = r; c = n }
            return r
        }
        for (y in 0 until sh) {
            val off = y * sw
            for (x in 0 until sw) {
                if (mask[off + x] == 0.toByte()) continue
                if (x > 0 && mask[off + x - 1] == 1.toByte()) {
                    val ra = find(off + x); val rb = find(off + x - 1)
                    if (ra != rb) parent[ra] = rb
                }
                if (y > 0 && mask[off + x - sw] == 1.toByte()) {
                    val ra = find(off + x); val rb = find(off + x - sw)
                    if (ra != rb) parent[ra] = rb
                }
            }
        }
        val comps = HashMap<Int, IntArrayList>()
        for (i in 0 until sw * sh) {
            if (mask[i] == 1.toByte()) comps.getOrPut(find(i)) { IntArrayList() }.add(i)
        }

        val boxes = ArrayList<FloatArray>()
        for ((_, comp) in comps.entries.take(1000)) {
            val n = comp.size
            if (n < 4) continue
            val xs = FloatArray(n); val ys = FloatArray(n)
            var scoreSum = 0f
            for (k in 0 until n) {
                val i = comp.data[k]
                xs[k] = (i % sw).toFloat(); ys[k] = (i / sw).toFloat()
                scoreSum += prob[(i / sw) * cols + (i % sw)]
            }
            val score = scoreSum / n
            if (score < 0.6f) continue
            val rect = minAreaRect(xs, ys)
            val area = rect.w * rect.h
            val peri = 2 * (rect.w + rect.h)
            if (area < 1 || peri < 1) continue
            val dist = area * 1.5f / peri
            val rw = rect.w + 2 * dist
            val rh = rect.h + 2 * dist
            // boxPoints of the expanded rotated rect
            val box = FloatArray(8)
            var k = 0
            for (corner in arrayOf(floatArrayOf(-rw / 2, -rh / 2), floatArrayOf(rw / 2, -rh / 2), floatArrayOf(rw / 2, rh / 2), floatArrayOf(-rw / 2, rh / 2))) {
                val rx = corner[0] * rect.cosA - corner[1] * rect.sinA + rect.cx
                val ry = corner[0] * rect.sinA + corner[1] * rect.cosA + rect.cy
                box[k++] = (rx / sw * w0).coerceIn(0f, (w0 - 1).toFloat())
                box[k++] = (ry / sh * h0).coerceIn(0f, (h0 - 1).toFloat())
            }
            boxes.add(box)
        }
        boxes.sortWith(compareBy({ (it[1] + it[3] + it[5] + it[7]) / 4f }, { -(it[0] + it[2] + it[4] + it[6]) / 4f }))
        return boxes
    }

    private class Rect(val cx: Float, val cy: Float, val w: Float, val h: Float, val cosA: Float, val sinA: Float)

    /** Convex hull (monotone chain) + rotating calipers, equivalent of cv2.minAreaRect. */
    private fun minAreaRect(xs: FloatArray, ys: FloatArray): Rect {
        val n = xs.size
        val order = (0 until n).sortedWith(compareBy({ xs[it] }, { ys[it] }))
        fun cross(o: Int, a: Int, b: Int) = (xs[a] - xs[o]) * (ys[b] - ys[o]) - (ys[a] - ys[o]) * (xs[b] - xs[o])
        val hull = IntArray(2 * n)
        var m = 0
        for (i in order) {
            while (m >= 2 && cross(hull[m - 2], hull[m - 1], i) <= 0) m--
            hull[m++] = i
        }
        val lower = m + 1
        for (k in n - 2 downTo 0) {
            val i = order[k]
            while (m >= lower && cross(hull[m - 2], hull[m - 1], i) <= 0) m--
            hull[m++] = i
        }
        if (m > 1) m--
        if (m <= 2) {
            var minx = Float.MAX_VALUE; var maxx = -Float.MAX_VALUE
            var miny = Float.MAX_VALUE; var maxy = -Float.MAX_VALUE
            for (i in 0 until n) {
                if (xs[i] < minx) minx = xs[i]; if (xs[i] > maxx) maxx = xs[i]
                if (ys[i] < miny) miny = ys[i]; if (ys[i] > maxy) maxy = ys[i]
            }
            return Rect((minx + maxx) / 2, (miny + maxy) / 2, max(maxx - minx, 1f), max(maxy - miny, 1f), 1f, 0f)
        }
        var best = Rect(0f, 0f, 1f, 1f, 1f, 0f)
        var bestA = Float.MAX_VALUE
        for (i in 0 until m) {
            val p1 = hull[i]; val p2 = hull[(i + 1) % m]
            val ang = atan2(ys[p2] - ys[p1], xs[p2] - xs[p1])
            val ca = cos(-ang); val sa = sin(-ang)
            var minx = Float.MAX_VALUE; var maxx = -Float.MAX_VALUE
            var miny = Float.MAX_VALUE; var maxy = -Float.MAX_VALUE
            for (j in 0 until m) {
                val q = hull[j]
                val rx = xs[q] * ca - ys[q] * sa
                val ry = xs[q] * sa + ys[q] * ca
                if (rx < minx) minx = rx; if (rx > maxx) maxx = rx
                if (ry < miny) miny = ry; if (ry > maxy) maxy = ry
            }
            val a = (maxx - minx) * (maxy - miny)
            if (a < bestA) {
                bestA = a
                val rcx = (minx + maxx) / 2
                val rcy = (miny + maxy) / 2
                val ca2 = cos(ang); val sa2 = sin(ang)
                best = Rect(rcx * ca2 - rcy * sa2, rcx * sa2 + rcy * ca2, maxx - minx, maxy - miny, ca2, sa2)
            }
        }
        return best
    }

    // ---------- crop (homography + bilinear warp) ----------

    /** Orders box corners tl,tr,br,bl (by x+y then y-x like the reference), warps to an axis-aligned crop. */
    private fun cropQuad(pix: IntArray, iw: Int, ih: Int, box: FloatArray): Triple<IntArray, Int, Int>? {
        var tl = 0; var br = 0; var tr = 0; var bl = 0
        var smin = Float.MAX_VALUE; var smax = -Float.MAX_VALUE
        var dmin = Float.MAX_VALUE; var dmax = -Float.MAX_VALUE
        for (i in 0 until 4) {
            val s = box[2 * i] + box[2 * i + 1]
            val d = box[2 * i + 1] - box[2 * i]
            if (s < smin) { smin = s; tl = i }
            if (s > smax) { smax = s; br = i }
            if (d < dmin) { dmin = d; tr = i }
            if (d > dmax) { dmax = d; bl = i }
        }
        fun px(i: Int) = box[2 * i].toDouble()
        fun py(i: Int) = box[2 * i + 1].toDouble()
        val w = max(hypot(px(tr) - px(tl), py(tr) - py(tl)), hypot(px(br) - px(bl), py(br) - py(bl))).toInt().coerceAtLeast(8)
        val h = max(hypot(px(bl) - px(tl), py(bl) - py(tl)), hypot(px(br) - px(tr), py(br) - py(tr))).toInt().coerceAtLeast(8)
        if (w > 4096 || h > 4096) return null
        // homography src -> dst
        val m = homography(
            doubleArrayOf(px(tl), py(tl)), doubleArrayOf(px(tr), py(tr)),
            doubleArrayOf(px(br), py(br)), doubleArrayOf(px(bl), py(bl)),
            doubleArrayOf(0.0, 0.0), doubleArrayOf(w.toDouble(), 0.0),
            doubleArrayOf(w.toDouble(), h.toDouble()), doubleArrayOf(0.0, h.toDouble())
        ) ?: return null
        val inv = invert3(m) ?: return null
        val out = IntArray(w * h)
        for (v in 0 until h) {
            val off = v * w
            for (u in 0 until w) {
                val zz = inv[6] * u + inv[7] * v + inv[8]
                if (zz == 0.0) continue
                val sx = (inv[0] * u + inv[1] * v + inv[2]) / zz
                val sy = (inv[3] * u + inv[4] * v + inv[5]) / zz
                out[off + u] = sampleBilinear(pix, iw, ih, sx, sy)
            }
        }
        return Triple(out, w, h)
    }

    private fun homography(vararg pts: DoubleArray): DoubleArray? {
        // 4 correspondences: src pts[0..3] -> dst pts[4..7]
        val a = Array(8) { DoubleArray(9) } // last column = b
        for (i in 0 until 4) {
            val x = pts[i][0]; val y = pts[i][1]
            val u = pts[i + 4][0]; val v = pts[i + 4][1]
            a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
            a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
        }
        // Gaussian elimination with partial pivoting
        for (col in 0 until 8) {
            var piv = col
            for (r in col + 1 until 8) if (Math.abs(a[r][col]) > Math.abs(a[piv][col])) piv = r
            if (Math.abs(a[piv][col]) < 1e-12) return null
            val tmp = a[col]; a[col] = a[piv]; a[piv] = tmp
            for (r in 0 until 8) {
                if (r == col) continue
                val f = a[r][col] / a[col][col]
                for (c in col..8) a[r][c] -= f * a[col][c]
            }
        }
        val h = DoubleArray(9)
        for (i in 0 until 8) h[i] = a[i][8] / a[i][i]
        h[8] = 1.0
        return h
    }

    private fun invert3(m: DoubleArray): DoubleArray? {
        val d = m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6])
        if (Math.abs(d) < 1e-12) return null
        val inv = DoubleArray(9)
        inv[0] = (m[4] * m[8] - m[5] * m[7]) / d
        inv[1] = (m[2] * m[7] - m[1] * m[8]) / d
        inv[2] = (m[1] * m[5] - m[2] * m[4]) / d
        inv[3] = (m[5] * m[6] - m[3] * m[8]) / d
        inv[4] = (m[0] * m[8] - m[2] * m[6]) / d
        inv[5] = (m[2] * m[3] - m[0] * m[5]) / d
        inv[6] = (m[3] * m[7] - m[4] * m[6]) / d
        inv[7] = (m[1] * m[6] - m[0] * m[7]) / d
        inv[8] = (m[0] * m[4] - m[1] * m[3]) / d
        return inv
    }

    private fun sampleBilinear(pix: IntArray, w: Int, h: Int, x: Double, y: Double): Int {
        if (x < 0 || y < 0 || x > w - 1 || y > h - 1) return 0 // cv2 default border: black
        val x0 = x.toInt(); val y0 = y.toInt()
        val x1 = (x0 + 1).coerceAtMost(w - 1); val y1 = (y0 + 1).coerceAtMost(h - 1)
        val fx = (x - x0).toFloat(); val fy = (y - y0).toFloat()
        val c00 = pix[y0 * w + x0]; val c10 = pix[y0 * w + x1]
        val c01 = pix[y1 * w + x0]; val c11 = pix[y1 * w + x1]
        var r = 0
        for (ch in 0 until 3) {
            val sh = ch * 8
            val v00 = (c00 shr sh) and 0xFF; val v10 = (c10 shr sh) and 0xFF
            val v01 = (c01 shr sh) and 0xFF; val v11 = (c11 shr sh) and 0xFF
            val v = (v00 * (1 - fx) + v10 * fx) * (1 - fy) + (v01 * (1 - fx) + v11 * fx) * fy
            r = r or ((v.roundToInt().coerceIn(0, 255)) shl sh)
        }
        return r or (0xFF shl 24)
    }

    // ---------- recognition ----------

    private fun recognize(sess: OrtSession, crop: IntArray, cw: Int, ch: Int): String {
        val e = env ?: return ""
        val nw = max(8, (cw * 48f / ch).roundToInt()).coerceAtMost(3200)
        val resized = resizeBilinear(crop, cw, ch, nw, 48)
        val input = FloatArray(3 * 48 * nw)
        for (y in 0 until 48) {
            val off = y * nw
            for (x in 0 until nw) {
                val c = resized[off + x]
                val idx = off + x
                input[idx] = ((c and 0xFF) - 127.5f) / 127.5f                    // B
                input[48 * nw + idx] = (((c shr 8) and 0xFF) - 127.5f) / 127.5f  // G
                input[2 * 48 * nw + idx] = (((c shr 16) and 0xFF) - 127.5f) / 127.5f // R
            }
        }
        var shape: LongArray
        OnnxTensor.createTensor(e, directFloats(input), longArrayOf(1, 3, 48, nw.toLong())).use { tensor ->
            sess.run(mapOf("x" to tensor)).use { result ->
                val ot = result[0] as OnnxTensor
                shape = ot.info.shape
                val fb = ot.floatBuffer
                val arr = FloatArray(fb.remaining())
                fb.get(arr)
                return ctcDecode(arr, shape[1].toInt(), shape[2].toInt())
            }
        }
    }

    private val arRe = Regex("[؀-ۿﭐ-﷼]")

    private fun ctcDecode(out: FloatArray, t: Int, classes: Int): String {
        val sb = StringBuilder()
        var prev = -1
        for (i in 0 until t) {
            val off = i * classes
            var best = 0; var bestV = out[off]
            for (j in 1 until classes) if (out[off + j] > bestV) { bestV = out[off + j]; best = j }
            if (best != 0 && best != prev) {
                sb.append(if (best - 1 >= dict.size) ' ' else dict[best - 1])
            }
            prev = best
        }
        val s = sb.toString()
        if (!arRe.containsMatchIn(s)) return s
        // Arabic lines come out in visual order: reverse the whole string, then re-reverse each non-Arabic run
        val rev = s.reversed()
        val res = StringBuilder()
        var i = 0
        while (i < rev.length) {
            val ch = rev[i]
            if (!arRe.matches(ch.toString()) && ch != ' ') {
                var j = i
                while (j < rev.length && !arRe.matches(rev[j].toString()) && rev[j] != ' ') j++
                res.append(rev.substring(i, j).reversed())
                i = j
            } else {
                res.append(ch)
                i++
            }
        }
        return res.toString()
    }

    // ---------- shared image helpers ----------

    /** cv2-style bilinear resize (src = (dst+0.5)*scale - 0.5, clamped). */
    private fun resizeBilinear(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int): IntArray {
        val out = IntArray(dw * dh)
        val sx = sw.toFloat() / dw
        val sy = sh.toFloat() / dh
        for (y in 0 until dh) {
            var fy = (y + 0.5f) * sy - 0.5f
            if (fy < 0f) fy = 0f
            val y0 = fy.toInt().coerceAtMost(sh - 1)
            val y1 = (y0 + 1).coerceAtMost(sh - 1)
            val wy = fy - y0
            val off = y * dw
            for (x in 0 until dw) {
                var fx = (x + 0.5f) * sx - 0.5f
                if (fx < 0f) fx = 0f
                val x0 = fx.toInt().coerceAtMost(sw - 1)
                val x1 = (x0 + 1).coerceAtMost(sw - 1)
                val wx = fx - x0
                val c00 = src[y0 * sw + x0]; val c10 = src[y0 * sw + x1]
                val c01 = src[y1 * sw + x0]; val c11 = src[y1 * sw + x1]
                var r = 0
                for (ch in 0 until 3) {
                    val s = ch * 8
                    val v00 = (c00 shr s) and 0xFF; val v10 = (c10 shr s) and 0xFF
                    val v01 = (c01 shr s) and 0xFF; val v11 = (c11 shr s) and 0xFF
                    val v = (v00 * (1 - wx) + v10 * wx) * (1 - wy) + (v01 * (1 - wx) + v11 * wx) * wy
                    r = r or ((v.roundToInt().coerceIn(0, 255)) shl s)
                }
                out[off + x] = r or (0xFF shl 24)
            }
        }
        return out
    }

    /** Minimal growable IntArray to avoid boxing in the hot labeling loop. */
    private class IntArrayList {
        var data = IntArray(64)
        var size = 0
        fun add(v: Int) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
    }
}
