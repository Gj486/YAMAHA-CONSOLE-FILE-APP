package com.yamahatool.domain

object BatchRename {
    private val RANGE = Regex("""(\d+)\s*-\s*(\d+)""")

    /**
     * Build names for [count] channels.
     * "N-M" range -> sequential numbers from N. "#" -> running index (startIndex..).
     * No token -> constant. Truncates to [maxLength].
     */
    fun buildNames(pattern: String, startIndex: Int, count: Int, maxLength: Int, zeroPad: Int = 0): List<String> {
        if (count <= 0) return emptyList()
        if (pattern.isBlank()) return List(count) { "" }
        val range = RANGE.find(pattern)
        val result = mutableListOf<String>()
        if (range != null) {
            val prefix = pattern.substring(0, range.range.first)
            val suffix = pattern.substring(range.range.last + 1)
            val start = range.groupValues[1].toIntOrNull() ?: startIndex
            for (i in 0 until count) {
                val n = start + i
                val s = if (zeroPad > 0) n.toString().padStart(zeroPad, '0') else n.toString()
                result.add((prefix + s + suffix).take(maxLength))
            }
        } else if (pattern.contains("#")) {
            for (i in 0 until count) {
                val n = startIndex + i
                val s = if (zeroPad > 0) n.toString().padStart(zeroPad, '0') else n.toString()
                result.add(pattern.replace("#", s).take(maxLength))
            }
        } else {
            val c = pattern.take(maxLength)
            for (i in 0 until count) result.add(c)
        }
        return result
    }
}
