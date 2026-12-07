package com.yamahatool

import com.yamahatool.binary.BinaryInspector
import com.yamahatool.binary.ChunkWalker
import org.junit.Assert.*
import org.junit.Test

class StringsTest {
    @Test fun `ascii extraction`() {
        val bytes = "hello world".toByteArray(Charsets.US_ASCII) + ByteArray(10) + "MEMAPI".toByteArray(Charsets.US_ASCII)
        val strings = BinaryInspector.extractStrings(bytes, ChunkWalker.walk(bytes))
        assertTrue(strings.any { it.text == "hello world" && it.encoding == "ASCII" })
        assertTrue(strings.any { it.text == "MEMAPI" && it.encoding == "ASCII" })
    }

    @Test fun `utf16le extraction`() {
        val s = "KICK"
        val bytes = ByteArray(s.length * 2)
        s.forEachIndexed { i, c -> bytes[i * 2] = c.code.toByte(); bytes[i * 2 + 1] = 0 }
        val strings = BinaryInspector.extractStrings(bytes, ChunkWalker.walk(bytes), minLen = 3)
        assertTrue(strings.any { it.encoding == "UTF-16LE" && it.text == "KICK" })
    }
}
