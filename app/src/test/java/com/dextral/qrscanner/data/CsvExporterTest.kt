package com.dextral.qrscanner.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExporterTest {
    private fun item(content: String, title: String = "t", fav: Boolean = false, ts: Long = 0L) =
        HistoryEntity(1, HistoryEntity.SCANNED, "QR_CODE", "TEXT", content, title, fav, ts)

    @Test fun headerAndRow() {
        val csv = CsvExporter.toCsv(listOf(item("hello", "Hello", fav = true, ts = 1_773_583_200_000L)))
        val lines = csv.split("\r\n")
        assertEquals("time_utc,kind,type,format,favorite,title,content", lines[0])
        assertEquals("2026-03-15T14:00:00Z,SCANNED,TEXT,QR_CODE,yes,Hello,hello", lines[1])
        assertEquals("", lines[2])
    }

    @Test fun quotesCommasQuotesAndNewlines() {
        assertEquals("\"a,b\"", CsvExporter.cell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.cell("say \"hi\""))
        assertEquals("\"l1\nl2\"", CsvExporter.cell("l1\nl2"))
        assertEquals("plain", CsvExporter.cell("plain"))
    }

    @Test fun formulaInjectionIsDefused() {
        for (s in listOf("=1+1", "+cmd|' /C calc'!A0", "-2+3", "@SUM(A1)")) {
            assertTrue(s, CsvExporter.cell(s).trim('"').startsWith("'"))
        }
        assertEquals("a=b", CsvExporter.cell("a=b"))
    }

    @Test fun emptyHistoryIsHeaderOnly() {
        assertEquals("time_utc,kind,type,format,favorite,title,content\r\n", CsvExporter.toCsv(emptyList()))
    }

    @Test fun likeEscaping() {
        assertEquals("100\\%\\_x\\\\", HistoryRepository.escapeLike("100%_x\\"))
    }
}
