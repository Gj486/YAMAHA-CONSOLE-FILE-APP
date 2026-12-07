package com.yamahatool.binary

import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class DiffKind { CHANGED, ONLY_A, ONLY_B }
data class DiffRegion(val start: Int, val endExclusive: Int, val kind: DiffKind) {
    val length get() = endExclusive - start
}
data class Interp(val label: String, val a: String, val b: String)

object HexDiff {
    const val BYTES_PER_ROW = 8

    /** Same-offset comparison. Merges changes separated by <= mergeGap equal bytes. */
    fun diff(a: ByteArray, b: ByteArray, mergeGap: Int = 3): List<DiffRegion> {
        val n = minOf(a.size, b.size)
        val out = mutableListOf<DiffRegion>()
        var s = -1; var last = -1
        for (i in 0 until n) {
            if (a[i] != b[i]) {
                if (s >= 0 && i - last - 1 <= mergeGap) { last = i }
                else { if (s >= 0) out += DiffRegion(s, last + 1, DiffKind.CHANGED); s = i; last = i }
            }
        }
        if (s >= 0) out += DiffRegion(s, last + 1, DiffKind.CHANGED)
        if (a.size > n) out += DiffRegion(n, a.size, DiffKind.ONLY_A)
        if (b.size > n) out += DiffRegion(n, b.size, DiffKind.ONLY_B)
        return out
    }

    fun changedRows(regions: List<DiffRegion>): IntArray =
        regions.flatMap { ((it.start / BYTES_PER_ROW)..((it.endExclusive - 1) / BYTES_PER_ROW)).toList() }
            .distinct().sorted().toIntArray()

    /** Multi-width reading at an offset: helps identify fader (often int16 in 0.01 dB units - hypothesis), EQ, flags. */
    fun interpret(a: ByteArray, b: ByteArray, off: Int): List<Interp> {
        fun rd(d: ByteArray, size: Int, order: ByteOrder, f: (ByteBuffer) -> String): String =
            if (off + size > d.size) "—" else f(ByteBuffer.wrap(d, off, size).order(order))
        val specs = listOf<Triple<String, Int, (ByteOrder) -> (ByteBuffer) -> String>>(
            Triple("u8", 1) { _ -> { bb -> (bb.get().toInt() and 0xFF).toString() } },
            Triple("u16", 2) { _ -> { bb -> (bb.short.toInt() and 0xFFFF).toString() } },
            Triple("i16", 2) { _ -> { bb -> bb.short.toString() } },
            Triple("i16/100", 2) { _ -> { bb -> "%.2f".format(bb.short / 100.0) } },
            Triple("u32", 4) { _ -> { bb -> (bb.int.toLong() and 0xFFFFFFFFL).toString() } },
            Triple("i32", 4) { _ -> { bb -> bb.int.toString() } },
            Triple("f32", 4) { _ -> { bb -> "%.4f".format(bb.float) } }
        )
        val res = mutableListOf<Interp>()
        for ((name, size, f) in specs) for (order in listOf(ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN)) {
            if (size == 1 && order == ByteOrder.BIG_ENDIAN) continue
            val tag = if (size == 1) name else name + if (order == ByteOrder.LITTLE_ENDIAN) "LE" else "BE"
            res += Interp(tag, rd(a, size, order, f(order)), rd(b, size, order, f(order)))
        }
        return res
    }
}
