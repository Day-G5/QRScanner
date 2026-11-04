package com.dextral.qrscanner.generate

import com.dextral.qrscanner.scan.CodeFormat
import com.dextral.qrscanner.scan.ParsedCode
import com.dextral.qrscanner.scan.ResultParser
import com.dextral.qrscanner.scan.WifiAuth
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CodeGeneratorTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    /** Renders [m] to pixels and decodes it again with ZXing's reader. */
    private fun decode(m: BitMatrix, fg: Int = black, bg: Int = white): String {
        val px = CodeGenerator.toPixels(m, fg, bg)
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(m.width, m.height, px)))
        return MultiFormatReader().decode(bitmap).text
    }

    private fun roundTrip(format: CodeFormat, content: String, expected: String = content) {
        val m = CodeGenerator.encode(format, content, 600)
        assertEquals("$format", expected, decode(m))
    }

    @Test fun qrRoundTripsText() = roundTrip(CodeFormat.QR_CODE, "Hello, world")

    @Test fun qrRoundTripsUnicode() = roundTrip(CodeFormat.QR_CODE, "Grüße 你好 ✓")

    @Test fun qrIsSquare() {
        val m = CodeGenerator.encode(CodeFormat.QR_CODE, "x", 512)
        assertEquals(m.width, m.height)
        assertTrue(m.width >= 512)
    }

    @Test fun oneDimensionalFormatsRoundTrip() {
        roundTrip(CodeFormat.CODE_128, "ABC-123 xyz")
        roundTrip(CodeFormat.CODE_39, "HELLO 123")
        roundTrip(CodeFormat.EAN_13, "5901234123457")
        roundTrip(CodeFormat.EAN_8, "96385074")
        roundTrip(CodeFormat.UPC_A, "036000291452")
        roundTrip(CodeFormat.ITF, "12345670")
    }

    @Test fun checkDigitIsAddedWhenOmitted() {
        roundTrip(CodeFormat.EAN_13, "590123412345", expected = "5901234123457")
        roundTrip(CodeFormat.EAN_8, "9638507", expected = "96385074")
        roundTrip(CodeFormat.UPC_A, "03600029145", expected = "036000291452")
    }

    @Test fun twoDimensionalFormatsRoundTrip() {
        roundTrip(CodeFormat.DATA_MATRIX, "DM-12345")
        roundTrip(CodeFormat.AZTEC, "Aztec payload 42")
        roundTrip(CodeFormat.PDF_417, "PDF417 payload")
    }

    @Test fun validationRejectsBadInput() {
        assertFalse(CodeGenerator.validate(CodeFormat.EAN_13, "123").ok)
        assertFalse(CodeGenerator.validate(CodeFormat.EAN_13, "59012341234ab").ok)
        assertFalse("wrong check digit", CodeGenerator.validate(CodeFormat.EAN_13, "5901234123450").ok)
        assertTrue(CodeGenerator.validate(CodeFormat.EAN_13, "5901234123457").ok)
        assertFalse(CodeGenerator.validate(CodeFormat.ITF, "123").ok)
        assertFalse(CodeGenerator.validate(CodeFormat.CODE_39, "lowercase").ok)
        assertFalse(CodeGenerator.validate(CodeFormat.CODE_128, "café 你").ok)
        assertFalse(CodeGenerator.validate(CodeFormat.QR_CODE, "").ok)
        assertFalse(CodeGenerator.validate(CodeFormat.QR_CODE, "a".repeat(3000)).ok)
        assertFalse(CodeGenerator.validate(CodeFormat.UNKNOWN, "x").ok)
    }

    @Test fun encodeThrowsOnInvalidContent() {
        try {
            CodeGenerator.encode(CodeFormat.EAN_8, "12")
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun checkDigitMath() {
        assertEquals(7, CodeGenerator.checkDigitFor("590123412345"))
        assertEquals(4, CodeGenerator.checkDigitFor("9638507"))
        assertEquals(2, CodeGenerator.checkDigitFor("03600029145"))
    }

    @Test fun everyCreatableFormatHasAWriter() {
        for (f in CodeGenerator.creatable) assertNotNull("$f", CodeGenerator.zxingFormat(f))
    }

    // ---- Payload builders: the scanner's parser must understand what the generator writes.

    @Test fun wifiPayloadRoundTripsThroughParser() {
        val raw = Payloads.wifi("My;Net:1", "p\\a;ss,\"w", WifiType.WPA, hidden = true)
        val w = ResultParser.parse(raw) as ParsedCode.Wifi
        assertEquals("My;Net:1", w.ssid)
        assertEquals("p\\a;ss,\"w", w.password)
        assertEquals(WifiAuth.WPA2, w.security)
        assertTrue(w.hidden)
    }

    @Test fun openWifiPayloadHasNoPassword() {
        val raw = Payloads.wifi("Cafe", "ignored", WifiType.NONE, hidden = false)
        assertEquals("WIFI:T:nopass;S:Cafe;;", raw)
        assertEquals(WifiAuth.OPEN, (ResultParser.parse(raw) as ParsedCode.Wifi).security)
    }

    @Test fun contactPayloadRoundTripsThroughParser() {
        val raw = Payloads.contact("Jane Q. Doe", "+1 555 0100", "jane@x.test", "Acme, Inc.", "https://x.test")
        val c = ResultParser.parse(raw) as ParsedCode.Contact
        assertEquals("Jane Q. Doe", c.name)
        assertEquals(listOf("+1 555 0100"), c.phones)
        assertEquals(listOf("jane@x.test"), c.emails)
        assertEquals("Acme, Inc.", c.organization)
        assertEquals("https://x.test", c.website)
    }

    @Test fun emailAndPhonePayloads() {
        val e = ResultParser.parse(Payloads.email("a@b.test", "Hi there & more", "Line1\nLine2")) as ParsedCode.Email
        assertEquals("a@b.test", e.address)
        assertEquals("Hi there & more", e.subject)
        assertEquals("Line1\nLine2", e.body)
        assertEquals("tel:+1555 0100".replace(" ", ""), Payloads.phone("+1 555 0100"))
        assertEquals("+15550100", (ResultParser.parse(Payloads.phone("+1 555 0100")) as ParsedCode.Phone).number)
    }

    @Test fun urlPayloadAddsScheme() {
        assertEquals("https://example.com", Payloads.url(" example.com "))
        assertEquals("http://example.com", Payloads.url("http://example.com"))
        assertEquals("ftp://example.com", Payloads.url("ftp://example.com"))
    }

    // ---- Colours

    @Test fun contrastRatios() {
        assertEquals(21.0, CodeGenerator.contrastRatio(black, white), 0.01)
        assertEquals(1.0, CodeGenerator.contrastRatio(white, white), 0.001)
    }

    @Test fun colourWarnings() {
        assertNull(CodeGenerator.colorWarning(black, white))
        assertNull(CodeGenerator.colorWarning(0xFF0B2A6F.toInt(), 0xFFFFF8E1.toInt()))
        assertNotNull("low contrast", CodeGenerator.colorWarning(0xFFAAAAAA.toInt(), white))
        assertNotNull("inverted", CodeGenerator.colorWarning(white, black))
    }

    @Test fun colouredCodeStillDecodes() {
        val m = CodeGenerator.encode(CodeFormat.QR_CODE, "https://example.com/colour", 600)
        assertEquals("https://example.com/colour", decode(m, fg = 0xFF0B2A6F.toInt(), bg = 0xFFFFF8E1.toInt()))
    }
}
