package com.yamahatool.binary

import java.util.zip.CRC32
import kotlin.math.ln

data class FoundString(val offset: Int, val text: String, val encoding: String)

data class HeaderInfo(
    val size: Int, val magicHex: String, val magicAscii: String,
    val crc32: String, val entropy: Double, val dump: String, val sizeFieldCandidates: List<String>
)

object BinaryInspector {
    private fun hex(b: Byte) = "%02X".format(b.toInt() and 0xFF)
    private fun printable(b: Int) = b in 0x20..0x7E

    fun header(bytes: ByteArray): HeaderInfo {
        val magic = bytes.take(8)
        val crc = CRC32().also { it.update(bytes) }.value
        val counts = IntArray(256); bytes.forEach { counts[it.toInt() and 0xFF]++ }
        val ent = if (bytes.isEmpty()) 0.0 else counts.filter { it > 0 }.sumOf {
            val p = it.toDouble() / bytes.size; -p * (ln(p) / ln(2.0))
        }
        val dump = buildString {
            for (off in 0 until minOf(128, bytes.size) step 16) {
                val row = bytes.copyOfRange(off, minOf(off + 16, bytes.size))
                append("%04X  ".format(off))
                append(row.joinToString(" ") { hex(it) }.padEnd(48))
                append(" ")
                append(row.map { if (printable(it.toInt() and 0xFF)) it.toInt().toChar() else '.' }.joinToString(""))
                append('\n')
            }
        }
        // Hypothesis helper: u32 fields in the first 64 bytes equal to file size (or size - offset) are probably length fields.
        val cands = mutableListOf<String>()
        for (o in 0..minOf(60, bytes.size - 4)) {
            val le = u32(bytes, o, false); val be = u32(bytes, o, true)
            for ((nm, v) in listOf("LE" to le, "BE" to be)) {
                if (v == bytes.size.toLong()) cands += "@0x%X u32%s == file size".format(o, nm)
                else if (v == (bytes.size - o).toLong()) cands += "@0x%X u32%s == size-offset".format(o, nm)
                else if (v == (bytes.size - o - 4).toLong()) cands += "@0x%X u32%s == size-offset-4".format(o, nm)
            }
        }
        return HeaderInfo(bytes.size, magic.joinToString(" ") { hex(it) },
            magic.map { if (printable(it.toInt() and 0xFF)) it.toInt().toChar() else '.' }.joinToString(""),
            "%08X".format(crc), ent, dump, cands)
    }

    private fun u32(b: ByteArray, o: Int, be: Boolean): Long {
        var v = 0L
        for (i in 0 until 4) {
            val x = (b[o + (if (be) i else 3 - i)].toLong() and 0xFF)
            v = (v shl 8) or x
        }
        return v
    }

    /** Finds ASCII runs and UTF-16LE runs (scene names, channel labels, etc). */
    fun extractStrings(b: ByteArray, minLen: Int = 3): List<FoundString> {
        val res = mutableListOf<FoundString>()
        var i = 0
        while (i < b.size) {                       // ASCII
            if (printable(b[i].toInt() and 0xFF)) {
                val s = i
                while (i < b.size && printable(b[i].toInt() and 0xFF)) i++
                if (i - s >= minLen) res += FoundString(s, String(b, s, i - s, Charsets.US_ASCII), "ASCII")
            } else i++
        }
        i = 0
        while (i + 1 < b.size) {                   // UTF-16LE
            if (printable(b[i].toInt() and 0xFF) && b[i + 1].toInt() == 0) {
                val s = i
                val sb = StringBuilder()
                while (i + 1 < b.size && printable(b[i].toInt() and 0xFF) && b[i + 1].toInt() == 0) {
                    sb.append((b[i].toInt() and 0xFF).toChar()); i += 2
                }
                if (sb.length >= minLen) res += FoundString(s, sb.toString(), "UTF-16LE")
            } else i++
        }
        return res.sortedBy { it.offset }
    }
}
