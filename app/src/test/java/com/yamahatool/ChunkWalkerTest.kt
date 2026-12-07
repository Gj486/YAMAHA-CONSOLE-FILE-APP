package com.yamahatool

import com.yamahatool.binary.ChunkWalker
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ChunkWalkerTest {
    private fun buildSynthetic(): ByteArray {
        // Chunk 0: 0x30 bytes, tag=0x01, len=0x28. u16 at 0x0C = 0x012C.
        val c0 = ByteBuffer.allocate(0x30).order(ByteOrder.BIG_ENDIAN)
        c0.put(0x01); c0.put(0x00); c0.put(0x00); c0.put(0x00)
        c0.putInt(0x28)
        c0.position(0x0C); c0.putShort(0x012C.toShort())
        c0.position(0x10); c0.put("QL [WIN, 5.8.0.25]".toByteArray())
        val chunk0 = c0.array()

        // Chunk 1: directory, tag=0x02, len=0x960 (300 * 8)
        val dirPayload = ByteBuffer.allocate(0x960).order(ByteOrder.BIG_ENDIAN)
        for (i in 0 until 300) {
            dirPayload.putShort(i.toShort())
            dirPayload.putShort(0)
            dirPayload.putInt(0x100 + i * 4)
        }
        val c1 = ByteBuffer.allocate(8 + 0x960).order(ByteOrder.BIG_ENDIAN)
        c1.put(0x02); c1.put(0x00); c1.put(0x00); c1.put(0x00); c1.putInt(0x960)
        c1.put(dirPayload.array())

        // Chunk 2: tag-3, len=0xAE64
        val blockLen = 0xAE64
        val payload = ByteArray(blockLen)
        "MEMAPI".toByteArray().copyInto(payload, 0x10)
        "#ANDROLOLO".toByteArray().copyInto(payload, 0x54)
        "KICK".toByteArray().copyInto(payload, 0x5430)
        val c2 = ByteBuffer.allocate(8 + blockLen).order(ByteOrder.BIG_ENDIAN)
        c2.put(0x03); c2.put(0x00); c2.put(0x00); c2.put(0x00); c2.putInt(blockLen)
        c2.put(payload)

        // Trailing records: 296 * 8
        val recs = ByteArray(296 * 8)
        return chunk0 + c1.array() + c2.array() + recs
    }

    @Test fun `synthetic file walks correctly`() {
        val w = ChunkWalker.walk(buildSynthetic())
        assertEquals(3, w.chunks.size)
        assertEquals(0x01, w.chunks[0].tag)
        assertEquals(0x28L, w.chunks[0].length)
        assertEquals(0x02, w.chunks[1].tag)
        assertEquals(0x960L, w.chunks[1].length)
        assertEquals(0x03, w.chunks[2].tag)
        assertEquals(0xAE64L, w.chunks[2].length)
        assertTrue(w.unparsedRegions.isNotEmpty())
    }

    @Test fun `directory parses 300 entries and count check`() {
        val bytes = buildSynthetic()
        val w = ChunkWalker.walk(bytes)
        val r = ChunkWalker.parseDirectory(bytes, w)
        assertEquals(300, r.entries.size)
        assertEquals(0, r.entries[0].id)
        // Directory entries are not chunk starts (offsets in synthetic are fake)
        assertFalse(r.entries[0].isChunkStart)
    }

    @Test fun `truncated file no exception`() {
        val bytes = buildSynthetic().copyOfRange(0, 20)
        val w = ChunkWalker.walk(bytes)
        assertTrue(w.warnings.isNotEmpty())
    }

    @Test fun `length past EOF stops with warning`() {
        val bytes = byteArrayOf(0x01, 0, 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte())
        val w = ChunkWalker.walk(bytes)
        assertEquals(0, w.chunks.size)
        assertTrue(w.warnings.isNotEmpty())
    }

    @Test fun `zero-length chunk produces warning`() {
        val bytes = byteArrayOf(0x01, 0, 0, 0, 0, 0, 0, 0)
        val w = ChunkWalker.walk(bytes)
        assertEquals(1, w.chunks.size)
        assertTrue(w.warnings.any { it.contains("zero length") })
    }

    @Test fun `empty file no exception`() {
        val w = ChunkWalker.walk(ByteArray(0))
        assertEquals(0, w.chunks.size)
    }

    @Test fun `less than 8 bytes no exception`() {
        val w = ChunkWalker.walk(ByteArray(5))
        assertEquals(0, w.chunks.size)
        assertTrue(w.unparsedRegions.isNotEmpty())
    }
}
