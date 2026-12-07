package com.yamahatool.binary

data class DiffRegion(val start: Long, val end: Long, val bytesA: ByteArray, val bytesB: ByteArray)
data class TailRegion(val side: String, val start: Long, val bytes: ByteArray)
data class DiffResult(val regions: List<DiffRegion>, val tails: List<TailRegion>, val mergeGap: Int)

object HexDiff {
    fun diff(a: ByteArray, b: ByteArray, mergeGap: Int = 3): DiffResult {
        val minLen = minOf(a.size, b.size)
        val raw = mutableListOf<Pair<Int, Int>>()
        var i = 0
        while (i < minLen) {
            if (a[i] != b[i]) {
                val s = i
                while (i < minLen && a[i] != b[i]) i++
                raw.add(s to i)
            } else i++
        }
        val merged = mutableListOf<Pair<Int, Int>>()
        for (r in raw) {
            if (merged.isNotEmpty() && r.first - merged.last().second <= mergeGap)
                merged[merged.size - 1] = merged.last().first to r.second
            else merged.add(r)
        }
        val regions = merged.map { (s, e) ->
            DiffRegion(s.toLong(), e.toLong(), a.copyOfRange(s, e), b.copyOfRange(s, e))
        }
        val tails = mutableListOf<TailRegion>()
        if (a.size > minLen) tails.add(TailRegion("A", minLen.toLong(), a.copyOfRange(minLen, a.size)))
        if (b.size > minLen) tails.add(TailRegion("B", minLen.toLong(), b.copyOfRange(minLen, b.size)))
        return DiffResult(regions, tails, mergeGap)
    }

    fun interpret(bytes: ByteArray, offset: Long): Map<String, String> {
        val o = offset.toInt()
        if (o < 0 || o >= bytes.size) return emptyMap()
        val res = mutableMapOf<String, String>()
        fun read(n: Int): ByteArray? = if (o + n <= bytes.size) bytes.copyOfRange(o, o + n) else null
        read(1)?.let { res["u8"] = (it[0].toInt() and 0xFF).toString() }
        read(2)?.let {
            val le = ((it[1].toInt() and 0xFF) shl 8) or (it[0].toInt() and 0xFF)
            val be = ((it[0].toInt() and 0xFF) shl 8) or (it[1].toInt() and 0xFF)
            res["u16 LE"] = le.toString(); res["u16 BE"] = be.toString()
            val sle = le.toShort().toInt(); val sbe = be.toShort().toInt()
            res["i16 LE"] = sle.toString(); res["i16 BE"] = sbe.toString()
            res["i16/100 LE"] = "%.2f".format(sle / 100.0)
            res["i16/100 BE"] = "%.2f".format(sbe / 100.0)
        }
        read(4)?.let {
            val le = ((it[3].toLong() and 0xFF) shl 24) or ((it[2].toLong() and 0xFF) shl 16) or
                     ((it[1].toLong() and 0xFF) shl 8) or (it[0].toLong() and 0xFF)
            val be = ((it[0].toLong() and 0xFF) shl 24) or ((it[1].toLong() and 0xFF) shl 16) or
                     ((it[2].toLong() and 0xFF) shl 8) or (it[3].toLong() and 0xFF)
            res["u32 LE"] = le.toString(); res["u32 BE"] = be.toString()
            res["i32 LE"] = le.toInt().toString(); res["i32 BE"] = be.toInt().toString()
            res["f32 LE"] = Float.fromBits(le.toInt()).toString()
            res["f32 BE"] = Float.fromBits(be.toInt()).toString()
        }
        return res
    }
}
