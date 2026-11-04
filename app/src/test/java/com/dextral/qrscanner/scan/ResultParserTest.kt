package com.dextral.qrscanner.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ResultParserTest {

    private inline fun <reified T : ParsedCode> parse(raw: String, format: CodeFormat = CodeFormat.QR_CODE): T {
        val p = ResultParser.parse(raw, format)
        assertTrue("expected ${T::class.simpleName} but was $p", p is T)
        return p as T
    }

    // ---- URL

    @Test fun httpsUrlShowsDomain() {
        val u = parse<ParsedCode.Url>("https://www.Example.com/path?q=1#x")
        assertEquals("example.com", u.host)
        assertTrue(u.isHttps)
        assertTrue(u.warnings.isEmpty())
        assertEquals("https://www.Example.com/path?q=1#x", u.url)
    }

    @Test fun wwwPrefixGetsHttps() {
        val u = parse<ParsedCode.Url>("www.example.org/a")
        assertEquals("https://www.example.org/a", u.url)
        assertEquals("example.org", u.host)
    }

    @Test fun httpIsFlagged() {
        val u = parse<ParsedCode.Url>("http://example.com")
        assertEquals(listOf(UrlWarning.NOT_HTTPS), u.warnings)
    }

    @Test fun ipHostIsFlagged() {
        val u = parse<ParsedCode.Url>("https://192.168.1.10:8080/login")
        assertEquals("192.168.1.10", u.host)
        assertTrue(UrlWarning.IP_ADDRESS in u.warnings)
    }

    @Test fun userInfoTrickShowsRealHost() {
        val u = parse<ParsedCode.Url>("https://paypal.com@evil.example.net/login")
        assertEquals("evil.example.net", u.host)
        assertTrue(UrlWarning.USER_INFO in u.warnings)
    }

    @Test fun punycodeAndShortenerAreFlagged() {
        assertTrue(UrlWarning.PUNYCODE in parse<ParsedCode.Url>("https://xn--pple-43d.com").warnings)
        assertTrue(UrlWarning.SHORTENER in parse<ParsedCode.Url>("https://bit.ly/abc").warnings)
    }

    @Test fun portIsNotPartOfHost() {
        assertEquals("example.com", parse<ParsedCode.Url>("https://example.com:8443/x").host)
    }

    @Test fun dangerousSchemesStayText() {
        parse<ParsedCode.Text>("javascript:alert(1)")
        parse<ParsedCode.Text>("intent://scan/#Intent;scheme=zxing;end")
        parse<ParsedCode.Text>("file:///sdcard/secret.txt")
        parse<ParsedCode.Text>("https://exa mple.com/with space")
    }

    // ---- Wi-Fi

    @Test fun wifiWpa() {
        val w = parse<ParsedCode.Wifi>("WIFI:T:WPA;S:HomeNet;P:secret123;;")
        assertEquals("HomeNet", w.ssid)
        assertEquals("secret123", w.password)
        assertEquals(WifiAuth.WPA2, w.security)
        assertFalse(w.hidden)
    }

    @Test fun wifiEscapesAndHidden() {
        val w = parse<ParsedCode.Wifi>("WIFI:S:My\\;Net\\:1;T:WPA3;P:pa\\\\ss\\;word;H:true;;")
        assertEquals("My;Net:1", w.ssid)
        assertEquals("pa\\ss;word", w.password)
        assertEquals(WifiAuth.WPA3, w.security)
        assertTrue(w.hidden)
    }

    @Test fun wifiOpenAndWep() {
        val open = parse<ParsedCode.Wifi>("WIFI:T:nopass;S:Cafe;;")
        assertEquals(WifiAuth.OPEN, open.security)
        assertNull(open.password)
        assertEquals(WifiAuth.WEP, parse<ParsedCode.Wifi>("WIFI:T:WEP;S:Old;P:12345;;").security)
    }

    @Test fun wifiWithoutSsidIsText() {
        parse<ParsedCode.Text>("WIFI:T:WPA;P:abc;;")
    }

    // ---- Contacts

    @Test fun vcard() {
        val raw = """
            BEGIN:VCARD
            VERSION:3.0
            N:Doe;Jane;;;
            FN:Jane Doe
            ORG:Acme\, Inc.
            TITLE:Engineer
            TEL;TYPE=CELL:+1 555 0100
            TEL;TYPE=WORK:+1 555 0101
            EMAIL;TYPE=INTERNET:jane@acme.test
            ADR;TYPE=WORK:;;1 Main St;Springfield;IL;62701;USA
            URL:https://acme.test
            NOTE:Met at the fair\nCall back
            END:VCARD
        """.trimIndent()
        val c = parse<ParsedCode.Contact>(raw)
        assertEquals("Jane Doe", c.name)
        assertEquals("Acme, Inc.", c.organization)
        assertEquals("Engineer", c.jobTitle)
        assertEquals(listOf("+1 555 0100", "+1 555 0101"), c.phones)
        assertEquals(listOf("jane@acme.test"), c.emails)
        assertEquals("1 Main St, Springfield, IL, 62701, USA", c.address)
        assertEquals("https://acme.test", c.website)
        assertEquals("Met at the fair\nCall back", c.note)
    }

    @Test fun vcardWithoutFnUsesStructuredNameAndFoldedLines() {
        val raw = "BEGIN:VCARD\r\nVERSION:3.0\r\nN:Smith;John;Q;Dr.;\r\nTEL:555\r\n 0199\r\nEND:VCARD"
        val c = parse<ParsedCode.Contact>(raw)
        assertEquals("Dr. John Q Smith", c.name)
        assertEquals(listOf("5550199"), c.phones)
    }

    @Test fun mecard() {
        val c = parse<ParsedCode.Contact>("MECARD:N:Doe,John;TEL:555-0100;EMAIL:john@x.test;ORG:Foo\\;Bar;;")
        assertEquals("John Doe", c.name)
        assertEquals(listOf("555-0100"), c.phones)
        assertEquals(listOf("john@x.test"), c.emails)
        assertEquals("Foo;Bar", c.organization)
    }

    // ---- Phone, SMS, email

    @Test fun phone() {
        assertEquals("+14155550123", parse<ParsedCode.Phone>("tel:+14155550123").number)
        assertEquals("+14155550123", parse<ParsedCode.Phone>("+14155550123").number)
        parse<ParsedCode.Text>("tel:not-a-number")
    }

    @Test fun smsVariants() {
        val a = parse<ParsedCode.Sms>("SMSTO:+4912345:Hello there")
        assertEquals("+4912345", a.number)
        assertEquals("Hello there", a.body)
        val b = parse<ParsedCode.Sms>("sms:+4912345?body=Hi%20you")
        assertEquals("Hi you", b.body)
        assertNull(parse<ParsedCode.Sms>("sms:+4912345").body)
    }

    @Test fun mailto() {
        val e = parse<ParsedCode.Email>("mailto:a+tag@example.com?subject=Hello%20World&body=Line1%0ALine2")
        assertEquals("a+tag@example.com", e.address)
        assertEquals("Hello World", e.subject)
        assertEquals("Line1\nLine2", e.body)
        assertEquals("me@example.com", parse<ParsedCode.Email>("me@example.com").address)
    }

    @Test fun matmsg() {
        val e = parse<ParsedCode.Email>("MATMSG:TO:a@b.test;SUB:Hi;BODY:Text here;;")
        assertEquals("a@b.test", e.address)
        assertEquals("Hi", e.subject)
        assertEquals("Text here", e.body)
    }

    // ---- Geo

    @Test fun geo() {
        val g = parse<ParsedCode.Geo>("geo:37.786971,-122.399677")
        assertEquals(37.786971, g.latitude, 1e-9)
        assertEquals(-122.399677, g.longitude, 1e-9)
        assertNull(g.label)
        assertEquals("Cafe", parse<ParsedCode.Geo>("geo:48.85,2.35?q=48.85,2.35(Cafe)").label)
        parse<ParsedCode.Text>("geo:95.0,10.0")
    }

    // ---- Calendar

    @Test fun eventUtc() {
        val raw = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            SUMMARY:Team sync
            LOCATION:Room 4
            DESCRIPTION:Weekly\, as usual
            DTSTART:20260315T140000Z
            DTEND:20260315T150000Z
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val e = parse<ParsedCode.CalendarEvent>(raw)
        assertEquals("Team sync", e.summary)
        assertEquals("Room 4", e.location)
        assertEquals("Weekly, as usual", e.description)
        assertEquals(1_773_583_200_000L, e.startMs)
        assertEquals(1_773_586_800_000L, e.endMs)
        assertFalse(e.allDay)
    }

    @Test fun eventAllDay() {
        val e = parse<ParsedCode.CalendarEvent>("BEGIN:VEVENT\nSUMMARY:Holiday\nDTSTART;VALUE=DATE:20261224\nEND:VEVENT")
        assertTrue(e.allDay)
        assertEquals(LocalDate.of(2026, 12, 24).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), e.startMs)
    }

    @Test fun eventTzid() {
        val e = parse<ParsedCode.CalendarEvent>("BEGIN:VEVENT\nSUMMARY:X\nDTSTART;TZID=UTC:20260101T120000\nEND:VEVENT")
        assertEquals(java.time.Instant.parse("2026-01-01T12:00:00Z").toEpochMilli(), e.startMs)
    }

    // ---- Products and text

    @Test fun productBarcodes() {
        val p = parse<ParsedCode.Product>("5901234123457", CodeFormat.EAN_13)
        assertEquals("5901234123457", p.code)
        assertFalse(p.isIsbn)
        assertTrue(parse<ParsedCode.Product>("9780306406157", CodeFormat.EAN_13).isIsbn)
        parse<ParsedCode.Product>("036000291452", CodeFormat.UPC_A)
    }

    @Test fun digitsInQrOrCode128AreText() {
        parse<ParsedCode.Text>("5901234123457", CodeFormat.QR_CODE)
        parse<ParsedCode.Text>("5901234123457", CodeFormat.CODE_128)
    }

    @Test fun plainTextAndEmpty() {
        val t = parse<ParsedCode.Text>("  hello world \nsecond line")
        assertEquals("hello world \nsecond line".trim(), t.text.trim())
        assertEquals("hello world", t.title)
        parse<ParsedCode.Text>("")
        parse<ParsedCode.Text>("   ")
    }

    @Test fun prefixesAreCaseInsensitive() {
        parse<ParsedCode.Url>("HTTPS://EXAMPLE.COM")
        parse<ParsedCode.Wifi>("wifi:T:WPA;S:a;P:b;;")
        parse<ParsedCode.Email>("MAILTO:a@b.com")
    }

    @Test fun garbageNeverThrows() {
        val junk = listOf("BEGIN:VCARD", "BEGIN:VEVENT", "WIFI:", "MECARD:", "geo:", "mailto:", "sms:", "tel:", "\u0000\u0001", "https://", "https://[::1")
        for (s in junk) ResultParser.parse(s)
    }

    @Test fun spoofedAuthoritiesAreRejectedOrFlagged() {
        parse<ParsedCode.Text>("https://evil.com\\@good.com")
        parse<ParsedCode.Text>("https://good.com%2F.evil.com")
        assertTrue(UrlWarning.NON_ASCII_HOST in parse<ParsedCode.Url>("https://аpple.com").warnings)
        assertTrue(UrlWarning.IP_ADDRESS in parse<ParsedCode.Url>("http://2130706433/").warnings)
        assertTrue(UrlWarning.IP_ADDRESS in parse<ParsedCode.Url>("http://0x7f.1/").warnings)
    }
}
