package com.yamahatool.domain

/** Limits differ per console. VERIFY against your console's manual and adjust here only. */
enum class ConsoleProfile(val label: String, val nameMaxLen: Int, val gainMin: Int, val gainMax: Int) {
    CL_QL("CL / QL", 8, -6, 66),
    DM7("DM7", 8, -6, 66)
}

enum class Direction {
    INPUT, OUTPUT;
    companion object { fun parse(s: String) = if (s.trim().lowercase().startsWith("out")) OUTPUT else INPUT }
}

/** Channel colour palette. VERIFY names/ARGB against your editor; unknown names round-trip untouched (colorRaw). */
enum class YamahaColor(val csvName: String, val argb: Long) {
    OFF("OFF", 0xFF3A3A3A), RED("RED", 0xFFE53935), GREEN("GREEN", 0xFF43A047),
    BLUE("BLUE", 0xFF1E5BD8), YELLOW("YELLOW", 0xFFFDD835), PURPLE("PURPLE", 0xFF8E24AA),
    CYAN("CYAN", 0xFF26C6DA), WHITE("WHITE", 0xFFF5F5F5);

    companion object {
        private val alias = mapOf("BLACK" to OFF, "LIGHT BLUE" to CYAN, "SKY" to CYAN, "LIGHTBLUE" to CYAN)
        fun fromCsv(s: String): YamahaColor? {
            val k = s.trim().uppercase()
            return entries.firstOrNull { it.csvName == k } ?: alias[k]
        }
    }
}

enum class PortType(val label: String) { NONE("None"), OMNI("Omni"), DANTE("Dante"), SLOT("Slot") }

/** raw != null keeps unknown/unparsed text byte-exact on export until the user edits the port. */
data class PatchPort(val type: PortType, val index: Int = 0, val slot: Int = 0, val raw: String? = null) {
    fun toCsv(): String = raw ?: when (type) {
        PortType.NONE -> ""
        PortType.OMNI -> "Omni $index"
        PortType.DANTE -> "Dante $index"
        PortType.SLOT -> "Slot$slot-$index"
    }
    val key: String get() = when (type) { PortType.NONE -> "" ; PortType.SLOT -> "SLOT$slot-$index"; else -> "${type.name}$index" }

    companion object {
        private val slotRe = Regex("""(?i)^slot\s*(\d+)\s*[-:]\s*(\d+)$""")
        private val portRe = Regex("""(?i)^(omni|dante)\s*(\d+)$""")
        fun parse(rawIn: String): PatchPort {
            val s = rawIn.trim()
            if (s.isEmpty()) return PatchPort(PortType.NONE)
            slotRe.find(s)?.let { return PatchPort(PortType.SLOT, it.groupValues[2].toInt(), it.groupValues[1].toInt()) }
            portRe.find(s)?.let {
                val t = if (it.groupValues[1].lowercase() == "omni") PortType.OMNI else PortType.DANTE
                return PatchPort(t, it.groupValues[2].toInt())
            }
            return PatchPort(PortType.NONE, raw = rawIn) // unknown syntax: preserve
        }
    }
}

data class ChannelRow(
    val id: Int,                       // stable index in file
    val direction: Direction,
    val number: Int,
    val name: String,
    val color: YamahaColor,
    val colorRaw: String? = null,
    val port: PatchPort,
    val phantom: Boolean,
    val phaseReverse: Boolean,
    val gainDb: Int?,
    val extra: Map<Int, String> = emptyMap()   // columns we don't model, by column index (lossless round-trip)
)

fun filterRows(rows: List<ChannelRow>, query: String, dir: Direction?): List<ChannelRow> {
    val q = query.trim().lowercase()
    return rows.filter { r ->
        (dir == null || r.direction == dir) &&
            (q.isEmpty() || r.name.lowercase().contains(q) || r.number.toString() == q ||
                r.port.toCsv().lowercase().contains(q) || r.color.csvName.lowercase().contains(q))
    }
}
