package com.dextral.qrscanner.generate

import com.dextral.qrscanner.scan.CodeFormat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Payload builders (text that goes inside a QR) for the content types the app can create. Pure Kotlin. */
object Payloads {
    /** Adds https:// to bare domains; leaves anything that already has a scheme alone. */
    fun url(input: String): String {
        val t = input.trim()
        return if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(t)) t else "https://$t"
    }

    /** `WIFI:T:WPA;S:ssid;P:pass;H:true;;` with the special characters `\ ; , : "` escaped. */
    fun wifi(ssid: String, password: String, security: WifiType, hidden: Boolean): String {
        val sb = StringBuilder("WIFI:T:").append(security.code).append(";S:").append(escapeWifi(ssid)).append(';')
        if (security != WifiType.NONE) sb.append("P:").append(escapeWifi(password)).append(';')
        if (hidden) sb.append("H:true;")
        return sb.append(';').toString()
    }

    fun email(address: String, subject: String = "", body: String = ""): String {
        val params = buildList {
            if (subject.isNotEmpty()) add("subject=" + enc(subject))
            if (body.isNotEmpty()) add("body=" + enc(body))
        }
        return "mailto:" + address.trim() + (if (params.isEmpty()) "" else "?" + params.joinToString("&"))
    }

    fun phone(number: String): String = "tel:" + number.trim().filterNot { it == ' ' }

    /** vCard 3.0. Only non-blank fields are written. */
    fun contact(name: String, phone: String = "", email: String = "", organization: String = "", website: String = ""): String {
        val lines = mutableListOf("BEGIN:VCARD", "VERSION:3.0")
        val n = name.trim()
        if (n.isNotEmpty()) {
            val family = n.substringAfterLast(' ', "")
            val given = if (family.isEmpty()) n else n.substringBeforeLast(' ')
            lines += "N:${escapeVCard(family)};${escapeVCard(given)};;;"
            lines += "FN:${escapeVCard(n)}"
        }
        if (organization.isNotBlank()) lines += "ORG:${escapeVCard(organization.trim())}"
        if (phone.isNotBlank()) lines += "TEL:${escapeVCard(phone.trim())}"
        if (email.isNotBlank()) lines += "EMAIL:${escapeVCard(email.trim())}"
        if (website.isNotBlank()) lines += "URL:${escapeVCard(website.trim())}"
        lines += "END:VCARD"
        return lines.joinToString("\r\n")
    }

    private fun escapeWifi(s: String) = buildString { for (c in s) { if (c in "\\;,:\"") append('\\'); append(c) } }
    private fun escapeVCard(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n").replace("\n", "\\n")
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}

enum class WifiType(val code: String, val label: String) {
    WPA("WPA", "WPA / WPA2 / WPA3"),
    WEP("WEP", "WEP"),
    NONE("nopass", "No password"),
}

/** Result of validating generator input: null error means OK. */
data class Validation(val error: String?) {
    val ok: Boolean get() = error == null
}

/** Encodes content to a ZXing [BitMatrix] and renders it to ARGB pixels. Pure JVM; the UI turns pixels into a Bitmap. */
object CodeGenerator {

    /** Formats that can be created. The first is the default. */
    val creatable: List<CodeFormat> = listOf(
        CodeFormat.QR_CODE, CodeFormat.CODE_128, CodeFormat.CODE_39, CodeFormat.EAN_13, CodeFormat.EAN_8,
        CodeFormat.UPC_A, CodeFormat.ITF, CodeFormat.DATA_MATRIX, CodeFormat.PDF_417, CodeFormat.AZTEC,
    )

    private fun BarcodeFormat?.orFail() = this ?: throw IllegalArgumentException("Unsupported format")

    fun zxingFormat(format: CodeFormat): BarcodeFormat? = when (format) {
        CodeFormat.QR_CODE -> BarcodeFormat.QR_CODE
        CodeFormat.CODE_128 -> BarcodeFormat.CODE_128
        CodeFormat.CODE_39 -> BarcodeFormat.CODE_39
        CodeFormat.EAN_13 -> BarcodeFormat.EAN_13
        CodeFormat.EAN_8 -> BarcodeFormat.EAN_8
        CodeFormat.UPC_A -> BarcodeFormat.UPC_A
        CodeFormat.ITF -> BarcodeFormat.ITF
        CodeFormat.DATA_MATRIX -> BarcodeFormat.DATA_MATRIX
        CodeFormat.PDF_417 -> BarcodeFormat.PDF_417
        CodeFormat.AZTEC -> BarcodeFormat.AZTEC
        else -> null
    }

    /** Human-readable hint about what a format accepts, for the input field. */
    fun hint(format: CodeFormat): String = when (format) {
        CodeFormat.EAN_13 -> "12 digits (check digit is added) or 13 digits"
        CodeFormat.EAN_8 -> "7 digits (check digit is added) or 8 digits"
        CodeFormat.UPC_A -> "11 digits (check digit is added) or 12 digits"
        CodeFormat.ITF -> "An even number of digits"
        CodeFormat.CODE_39 -> "Capital letters, digits and - . \$ / + % space"
        CodeFormat.CODE_128 -> "Any ASCII text"
        else -> "Any text"
    }

    fun validate(format: CodeFormat, content: String): Validation {
        if (zxingFormat(format) == null) return Validation("Unsupported format")
        if (content.isEmpty()) return Validation("Enter something to encode")
        fun digits(vararg lengths: Int): Validation {
            if (!content.all { it in '0'..'9' }) return Validation("Digits only")
            if (content.length !in lengths) return Validation("Use ${lengths.joinToString(" or ")} digits")
            return Validation(null)
        }
        return when (format) {
            CodeFormat.EAN_13 -> digits(12, 13).takeIf { !it.ok } ?: checkDigit(content, 13)
            CodeFormat.EAN_8 -> digits(7, 8).takeIf { !it.ok } ?: checkDigit(content, 8)
            CodeFormat.UPC_A -> digits(11, 12).takeIf { !it.ok } ?: checkDigit(content, 12)
            CodeFormat.ITF -> when {
                !content.all { it in '0'..'9' } -> Validation("Digits only")
                content.length % 2 != 0 -> Validation("Use an even number of digits")
                else -> Validation(null)
            }
            CodeFormat.CODE_39 -> if (content.all { it in CODE39_CHARS }) Validation(null) else Validation("Only A-Z, 0-9 and - . \$ / + % space")
            CodeFormat.CODE_128 -> if (content.all { it.code in 0..127 }) Validation(null) else Validation("ASCII characters only")
            CodeFormat.QR_CODE -> if (content.toByteArray(Charsets.UTF_8).size <= QR_MAX_BYTES) Validation(null) else Validation("Too long for a QR code")
            else -> Validation(null)
        }
    }

    private const val CODE39_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-. \$/+%"
    private const val QR_MAX_BYTES = 2900

    /** When a full-length EAN/UPC is given, its check digit must be right. */
    private fun checkDigit(content: String, fullLength: Int): Validation {
        if (content.length != fullLength) return Validation(null) // ZXing appends the check digit
        val body = content.dropLast(1)
        val expected = checkDigitFor(body)
        return if (content.last() - '0' == expected) Validation(null) else Validation("Wrong check digit (expected $expected)")
    }

    /** GS1 check digit for the digits before it. */
    fun checkDigitFor(body: String): Int {
        var sum = 0
        // Weights 3,1,3,1... starting from the rightmost digit of the body.
        body.reversed().forEachIndexed { i, c -> sum += (c - '0') * if (i % 2 == 0) 3 else 1 }
        return (10 - sum % 10) % 10
    }

    /**
     * Encodes [content]. [size] is the target width in pixels; 1D barcodes are rendered wide, 2D codes square.
     * Throws [IllegalArgumentException] if the content is invalid for [format].
     */
    fun encode(format: CodeFormat, content: String, size: Int = 1024): BitMatrix {
        val v = validate(format, content)
        require(v.ok) { v.error ?: "Invalid" }
        val zx = zxingFormat(format).orFail()
        val hints = mutableMapOf<EncodeHintType, Any>(EncodeHintType.CHARACTER_SET to "UTF-8")
        when (format) {
            CodeFormat.QR_CODE -> {
                hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
                hints[EncodeHintType.MARGIN] = 2
            }
            CodeFormat.DATA_MATRIX, CodeFormat.AZTEC, CodeFormat.PDF_417 -> hints[EncodeHintType.MARGIN] = 2
            else -> hints[EncodeHintType.MARGIN] = 10 // quiet zone in modules for 1D codes
        }
        val height = when {
            format.is1D -> max(size * 3 / 10, 120)
            format == CodeFormat.PDF_417 -> size / 3
            else -> size
        }
        return MultiFormatWriter().encode(content, zx, size, height, hints)
    }

    /** ARGB pixels (row-major) for [matrix]: [foreground] where set, [background] elsewhere. Colors are 0xAARRGGBB. */
    fun toPixels(matrix: BitMatrix, foreground: Int, background: Int): IntArray {
        val w = matrix.width
        val h = matrix.height
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) out[y * w + x] = if (matrix[x, y]) foreground else background
        return out
    }

    // ----------------------------------------------------------- colour contrast

    /** WCAG relative luminance of an opaque 0xAARRGGBB colour. */
    fun luminance(color: Int): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    fun contrastRatio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** Scanners need strong contrast, and most expect a dark code on a light background. */
    fun colorWarning(foreground: Int, background: Int): String? = when {
        contrastRatio(foreground, background) < MIN_CONTRAST -> "Low contrast: this code may not scan. Pick a darker colour."
        luminance(foreground) > luminance(background) -> "Light code on a dark background: some scanners cannot read this."
        else -> null
    }

    const val MIN_CONTRAST = 4.0
}
