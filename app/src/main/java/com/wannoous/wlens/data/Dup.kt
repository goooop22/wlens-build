package com.wannoous.wlens.data

import android.graphics.Bitmap
import android.graphics.Color

/** Near-duplicate detection: 17x16 difference hash (256 bits) + same size + similar text. */
object Dup {
    fun dhash(bmp: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bmp, 17, 16, true)
        val g = Array(16) { y -> IntArray(17) { x ->
            val c = small.getPixel(x, y)
            (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
        } }
        if (small !== bmp) small.recycle()
        val parts = LongArray(4)
        var bit = 0
        for (y in 0 until 16) for (x in 0 until 16) {
            if (g[y][x] > g[y][x + 1]) parts[bit / 64] = parts[bit / 64] or (1L shl (bit % 64))
            bit++
        }
        return parts.joinToString("") { String.format("%016x", it) }
    }

    fun parse(h: String): LongArray? =
        if (h.length != 64) null else try {
            LongArray(4) { java.lang.Long.parseUnsignedLong(h.substring(it * 16, it * 16 + 16), 16) }
        } catch (e: Exception) { null }

    fun hamming(a: LongArray, b: LongArray): Int {
        var d = 0
        for (i in 0 until 4) d += java.lang.Long.bitCount(a[i] xor b[i])
        return d
    }


    /**
     * Candidate finder for "hamming distance <= maxDist" without comparing every pair: the 256 bits are cut into (maxDist+2) blocks;
     * two hashes that differ in at most maxDist bits must be identical in at least one block (pigeonhole), so only hashes that share a block value are compared.
     * The candidates are a superset of the true matches; callers still apply the exact test, so results are the same as the all-pairs loop.
     */
    class NearIndex(private val hs: List<LongArray>, maxDist: Int) {
        private val blocks = maxDist + 2
        private val width = (256 + blocks - 1) / blocks
        private val buckets = HashMap<Long, ArrayList<Int>>()
        private val stamp = IntArray(hs.size) { -1 }
        init {
            for (i in hs.indices) for (b in 0 until blocks) buckets.getOrPut(key(hs[i], b)) { ArrayList(4) }.add(i)
        }
        private fun key(h: LongArray, b: Int): Long {
            var v = 0L
            val from = b * width; val to = minOf(256, from + width)
            for (bit in from until to) v = (v shl 1) or ((h[bit / 64] ushr (bit % 64)) and 1L)
            return (b.toLong() shl 40) or v
        }
        /** Indices greater than [i] that share at least one block with hash i, ascending. */
        fun after(i: Int): IntArray {
            val out = ArrayList<Int>()
            for (b in 0 until blocks) {
                val l = buckets[key(hs[i], b)] ?: continue
                for (j in l) if (j > i && stamp[j] != i) { stamp[j] = i; out.add(j) }
            }
            val arr = out.toIntArray(); arr.sort(); return arr
        }
    }

    private fun words(t: String): Set<String> =
        Indexer.normalize(t).split(' ').filter { it.length > 1 }.toHashSet()

    private fun sameText(a: String, b: String): Boolean {
        val wa = words(a); val wb = words(b)
        if (wa.isEmpty() && wb.isEmpty()) return true
        if (wa.isEmpty() || wb.isEmpty()) return false
        val inter = wa.count { it in wb }
        val union = wa.size + wb.size - inter
        return inter.toDouble() / union >= 0.85
    }

    class Group(val keep: Shot, val dups: List<Shot>, val matchPct: Int)

    /** Groups of near-identical shots. The original that stays is the oldest one. */
    fun groups(shots: List<Shot>, textOf: (Shot) -> String = { it.text }): List<Group> {
        val items = shots.filter { it.phash.length == 64 }
            .mapNotNull { s -> parse(s.phash)?.let { s to it } }
        val used = HashSet<Long>()
        val out = ArrayList<Group>()
        val byDims = items.groupBy { it.first.width to it.first.height }
        for ((_, list) in byDims) {
            val sorted = list.sortedBy { it.first.dateAdded }
            val nix = NearIndex(sorted.map { it.second }, 10)
            for (i in sorted.indices) {
                val (a, ha) = sorted[i]
                if (a.id in used) continue
                val members = ArrayList<Shot>()
                var worst = 0
                for (j in nix.after(i)) {
                    val (b, hb) = sorted[j]
                    if (b.id in used) continue
                    val d = hamming(ha, hb)
                    if (d <= 10 && sameText(textOf(a), textOf(b))) {
                        members.add(b); used.add(b.id); if (d > worst) worst = d
                    }
                }
                if (members.isNotEmpty()) {
                    used.add(a.id)
                    out.add(Group(a, members.sortedByDescending { it.dateAdded }, 100 - worst * 100 / 256))
                }
            }
        }
        return out.sortedByDescending { it.dups.maxOf { s -> s.dateAdded } }
    }

    /**
     * Pairs of similar (not exact) shots: different dimensions (a crop, a re-save) but a very close
     * fingerprint and near-identical text. Exact groups above own the same-dimension case.
     * Conservative by design: the UI never pre-selects these for deletion.
     */
    fun nearPairs(shots: List<Shot>, maxDist: Int = 8, textOf: (Shot) -> String = { it.text }): List<Pair<Shot, Shot>> {
        val items = shots.filter { it.phash.length == 64 && !it.trashed }
            .mapNotNull { s -> parse(s.phash)?.let { s to it } }
        val out = ArrayList<Pair<Shot, Shot>>()
        val nix = NearIndex(items.map { it.second }, maxDist)
        for (i in items.indices) {
            val (a, ha) = items[i]
            for (j in nix.after(i)) {
                val (b, hb) = items[j]
                if (a.width == b.width && a.height == b.height) continue // exact-dup territory
                if (hamming(ha, hb) <= maxDist && sameText(textOf(a), textOf(b))) out.add(a to b)
            }
        }
        return out.sortedByDescending { it.second.dateAdded }
    }
}
