package com.yamahatool

import com.yamahatool.data.YamahaCsv
import com.yamahatool.domain.*
import org.junit.Assert.*
import org.junit.Test

class CsvRoundTripTest {
    private val sample = "CH,Name,Color,Port,+48V,Phase,Gain,Notes\r\n1,Kick,RED,Omni 1,ON,OFF,32,\"a,b\"\r\n2,Snare,BLUE,Dante 5,OFF,ON,20,x\r\n"

    @Test fun roundTripKeepsUnknownColumns() {
        val doc = YamahaCsv.parse(sample.toByteArray(), Direction.INPUT)
        assertEquals(2, doc.rows.size)
        assertEquals("a,b", doc.rows[0].extra[7])
        assertEquals(sample, String(YamahaCsv.export(doc, doc.rows)))
    }

    @Test fun detectsDuplicates() {
        val doc = YamahaCsv.parse(sample.replace("Dante 5", "Omni 1").toByteArray(), Direction.INPUT)
        assertTrue(Validator.validate(doc.rows, ConsoleProfile.CL_QL).any { it.message.contains("I/O conflict") })
    }

    @Test fun batchRename() {
        assertEquals(listOf("Tom 1", "Tom 2", "Tom 3", "Tom 4"), BatchRename.generate("Tom 1-4", 4, 8))
    }
}
