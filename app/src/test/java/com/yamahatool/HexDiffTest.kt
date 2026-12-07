package com.yamahatool

import com.yamahatool.binary.BlockDiff
import com.yamahatool.binary.ChunkWalker
import com.yamahatool.binary.HexDiff
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class HexDiffTest {
    @Test fun `same offset change`() {
        val a = ByteArray(100) { it.toByte() }
        val b = a.copyOf(); b[42] = 0xFF.toByte()
        val d = HexDiff.diff(a, b)
        assertEquals(1, d.regions.size)
        assertEquals(42L, d.regions[0].start)
        assertEquals(43L, d.regions[0].end)
    }

    @Test fun `size mismatch tail`() {
        val a = ByteArray(100)
        val b = ByteArray(120)
        val d = HexDiff.diff(a, b)
        assertEquals(1, d.tails.size)
        assertEquals("B", d.tails[0].side)
        assertEquals(100L, d.tails[0].start)
        assertEquals(20, d.tails[0].bytes.size)
    }

    @Test fun `merge gap`() {
        val a = ByteArray(100)
        val b = a.copyOf()
        b[10] = 1; b[12] = 1; b[20] = 1
        val d = HexDiff.diff(a, b, mergeGap = 3)
        assertEquals(2, d.regions.size)
        assertEquals(10L, d.regions[0].start)
        assertEquals(13L, d.regions[0].end)
        assertEquals(20L, d.regions[1].start)
    }

    @Test fun `block diff one-byte relative offsets`() {
        val blockLen = 0x100
        val b1 = ByteBuffer.allocate(8 + blockLen).order(ByteOrder.BIG_ENDIAN)
        b1.put(0x03); b1.put(0x00); b1.put(0x00); b1.put(0x00); b1.putInt(blockLen)
        b1.put(ByteArray(blockLen))

        val b2 = ByteBuffer.allocate(8 + blockLen).order(ByteOrder.BIG_ENDIAN)
        b2.put(0x03); b2.put(0x00); b2.put(0x00); b2.put(0x00); b2.putInt(blockLen)
        val p2 = ByteArray(blockLen); p2[0x50] = 0xFF.toByte(); b2.put(p2)

        val file = b1.array() + b2.array()
        val w = ChunkWalker.walk(file)
        assertEquals(2, w.chunks.size)
        val bd = BlockDiff.sameFile(w.chunks[0], w.chunks[1], file)
        assertEquals(1, bd.regions.size)
        assertEquals(0x50L, bd.regions[0].relStart)
        assertEquals(w.chunks[0].payloadOffset + 0x50L, bd.regions[0].absA)
        assertEquals(w.chunks[1].payloadOffset + 0x50L, bd.regions[0].absB)
    }

    @Test fun `block diff size mismatch produces tail`() {
        val b1 = ByteBuffer.allocate(8 + 0x100).order(ByteOrder.BIG_ENDIAN)
        b1.put(0x03); b1.put(0x00); b1.put(0x00); b1.put(0x00); b1.putInt(0x100)
        b1.put(ByteArray(0x100))
        val b2 = ByteBuffer.allocate(8 + 0x120).order(ByteOrder.BIG_ENDIAN)
        b2.put(0x03); b2.put(0x00); b2.put(0x00); b2.put(0x00); b2.putInt(0x120)
        b2.put(ByteArray(0x120))
        val file = b1.array() + b2.array()
        val w = ChunkWalker.walk(file)
        val bd = BlockDiff.sameFile(w.chunks[0], w.chunks[1], file)
        assertNotNull(bd.tailB)
    }
}
