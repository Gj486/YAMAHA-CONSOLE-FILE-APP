package com.yamahatool.binary

data class Chunk(val offset: Long, val tag: Int, val length: Long, val payloadOffset: Long) {
    val endOffset: Long get() = offset + 8 + length
}

data class DirectoryEntry(val index: Int, val id: Int, val offset: Long, val isChunkStart: Boolean)

data class WalkResult(
    val chunks: List<Chunk>,
    val warnings: List<String>,
    val unparsedRegions: List<Pair<Long, Long>>,
    val fileSize: Long
)

data class DirResult(val entries: List<DirectoryEntry>, val warnings: List<String>)

object ChunkWalker {
    fun walk(bytes: ByteArray): WalkResult {
        val chunks = mutableListOf<Chunk>()
        val warnings = mutableListOf<String>()
        val unparsed = mutableListOf<Pair<Long, Long>>()
        val size = bytes.size.toLong()
        var pos = 0L
        while (pos + 8 <= size) {
            val tag = bytes[pos.toInt()].toInt() and 0xFF
            val b1 = bytes[(pos + 1).toInt()].toInt() and 0xFF
            val b2 = bytes[(pos + 2).toInt()].toInt() and 0xFF
            val b3 = bytes[(pos + 3).toInt()].toInt() and 0xFF
            if (b1 != 0 || b2 != 0 || b3 != 0)
                warnings.add("Chunk at 0x${pos.toString(16)}: nonzero padding")
            val length = readU32BE(bytes, pos + 4)
            if (length < 0L) { warnings.add("Chunk at 0x${pos.toString(16)}: invalid length"); unparsed.add(pos to size); break }
            val end = pos + 8 + length
            if (end > size) { warnings.add("Chunk at 0x${pos.toString(16)}: length $length past EOF"); unparsed.add(pos to size); break }
            if (length == 0L) warnings.add("Chunk at 0x${pos.toString(16)}: zero length")
            chunks.add(Chunk(pos, tag, length, pos + 8))
            pos = end
        }
        if (pos < size) {
            unparsed.add(pos to size)
            warnings.add("${size - pos} trailing bytes unparsed")
        }
        return WalkResult(chunks, warnings, unparsed, size)
    }

    fun parseDirectory(bytes: ByteArray, walk: WalkResult): DirResult {
        val warnings = mutableListOf<String>()
        val dirChunk = walk.chunks.firstOrNull { it.tag == 0x02 }
            ?: return DirResult(emptyList(), listOf("no tag 0x02 directory chunk"))
        if (dirChunk.length % 8 != 0L) {
            warnings.add("directory length ${dirChunk.length} not multiple of 8")
            return DirResult(emptyList(), warnings)
        }
        val count = (dirChunk.length / 8).toInt()
        val declaredCount = if (bytes.size >= 0x0E)
            ((bytes[0x0C].toInt() and 0xFF) shl 8) or (bytes[0x0D].toInt() and 0xFF)
        else -1
        if (declaredCount >= 0 && declaredCount != count)
            warnings.add("directory count mismatch: declared=$declaredCount actual=$count")
        val chunkStarts = walk.chunks.map { it.offset }.toSet()
        val entries = mutableListOf<DirectoryEntry>()
        for (i in 0 until count) {
            val base = dirChunk.payloadOffset + i * 8
            if (base + 8 > bytes.size) { warnings.add("entry $i truncated"); break }
            val id = readU16BE(bytes, base)
            val offset = readU32BE(bytes, base + 4)
            if (offset >= bytes.size) warnings.add("entry $i offset 0x${offset.toString(16)} past EOF")
            entries.add(DirectoryEntry(i, id, offset, chunkStarts.contains(offset)))
        }
        return DirResult(entries, warnings)
    }

    fun readU16BE(b: ByteArray, off: Long): Int {
        val o = off.toInt()
        return ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    }
    fun readU32BE(b: ByteArray, off: Long): Long {
        val o = off.toInt()
        return ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or
               ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)
    }
    fun readU32LE(b: ByteArray, off: Long): Long {
        val o = off.toInt()
        return ((b[o + 3].toLong() and 0xFF) shl 24) or ((b[o + 2].toLong() and 0xFF) shl 16) or
               ((b[o + 1].toLong() and 0xFF) shl 8) or (b[o].toLong() and 0xFF)
    }
}
