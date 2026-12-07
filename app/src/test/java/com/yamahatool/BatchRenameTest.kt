package com.yamahatool

import com.yamahatool.domain.BatchRename
import org.junit.Assert.*
import org.junit.Test

class BatchRenameTest {
    @Test fun `Tom 1-4`() {
        assertEquals(listOf("Tom 1", "Tom 2", "Tom 3", "Tom 4"),
            BatchRename.buildNames("Tom 1-4", 1, 4, 8, 0))
    }

    @Test fun `Vox hash`() {
        assertEquals(listOf("Vox 1", "Vox 2", "Vox 3"),
            BatchRename.buildNames("Vox #", 1, 3, 8, 0))
    }

    @Test fun `Kick constant`() {
        assertEquals(listOf("Kick", "Kick", "Kick"),
            BatchRename.buildNames("Kick", 1, 3, 8, 0))
    }

    @Test fun `truncation to max`() {
        BatchRename.buildNames("Tom 1-4", 1, 4, 4, 0).forEach { assertTrue(it.length <= 4) }
    }

    @Test fun `zero padding`() {
        assertEquals(listOf("Ch 01", "Ch 02", "Ch 03"),
            BatchRename.buildNames("Ch #", 1, 3, 8, 2))
    }
}
