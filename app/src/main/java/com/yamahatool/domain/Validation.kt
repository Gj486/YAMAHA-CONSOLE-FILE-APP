package com.yamahatool.domain

sealed class Issue {
    abstract val message: String
    data class Error(override val message: String) : Issue()
    data class Warning(override val message: String) : Issue()
}

data class ValidationResult(
    val errors: List<Issue.Error>,
    val warnings: List<Issue.Warning>
) {
    val hasErrors: Boolean get() = errors.isNotEmpty()
}

object Validation {
    fun validate(channels: List<Channel>, profile: ConsoleProfile): ValidationResult {
        val errors = mutableListOf<Issue.Error>()
        val warnings = mutableListOf<Issue.Warning>()

        val dirNum = mutableMapOf<Pair<Direction, Int>, MutableList<Int>>()
        channels.forEach { dirNum.getOrPut(it.direction to it.number) { mutableListOf() }.add(it.rowIndex) }
        dirNum.filter { it.value.size > 1 }.forEach { (k, rows) ->
            errors.add(Issue.Error("Duplicate ${k.first} #${k.second} (rows ${rows.joinToString(",")})"))
        }

        val dirPort = mutableMapOf<Pair<Direction, String>, MutableList<Int>>()
        channels.filter { it.port.isNotBlank() }.forEach { dirPort.getOrPut(it.direction to it.port) { mutableListOf() }.add(it.rowIndex) }
        dirPort.filter { it.value.size > 1 }.forEach { (k, rows) ->
            errors.add(Issue.Error("Duplicate ${k.first} port '${k.second}' (rows ${rows.joinToString(",")})"))
        }

        channels.forEach { ch ->
            if (ch.name.length > profile.maxNameLength) {
                errors.add(Issue.Error("Name '${ch.name}' exceeds ${profile.maxNameLength} (row ${ch.rowIndex})"))
            }
        }

        // Gain validation only for INPUT (outputs have no HA gain)
        channels.filter { it.direction == Direction.INPUT }.forEach { ch ->
            if (ch.gainDb != Float.NEGATIVE_INFINITY &&
                (ch.gainDb < profile.gainMin || ch.gainDb > profile.gainMax)) {
                errors.add(Issue.Error("Gain ${ch.gainDb} dB out of [${profile.gainMin}, ${profile.gainMax}] (row ${ch.rowIndex})"))
            }
        }

        channels.filter { it.name.isBlank() }.forEach {
            warnings.add(Issue.Warning("Empty name (row ${it.rowIndex})"))
        }

        channels.groupBy { it.name.trim() }
            .filter { it.key.isNotBlank() && it.value.size > 1 }
            .forEach { (name, list) ->
                warnings.add(Issue.Warning("Duplicate name '$name' (rows ${list.joinToString(",") { it.rowIndex.toString() }})"))
            }

        channels.filter {
            it.direction == Direction.OUTPUT &&
                (it.phantom || (it.gainDb != 0f && it.gainDb != Float.NEGATIVE_INFINITY))
        }.forEach {
            warnings.add(Issue.Warning("Phantom/gain on output ch ${it.number} (row ${it.rowIndex})"))
        }

        return ValidationResult(errors, warnings)
    }
}
