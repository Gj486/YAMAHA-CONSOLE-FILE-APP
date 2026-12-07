package com.yamahatool

import com.yamahatool.data.Csv
import com.yamahatool.data.YamahaCsv
import com.yamahatool.domain.ConsoleProfiles
import org.junit.Assert.*
import org.junit.Test

class CsvTest {
    @Test fun `quoted fields with delimiter and newline`() {
        val text = "a,\"b,c\",\"d\ne\",f\n"
        val rows = Csv.parse(text, ',')
        assertEquals(1, rows.size)
        assertEquals(listOf("a", "b,c", "d\ne", "f"), rows[0])
    }

    @Test fun `semicolon delimiter auto-detect`() {
        val text = "Channel;Name\n1;Kick\n2;Snare"
        assertEquals(';', Csv.detectDelimiter(text))
        assertEquals(3, Csv.parse(text, ';').size)
    }

    @Test fun `BOM preserved on round-trip`() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val content = "Channel,Name\n1,Kick\n".toByteArray(Charsets.UTF_8)
        val doc = YamahaCsv.parse(bom + content, ConsoleProfiles.CL_QL)
        assertNotNull(doc.bom)
        assertEquals(3, doc.bom!!.size)
        assertArrayEquals(bom, doc.toBytes().copyOfRange(0, 3))
    }

    @Test fun `preamble preserved`() {
        val text = "Yamaha Editor File\nVersion 5.8\nChannel,Name,Color\n1,Kick,Red\n"
        val doc = YamahaCsv.parse(text.toByteArray(Charsets.UTF_8), ConsoleProfiles.CL_QL)
        assertEquals(2, doc.preambleLines.size)
        assertEquals("Yamaha Editor File", doc.preambleLines[0])
    }

    @Test fun `exact header match only - contains is not enough`() {
        val text = "This line contains Channel and Name in text\nChannel,Name,Color\n1,Kick,Red\n"
        val doc = YamahaCsv.parse(text.toByteArray(Charsets.UTF_8), ConsoleProfiles.CL_QL)
        assertTrue(doc.preambleLines.any { it.contains("This line contains") })
    }

    @Test fun `no mutations preserves bytes exactly`() {
        val text = "Channel,Name,Color\n1,Kick,Red\n2,Snare,Blue\n"
        val doc = YamahaCsv.parse(text.toByteArray(Charsets.UTF_8), ConsoleProfiles.CL_QL)
        val out = String(doc.toBytes(), Charsets.UTF_8)
        assertEquals(text, out)
    }

    @Test fun `non-normalized values round-trip`() {
        val text = "Direction,Channel,Name,Color,Port,+48V,Phase,HA Gain\nIN,1,Kick,Light Blue,INPUT,1,Yes,12.5\n"
        val doc = YamahaCsv.parse(text.toByteArray(Charsets.UTF_8), ConsoleProfiles.CL_QL)
        val out = String(doc.toBytes(), Charsets.UTF_8)
        assertTrue(out.contains("Light Blue"))
        assertTrue(out.contains("INPUT"))
        assertTrue(out.contains("12.5"))
        assertTrue(out.contains("1,Yes"))
    }

    @Test fun `unknown colour preserved`() {
        val text = "Channel,Name,Color\n1,Kick,MagentaCustom\n"
        val doc = YamahaCsv.parse(text.toByteArray(Charsets.UTF_8), ConsoleProfiles.CL_QL)
        assertTrue(String(doc.toBytes(), Charsets.UTF_8).contains("MagentaCustom"))
    }

    @Test fun `-inf gain preserved on round-trip`() {
        val text = "Channel,Name,HA Gain\n1,Kick,-inf\n"
        val doc = YamahaCsv.parse(text.toByteArray(Charsets.UTF_8), ConsoleProfiles.CL_QL)
        val out = String(doc.toBytes(), Charsets.UTF_8)
        assertTrue(out.contains("-inf"))
    }
}
