package com.yamahatool.domain

enum class Severity { ERROR, WARNING }
data class Issue(val severity: Severity, val rowIds: List<Int>, val message: String)

object Validator {
    fun validate(rows: List<ChannelRow>, p: ConsoleProfile): List<Issue> {
        val out = mutableListOf<Issue>()
        rows.groupBy { it.direction to it.number }.filter { it.value.size > 1 }.forEach { (k, v) ->
            out += Issue(Severity.ERROR, v.map { it.id }, "Duplicate ${k.first.name} channel number ${k.second}")
        }
        rows.filter { it.port.type != PortType.NONE }.groupBy { it.direction to it.port.key }
            .filter { it.value.size > 1 }.forEach { (k, v) ->
                out += Issue(Severity.ERROR, v.map { it.id }, "I/O conflict: ${k.second} used by " +
                    v.joinToString { "${it.direction.name.take(3)} ${it.number}" })
            }
        rows.forEach { r ->
            if (r.name.length > p.nameMaxLen)
                out += Issue(Severity.ERROR, listOf(r.id), "Ch ${r.number}: name longer than ${p.nameMaxLen} chars")
            if (r.name.any { it.code !in 32..126 })
                out += Issue(Severity.WARNING, listOf(r.id), "Ch ${r.number}: non-ASCII characters in name")
            r.gainDb?.let { g -> if (g !in p.gainMin..p.gainMax)
                out += Issue(Severity.ERROR, listOf(r.id), "Ch ${r.number}: gain $g dB outside ${p.gainMin}..${p.gainMax}") }
            if (r.direction == Direction.OUTPUT && (r.phantom || r.gainDb != null))
                out += Issue(Severity.WARNING, listOf(r.id), "Out ${r.number}: phantom/gain has no meaning on outputs")
        }
        return out
    }
}
