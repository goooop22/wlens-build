package com.wannoous.wlens

import com.wannoous.wlens.data.Dup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class NearIndexTest {
    private fun flip(h: LongArray, bits: Int, r: Random): LongArray {
        val o = h.copyOf()
        repeat(bits) { val b = r.nextInt(256); o[b / 64] = o[b / 64] xor (1L shl (b % 64)) }
        return o
    }

    @Test fun candidatesCoverEveryPairWithinDistance() {
        for (maxDist in intArrayOf(8, 10)) {
            val r = Random(5L + maxDist)
            val hs = ArrayList<LongArray>()
            repeat(150) { val base = LongArray(4) { r.nextLong() }; hs.add(base); repeat(r.nextInt(5)) { hs.add(flip(base, r.nextInt(maxDist + 1), r)) } }
            val ix = Dup.NearIndex(hs, maxDist)
            var pairs = 0
            for (i in hs.indices) {
                val cand = ix.after(i).toSet()
                for (j in i + 1 until hs.size) if (Dup.hamming(hs[i], hs[j]) <= maxDist) { pairs++; assertTrue("missing pair $i,$j at $maxDist", j in cand) }
            }
            assertTrue("test must contain real near pairs", pairs > 100)
        }
    }

    @Test fun candidatesAreAscendingAndDistinct() {
        val r = Random(9)
        val hs = List(300) { LongArray(4) { r.nextLong() } }
        val ix = Dup.NearIndex(hs, 8)
        for (i in hs.indices) { val c = ix.after(i); for (k in 1 until c.size) assertTrue(c[k] > c[k - 1]); c.forEach { assertTrue(it > i) } }
        assertEquals(0, ix.after(hs.size - 1).size)
    }
}
