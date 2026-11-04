package com.dextral.qrscanner.data

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** RFC 4180 CSV for the history export. Pure Kotlin. */
object CsvExporter {
    private val HEADER = listOf("time_utc", "kind", "type", "format", "favorite", "title", "content")
    private val TIME = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    fun toCsv(items: List<HistoryEntity>): String {
        val sb = StringBuilder()
        sb.append(HEADER.joinToString(",")).append("\r\n")
        for (i in items) {
            val time = Instant.ofEpochMilli(i.timestampMs).atOffset(ZoneOffset.UTC).format(TIME)
            sb.append(
                listOf(time, i.kind, i.type, i.format, if (i.favorite) "yes" else "no", i.title, maskSecrets(i))
                    .joinToString(",") { cell(it) }
            ).append("\r\n")
        }
        return sb.toString()
    }

    private val WIFI_PASSWORD = Regex("(?i)((?:;|WIFI:)P:)((?:\\\\.|[^;\\\\])*)")

    /** Wi-Fi passwords are not written to exported files. */
    internal fun maskSecrets(i: HistoryEntity): String =
        if (i.type == "WIFI") i.content.replace(WIFI_PASSWORD, "$1***") else i.content

    /**
     * Quotes a cell when needed and defuses spreadsheet formula injection: a scanned code starting with = + - @
     * (or a tab / CR) would otherwise run as a formula when the CSV is opened in Excel or Sheets.
     */
    fun cell(value: String): String {
        var v = value
        if (v.isNotEmpty() && v[0] in "=+-@\t\r") v = "'$v"
        val needsQuotes = v.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || v != v.trim()
        return if (needsQuotes) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }
}
