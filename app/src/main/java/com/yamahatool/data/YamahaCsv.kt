package com.yamahatool.data

import com.yamahatool.domain.Channel
import com.yamahatool.domain.ConsoleProfile
import com.yamahatool.domain.Direction
import com.yamahatool.domain.Field

class YamahaCsvDocument internal constructor(
    val charset: String,
    val bom: ByteArray?,
    val delimiter: Char,
    val preambleLines: List<String>,
    val headerCells: List<String>,
    val dataRows: List<YamahaRow>,
    val lineEnding: String,
    val trailingNewline: Boolean,
    val fieldColumns: Map<Field, Int>
) {
    data class YamahaRow(val rawCells: MutableList<String>, var channel: Channel? = null)

    fun serialize(): String {
        val sb = StringBuilder()
        preambleLines.forEach { sb.append(it).append(lineEnding) }
        sb.append(Csv.serializeRow(headerCells, delimiter)).append(lineEnding)
        dataRows.forEachIndexed { idx, row ->
            sb.append(Csv.serializeRow(row.rawCells, delimiter))
            if (idx < dataRows.size - 1 || trailingNewline) sb.append(lineEnding)
        }
        return sb.toString()
    }

    fun toBytes(): ByteArray {
        val body = Csv.encode(serialize(), charset)
        return if (bom != null) bom + body else body
    }
}

object YamahaCsv {
    fun parse(bytes: ByteArray, profile: ConsoleProfile): YamahaCsvDocument {
        val (text, charsetName) = Csv.decode(bytes)
        val bom = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> byteArrayOf(0xFF.toByte(), 0xFE.toByte())
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> byteArrayOf(0xFE.toByte(), 0xFF.toByte())
            else -> null
        }
        val delimiter = Csv.detectDelimiter(text)
        val lineEnding = if (text.contains("\r\n")) "\r\n" else "\n"
        val trailingNewline = text.endsWith("\n")
        val rows = Csv.parse(text, delimiter)
        val headerIdx = findHeaderIndex(rows)
        if (headerIdx < 0) {
            return YamahaCsvDocument(
                charsetName, bom, delimiter,
                preambleLines = rows.map { Csv.serializeRow(it, delimiter) },
                headerCells = emptyList(), dataRows = emptyList(),
                lineEnding = lineEnding, trailingNewline = trailingNewline,
                fieldColumns = emptyMap()
            )
        }
        val headerCells = rows[headerIdx]
        val cols = mapFields(headerCells)
        val preamble = rows.subList(0, headerIdx).map { Csv.serializeRow(it, delimiter) }
        val dataRows = mutableListOf<YamahaCsvDocument.YamahaRow>()
        for (r in (headerIdx + 1) until rows.size) {
            val cells = rows[r].toMutableList()
            if (cells.isEmpty() || (cells.size == 1 && cells[0].isBlank())) continue
            val row = YamahaCsvDocument.YamahaRow(cells)
            row.channel = parseChannel(row, cols).copy(rowIndex = dataRows.size)
            dataRows.add(row)
        }
        return YamahaCsvDocument(
            charsetName, bom, delimiter, preamble, headerCells, dataRows,
            lineEnding, trailingNewline, cols
        )
    }

    /** Exact alias match only. Requires NUMBER + NAME columns present. */
    private fun findHeaderIndex(rows: List<List<String>>): Int {
        for ((idx, row) in rows.withIndex()) {
            if (row.isEmpty()) continue
            val hasNum = row.any { c -> Field.NUMBER.preferredAliases.any { it.equals(c.trim(), ignoreCase = true) } }
            val hasName = row.any { c -> Field.NAME.preferredAliases.any { it.equals(c.trim(), ignoreCase = true) } }
            if (hasNum && hasName) return idx
        }
        return -1
    }

    private fun mapFields(header: List<String>): Map<Field, Int> {
        val map = mutableMapOf<Field, Int>()
        header.forEachIndexed { idx, cell ->
            val t = cell.trim()
            for (f in Field.values()) {
                if (map.containsKey(f)) continue
                if (f.preferredAliases.any { it.equals(t, ignoreCase = true) }) { map[f] = idx; break }
            }
        }
        return map
    }

    private fun parseChannel(row: YamahaCsvDocument.YamahaRow, cols: Map<Field, Int>): Channel {
        fun get(f: Field): String = cols[f]?.let { row.rawCells.getOrNull(it) ?: "" } ?: ""
        val dirStr = get(Field.DIRECTION).trim().uppercase()
        val direction = when {
            dirStr.startsWith("IN") -> Direction.INPUT
            dirStr.startsWith("OUT") -> Direction.OUTPUT
            else -> Direction.INPUT // ASSUMPTION: default to input when no Direction column
        }
        val number = get(Field.NUMBER).trim().filter { it.isDigit() }.toIntOrNull() ?: 0
        val name = get(Field.NAME).trim()
        val colour = get(Field.COLOUR).trim()
        val port = get(Field.PORT).trim()
        val phantom = get(Field.PHANTOM).trim().lowercase() in setOf("1", "yes", "true", "on")
        val phase = get(Field.PHASE).trim().lowercase() in setOf("1", "yes", "true", "reverse", "on")
        val gs = get(Field.GAIN).trim().lowercase()
        val gain = when {
            gs.contains("-inf") -> Float.NEGATIVE_INFINITY
            gs.startsWith("+") -> gs.drop(1).toFloatOrNull() ?: 0f
            else -> gs.toFloatOrNull() ?: 0f
        }
        return Channel(0, direction, number, name, colour, port, phantom, phase, gain)
    }

    fun applyEdits(doc: YamahaCsvDocument, edited: List<Channel>): YamahaCsvDocument {
        val newRows = doc.dataRows.mapIndexed { idx, row ->
            val ch = edited.getOrNull(idx) ?: return@mapIndexed row
            applyChannelToRow(doc, row, ch)
        }
        return YamahaCsvDocument(
            doc.charset, doc.bom, doc.delimiter, doc.preambleLines,
            doc.headerCells, newRows, doc.lineEnding, doc.trailingNewline, doc.fieldColumns
        )
    }

    private fun applyChannelToRow(
        doc: YamahaCsvDocument,
        row: YamahaCsvDocument.YamahaRow,
        ch: Channel
    ): YamahaCsvDocument.YamahaRow {
        val orig = row.channel ?: return row
        val cells = row.rawCells.toMutableList()
        fun set(f: Field, value: String, changed: Boolean) {
            if (!changed) return
            val col = doc.fieldColumns[f] ?: return
            while (cells.size <= col) cells.add("")
            cells[col] = value
        }
        set(Field.NUMBER, ch.number.toString(), ch.number != orig.number)
        set(Field.NAME, ch.name, ch.name != orig.name)
        set(Field.COLOUR, ch.colour, ch.colour != orig.colour)
        set(Field.PORT, ch.port, ch.port != orig.port)
        set(Field.PHANTOM, if (ch.phantom) "1" else "0", ch.phantom != orig.phantom)
        set(Field.PHASE, if (ch.phaseReversed) "1" else "0", ch.phaseReversed != orig.phaseReversed)
        set(Field.GAIN, ch.gainDb.toString(), ch.gainDb != orig.gainDb)
        return YamahaCsvDocument.YamahaRow(cells, ch.copy(rowIndex = orig.rowIndex))
    }
}
