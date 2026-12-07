package com.yamahatool.domain

/** "Tom 1-4" -> Tom 1, Tom 2, Tom 3, Tom 4 (continues past the range if more rows are selected).
 *  "Vox #" -> Vox 1, Vox 2 ...   "Kick" -> Kick 1, Kick 2 ... Names are trimmed to maxLen, keeping the number. */
object BatchRename {
    private val range = Regex("""^(.*?)(\s*)(\d+)\s*-\s*(\d+)$""")

    fun generate(pattern: String, count: Int, maxLen: Int): List<String> {
        val p = pattern.trim()
        val m = range.find(p)
        return List(count) { i ->
            when {
                m != null -> {
                    val startStr = m.groupValues[3]
                    val n = startStr.toInt() + i
                    val num = n.toString().padStart(if (startStr.startsWith("0")) startStr.length else 0, '0')
                    fit(m.groupValues[1], m.groupValues[2], num, maxLen)
                }
                p.contains('#') -> p.replace("#", (i + 1).toString()).take(maxLen)
                else -> fit(p, " ", (i + 1).toString(), maxLen)
            }
        }
    }

    private fun fit(base: String, sep: String, num: String, maxLen: Int): String {
        val full = base + sep + num
        if (full.length <= maxLen) return full
        val tail = sep + num
        if (tail.length < maxLen) return base.take(maxLen - tail.length) + tail
        return base.trimEnd().take((maxLen - num.length).coerceAtLeast(0)) + num
    }
}
