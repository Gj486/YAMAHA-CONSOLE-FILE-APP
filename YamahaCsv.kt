package com.yamahatool.data

import com.yamahatool.domain.*
import java.nio.ByteBuffer
import java.nio.charset.*

/**
 * IMPORTANT: Yamaha's CSV column layout is not published. Columns are matched by header NAME through
 * the alias table below, so adapt aliases to what YOUR CL/QL/DM7 Editor exports (open an export in a
 * text editor and compare). Unknown columns and pre-header lines are preserved on export.
 */
enum class Field(val aliases: List<String>) {
    DIRECTION(listOf("type", "direction", "io", "in/out")),
    NUMBER(listOf("ch", "channel", "ch no", "ch no.", "no", "no.", "number", "port no")),
    NAME(listOf("name", "ch name", "channel name", "label")),
    COLOR(listOf("color", "colour", "ch color", "channel color")),
    PORT(listOf("port", "patch", "input port", "output port", "source", "dest", "destination")),
    PHANTOM(listOf("+48v", "48v", "phantom", "phantom power", "+48v master")),
    PHASE(listOf("phase", "phase reverse", "ø", "polarity")),
    GAIN(listOf("gain", "ha gain", "head amp gain", "analog gain"))
}

data class CsvDocument(
    val preamble: List<List<String>>,
    val header: List<String>,
    val columns: Map<Field, Int>,
    val rows: List<ChannelRow>,
    val delimiter: Char,
    val charset: Charset,
    val bom: Boolean,
    val warnings: List<String>
)

object YamahaCsv {
    private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    fun decode(bytes: ByteArray): Triple<String, Charset, Boolean> {
        val bom = bytes.size >= 3 && bytes[0] == BOM[0] && bytes[1] == BOM[1] && bytes[2] == BOM[2]
        val body = if (bom) bytes.copyOfRange(3, bytes.size) else bytes
        for (cs in listOf(Charsets.UTF_8, Charset.forName("windows-1252"))) {
            try {
                val s = cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(body)).toString()
                return Triple(s, cs, bom)
            } catch (_: CharacterCodingException) {}
        }
        return Triple(String(body, Charsets.ISO_8859_1), Charsets.ISO_8859_1, bom)
    }

    private fun norm(s: String) = s.trim().lowercase()

    fun parse(bytes: ByteArray, defaultDirection: Direction): CsvDocument {
        val (text, cs, bom) = decode(bytes)
        val delim = Csv.detectDelimiter(text)
        val all = Csv.parse(text, delim)
        val headerIdx = all.indexOfFirst { r -> r.any { norm(it) in Field.NUMBER.aliases } }
        require(headerIdx >= 0) { "No header row with a channel-number column found (see Field.NUMBER aliases)." }
        val header = all[headerIdx]
        val columns = mutableMapOf<Field, Int>()
        Field.entries.forEach { f ->
            val i = header.indexOfFirst { norm(it) in f.aliases }
            if (i >= 0) columns[f] = i
        }
        val mappedIdx = columns.values.toSet()
        val warnings = mutableListOf<String>()
        val rows = mutableListOf<ChannelRow>()

        fun cell(r: List<String>, f: Field) = columns[f]?.let { r.getOrNull(it) }?.trim().orEmpty()
        fun bool(s: String) = s.trim().uppercase() in setOf("ON", "1", "TRUE", "YES", "+48V")

        all.drop(headerIdx + 1).forEachIndexed { n, r ->
            val num = cell(r, Field.NUMBER).toIntOrNull()
            if (num == null) { warnings += "Row ${headerIdx + n + 2} skipped (no channel number)"; return@forEachIndexed }
            val colorTxt = cell(r, Field.COLOR)
            val color = YamahaColor.fromCsv(colorTxt)
            if (color == null && colorTxt.isNotEmpty()) warnings += "Ch $num: unknown colour '$colorTxt' kept as-is"
            val portTxt = columns[Field.PORT]?.let { r.getOrNull(it) }.orEmpty()
            val gainTxt = cell(r, Field.GAIN)
            rows += ChannelRow(
                id = rows.size,
                direction = if (Field.DIRECTION in columns) Direction.parse(cell(r, Field.DIRECTION)) else defaultDirection,
                number = num,
                name = columns[Field.NAME]?.let { r.getOrNull(it) }.orEmpty(),
                color = color ?: YamahaColor.OFF,
                colorRaw = if (color == null && colorTxt.isNotEmpty()) colorTxt else null,
                port = PatchPort.parse(portTxt),
                phantom = bool(cell(r, Field.PHANTOM)),
                phaseReverse = bool(cell(r, Field.PHASE)),
                gainDb = Regex("""-?\d+(\.\d+)?""").find(gainTxt)?.value?.toDouble()?.let { Math.round(it).toInt() },
                extra = r.indices.filter { it !in mappedIdx }.associateWith { r[it] }
            )
        }
        return CsvDocument(all.take(headerIdx), header, columns, rows, delim, cs, bom, warnings)
    }

    fun export(doc: CsvDocument, rows: List<ChannelRow>): ByteArray {
        val out = mutableListOf<List<String>>()
        out += doc.preamble
        out += listOf(doc.header)
        for (r in rows) {
            val cells = MutableList(doc.header.size) { r.extra[it].orEmpty() }
            fun put(f: Field, v: String) { doc.columns[f]?.let { cells[it] = v } }
            put(Field.DIRECTION, if (r.direction == Direction.INPUT) "IN" else "OUT")
            put(Field.NUMBER, r.number.toString())
            put(Field.NAME, r.name)
            put(Field.COLOR, r.colorRaw ?: r.color.csvName)
            put(Field.PORT, r.port.toCsv())
            put(Field.PHANTOM, if (r.phantom) "ON" else "OFF")
            put(Field.PHASE, if (r.phaseReverse) "ON" else "OFF")
            put(Field.GAIN, r.gainDb?.toString().orEmpty())
            out += listOf(cells)
        }
        val body = Csv.write(out, doc.delimiter).toByteArray(doc.charset)
        return if (doc.bom) BOM + body else body
    }
}
