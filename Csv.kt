package com.yamahatool.data

/** Minimal RFC-4180 reader/writer (quotes, escaped quotes, embedded delimiters/newlines). */
object Csv {
    fun detectDelimiter(text: String): Char {
        val first = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        return listOf(',', ';', '\t').maxBy { c -> first.count { it == c } }
    }

    fun parse(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val sb = StringBuilder()
        var inQ = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                inQ -> if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { sb.append('"'); i++ } else inQ = false
                } else sb.append(c)
                c == '"' -> inQ = true
                c == delimiter -> { row.add(sb.toString()); sb.clear() }
                c == '\r' -> {}
                c == '\n' -> { row.add(sb.toString()); sb.clear(); rows.add(row); row = mutableListOf() }
                else -> sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) { row.add(sb.toString()); rows.add(row) }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }

    fun write(rows: List<List<String>>, delimiter: Char): String = buildString {
        for (r in rows) {
            append(r.joinToString(delimiter.toString()) { f ->
                if (f.any { it == delimiter || it == '"' || it == '\n' || it == '\r' })
                    "\"" + f.replace("\"", "\"\"") + "\"" else f
            })
            append("\r\n")
        }
    }
}
