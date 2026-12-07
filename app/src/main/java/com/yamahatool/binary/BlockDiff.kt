package com.yamahatool.binary

data class BlockDiffRegion(
    val relStart: Long, val relEnd: Long,
    val absA: Long, val absB: Long,
    val bytesA: ByteArray, val bytesB: ByteArray
)

data class BlockDiffResult(
    val regions: List<BlockDiffRegion>,
    val tailA: TailRegion?, val tailB: TailRegion?,
    val blockAOffset: Long, val blockBOffset: Long
)

object BlockDiff {
    fun sameFile(blockA: Chunk, blockB: Chunk, bytes: ByteArray, mergeGap: Int = 3): BlockDiffResult {
        val a = bytes.copyOfRange(blockA.payloadOffset.toInt(), blockA.endOffset.toInt())
        val b = bytes.copyOfRange(blockB.payloadOffset.toInt(), blockB.endOffset.toInt())
        return build(a, b, blockA.payloadOffset, blockB.payloadOffset, mergeGap)
    }

    fun crossFile(blockA: Chunk, bytesA: ByteArray, blockB: Chunk, bytesB: ByteArray, mergeGap: Int = 3): BlockDiffResult {
        val a = bytesA.copyOfRange(blockA.payloadOffset.toInt(), blockA.endOffset.toInt())
        val b = bytesB.copyOfRange(blockB.payloadOffset.toInt(), blockB.endOffset.toInt())
        return build(a, b, blockA.payloadOffset, blockB.payloadOffset, mergeGap)
    }

    private fun build(a: ByteArray, b: ByteArray, absA: Long, absB: Long, mergeGap: Int): BlockDiffResult {
        val d = HexDiff.diff(a, b, mergeGap)
        val regions = d.regions.map {
            BlockDiffRegion(it.start, it.end, absA + it.start, absB + it.start, it.bytesA, it.bytesB)
        }
        val tailA = d.tails.firstOrNull { it.side == "A" }?.let { TailRegion("A", absA + it.start, it.bytes) }
        val tailB = d.tails.firstOrNull { it.side == "B" }?.let { TailRegion("B", absB + it.start, it.bytes) }
        return BlockDiffResult(regions, tailA, tailB, absA, absB)
    }
}
