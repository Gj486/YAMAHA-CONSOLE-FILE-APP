package com.yamahatool

import com.yamahatool.domain.*
import org.junit.Assert.*
import org.junit.Test

class ValidationTest {
    private fun ch(num: Int, dir: Direction = Direction.INPUT, name: String = "Ch$num",
                   port: String = "P$num", gain: Float = 0f) = Channel(
        num, dir, num, name, "", port, false, false, gain
    )

    @Test fun `duplicate numbers`() {
        val r = Validation.validate(listOf(ch(1), ch(1)), ConsoleProfiles.CL_QL)
        assertTrue(r.errors.any { it.message.contains("Duplicate") })
    }

    @Test fun `duplicate ports`() {
        val r = Validation.validate(listOf(ch(1, port = "INPUT1"), ch(2, port = "INPUT1")), ConsoleProfiles.CL_QL)
        assertTrue(r.errors.any { it.message.contains("port") })
    }

    @Test fun `name too long`() {
        val r = Validation.validate(listOf(ch(1, name = "TOOLONGNAME")), ConsoleProfiles.CL_QL)
        assertTrue(r.errors.any { it.message.contains("exceeds") })
    }

    @Test fun `gain out of range`() {
        val r = Validation.validate(listOf(ch(1, gain = 100f)), ConsoleProfiles.CL_QL)
        assertTrue(r.errors.any { it.message.contains("out of") })
    }

    @Test fun `gain below min`() {
        val r = Validation.validate(listOf(ch(1, gain = -30f)), ConsoleProfiles.CL_QL)
        assertTrue(r.errors.any { it.message.contains("out of") })
    }

    @Test fun `empty name is warning`() {
        val r = Validation.validate(listOf(ch(1, name = "")), ConsoleProfiles.CL_QL)
        assertTrue(r.warnings.any { it.message.contains("Empty") })
    }

    @Test fun `-inf gain on output not an error`() {
        val r = Validation.validate(listOf(ch(1, Direction.OUTPUT, gain = Float.NEGATIVE_INFINITY)), ConsoleProfiles.CL_QL)
        assertFalse(r.errors.any { it.message.contains("out of") })
    }
}
