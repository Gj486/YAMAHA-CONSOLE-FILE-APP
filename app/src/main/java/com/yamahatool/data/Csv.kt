package com.yamahatool.data

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

object Csv {
    fun detectDelimiter(text: String): Char {
        val sample = text.take(8192)
        val counts = listOf(',', ';', '\t').associateWith { c -> sample.count { it == c } }
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }

    /** Decode with BOM / charset fallback: UTF-8 -> windows-1252 -> ISO-8859-1. */
    fun decode(bytes: ByteArray): Pair<String, String> {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to "UTF-8"
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) to "UTF-16LE"
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE) to "UTF-16BE"
        }
        try {
            val dec = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return dec.decode(ByteBuffer.wrap(bytes)).toString() to "UTF-8"
        } catch (_: Exception) { }
        return try {
            String(bytes, charset("windows-1252")) to "windows-1252"
        } catch (_: Exception) {
            String(bytes, Charsets.ISO_8859_1) to "ISO-8859-1"
        }
    }

    fun encode(text: String, charsetName: String): ByteArray {
        val cs = try { charset(charsetName) } catch (_: Exception) { Charsets.UTF_8 }
        return text.toByteArray(cs)
    }

    /** RFC-4180-style tokenizer. Returns list of rows (list of cells). */
    fun parse(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val cells = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { sb.append('"'); i += 2; continue }
                    inQuotes = false; i++; continue
                }
                sb.append(c); i++; continue
            }
            when (c) {
                '"' -> { inQuotes = true; i++; continue }
                delimiter -> { cells.add(sb.toString()); sb.clear(); i++; continue }
                '\r' -> {
                    cells.add(sb.toString()); sb.clear()
                    rows.add(cells.toList()); cells.clear()
                    i += if (i + 1 < text.length && text[i + 1] == '\n') 2 else 1
                }
                '\n' -> {
                    cells.add(sb.toString()); sb.clear()
                    rows.add(cells.toList()); cells.clear()
                    i++
                }
                else -> { sb.append(c); i++ }
            }
        }
        if (sb.isNotEmpty() || cells.isNotEmpty()) {
            cells.add(sb.toString())
            rows.add(cells.toList())
        }
        return rows
    }

    fun serializeRow(cells: List<String>, delimiter: Char): String =
        cells.joinToString(delimiter.toString()) { cell ->
            if (cell.contains(delimiter) || cell.contains('"') ||
                cell.contains('\n') || cell.contains('\r')) {
                "\"" + cell.replace("\"", "\"\"") + "\""
            } else cell
        }
}
