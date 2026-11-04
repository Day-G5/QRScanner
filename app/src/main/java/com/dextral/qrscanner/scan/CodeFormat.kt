package com.dextral.qrscanner.scan

/** Barcode symbologies the app scans and creates. Independent of ML Kit / ZXing constants so it stays testable. */
enum class CodeFormat(val label: String, val isProduct: Boolean = false, val is1D: Boolean = false) {
    QR_CODE("QR code"),
    EAN_13("EAN-13", isProduct = true, is1D = true),
    EAN_8("EAN-8", isProduct = true, is1D = true),
    UPC_A("UPC-A", isProduct = true, is1D = true),
    UPC_E("UPC-E", isProduct = true, is1D = true),
    CODE_128("Code 128", is1D = true),
    CODE_39("Code 39", is1D = true),
    CODE_93("Code 93", is1D = true),
    CODABAR("Codabar", is1D = true),
    ITF("ITF", is1D = true),
    DATA_MATRIX("Data Matrix"),
    PDF_417("PDF417"),
    AZTEC("Aztec"),
    UNKNOWN("Barcode");

    companion object {
        fun fromName(name: String?): CodeFormat = entries.firstOrNull { it.name == name } ?: UNKNOWN
    }
}
