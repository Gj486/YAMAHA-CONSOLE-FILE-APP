package com.yamahatool.domain

enum class Direction { INPUT, OUTPUT, UNKNOWN }

data class NamedColour(val name: String, val argb: Long)

data class ConsoleProfile(
    val id: String,
    val displayName: String,
    val maxNameLength: Int,
    val gainMin: Float,
    val gainMax: Float,
    val colourPalette: List<NamedColour>,
    val inputPortPrefixes: List<String>,
    val outputPortPrefixes: List<String>
)

object ConsoleProfiles {
    // ASSUMPTION: verify against real CL/QL Editor CSV export.
    val CL_QL = ConsoleProfile(
        id = "CL_QL",
        displayName = "CL / QL",
        maxNameLength = 8, // ASSUMPTION
        gainMin = -6f,     // ASSUMPTION
        gainMax = 66f,     // ASSUMPTION
        colourPalette = listOf(
            NamedColour("Red", 0xFFE53935),
            NamedColour("Orange", 0xFFFB8C00),
            NamedColour("Yellow", 0xFFFDD835),
            NamedColour("Green", 0xFF43A047),
            NamedColour("Cyan", 0xFF00ACC1),
            NamedColour("Blue", 0xFF1E88E5),
            NamedColour("Purple", 0xFF8E24AA),
            NamedColour("Pink", 0xFFD81B60),
            NamedColour("White", 0xFFFFFFFF),
            NamedColour("Light Blue", 0xFF90CAF9),
            NamedColour("Grey", 0xFF9E9E9E),
            NamedColour("Off", 0xFF000000)
        ), // ASSUMPTION: exact palette names to verify
        inputPortPrefixes = listOf("INPUT", "OMNI", "DANTE", "SLOT"), // ASSUMPTION
        outputPortPrefixes = listOf("OMNI", "DANTE", "SLOT")          // ASSUMPTION
    )

    val DM7 = CL_QL.copy(id = "DM7", displayName = "DM7", maxNameLength = 8) // ASSUMPTION
    val ALL = listOf(CL_QL, DM7)
    fun byId(id: String) = ALL.firstOrNull { it.id == id } ?: CL_QL
}

data class Channel(
    val rowIndex: Int,
    val direction: Direction,
    val number: Int,
    val name: String,
    val colour: String,
    val port: String,
    val phantom: Boolean,
    val phaseReversed: Boolean,
    val gainDb: Float
)

enum class Field(val preferredAliases: List<String>) {
    DIRECTION(listOf("Direction", "Dir", "I/O")),
    NUMBER(listOf("Channel", "Ch", "Ch#", "Number", "No")),
    NAME(listOf("Name", "Channel Name", "Ch Name", "Label")),
    COLOUR(listOf("Color", "Colour", "Ch Color", "Ch Colour")),
    PORT(listOf("Port", "Patch", "Input Patch", "Output Patch")),
    PHANTOM(listOf("+48V", "48V", "Phantom")),
    PHASE(listOf("Phase", "Phase Reverse", "Polarity")),
    GAIN(listOf("HA Gain", "Gain", "Head Amp Gain"));
}
