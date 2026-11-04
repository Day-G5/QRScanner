package com.dextral.qrscanner.scan

/** A code the user is looking at: just scanned, created, or reopened from history. */
data class ScanResult(
    val raw: String,
    val format: CodeFormat,
    val parsed: ParsedCode,
    /** Row in the history table, or null if scans are not being saved. */
    val historyId: Long?,
    val favorite: Boolean = false,
)
