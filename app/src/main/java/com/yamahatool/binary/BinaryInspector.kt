package com.yamahatool.binary

import java.util.zip.CRC32
import kotlin.math.ln

data class HeaderInfo(
    val fileSize: Long,
    val magicHex: String,
    val magicAscii: String,
    val crc32: Long,
    val entropy: Double,
    val dump: String,
    val u32Candidates: List<Pair<Long, String>>
)

data class ExtractedString(
    val offset: Long,
    val text: String,
    val encoding: String,
    val relativeToTag3: Long?
)

object BinaryInspector {
    fun header(bytes: ByteArray): HeaderInfo {
        val size = bytes.size.toLong()
        val magicLen = minOf(16, bytes.size)
        val magicHex = (0 until magicLen).joinToString(" ") { "%02X".format(bytes[it]) }
        val magicAscii = (0 until magicLen).joinToString("") {
            val c = bytes[it].toInt() and 0xFF
            if (c in 32..126) c.toChar().toString() else "."
        }
        val crc = CRC32().also { it.update(bytes) }.value
        val entropy = shannon(bytes)
        val dumpLen = minOf(128, bytes.size)
        val dump = buildString {
            for (row in 0 until (dumpLen + 15) / 16) {
                append("%08X  ".format(row * 16))
                for (col in 0 until 16) {
                    val i = row * 16 + col
                    if (i < dumpLen) append("%02X ".format(bytes[i])) else append("   ")
                }
                append(" |")
                for (col in 0 until 16) {
                    val i = row * 16 + col
                    if (i < dumpLen) {
                        val c = bytes[i].toInt() and 0xFF
                        append(if (c in 32..126) c.toChar() else '.')
                    }
                }
                append("|")
                if (row < (dumpLen + 15) / 16 - 1) append("\n")
            }
        }
        val candidates = mutableListOf<Pair<Long, String>>()
        for (off in listOf(0x04L, 0x08L, 0x0CL, 0x10L)) {
            if (off + 4 <= size) {
                val le = ChunkWalker.readU32LE(bytes, off)
                val be = ChunkWalker.readU32BE(bytes, off)
                candidates.add(off to "LE=$le BE=$be")
            }
        }
        return HeaderInfo(size, magicHex, magicAscii, crc, entropy, dump, candidates)
    }

    private fun shannon(bytes: ByteArray): Double {
        if (bytes.isEmpty()) return 0.0
        val counts = IntArray(256)
        for (b in bytes) counts[b.toInt() and 0xFF]++
        val n = bytes.size.toDouble()
        var h = 0.0
        for (c in counts) {
            if (c == 0) continue
            val p = c / n
            h -= p * (ln(p) / ln(2.0))
        }
        return h
    }

    fun extractStrings(bytes: ByteArray, walk: WalkResult, minLen: Int = 4): List<ExtractedString> {
        val out = mutableListOf<ExtractedString>()
        var i = 0
        while (i < bytes.size) {
            val c = bytes[i].toInt() and 0xFF
            if (c in 32..126) {
                val start = i
                while (i < bytes.size) {
                    val cc = bytes[i].toInt() and 0xFF
                    if (cc in 32..126) i++ else break
                }
                if (i - start >= minLen)
                    out.add(ExtractedString(start.toLong(), String(bytes, start, i - start, Charsets.US_ASCII), "ASCII", relTag3(start.toLong(), walk)))
            } else i++
        }
        i = 0
        while (i + 1 < bytes.size) {
            var j = i
            val sb = StringBuilder()
            while (j + 1 < bytes.size) {
                val lo = bytes[j].toInt() and 0xFF
                val hi = bytes[j + 1].toInt() and 0xFF
                if (hi == 0 && lo in 32..126) { sb.append(lo.toChar()); j += 2 } else break
            }
            if (sb.length >= minLen) {
                out.add(ExtractedString(i.toLong(), sb.toString(), "UTF-16LE", relTag3(i.toLong(), walk)))
                i = j
            } else i++
        }
        return out.sortedBy { it.offset }
    }

    private fun relTag3(offset: Long, walk: WalkResult): Long? {
        val c = walk.chunks.firstOrNull { it.tag == 0x03 && offset >= it.offset && offset < it.endOffset } ?: return null
        return offset - c.offset
    }
}
