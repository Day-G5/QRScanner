package com.dextral.qrscanner.scan

import java.net.URLDecoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Turns the raw text of a scanned code into a [ParsedCode]. Pure Kotlin (no Android classes) so it is unit-tested on the JVM.
 * Unknown or malformed content always falls back to [ParsedCode.Text]; nothing here ever throws on user data.
 */
object ResultParser {

    fun parse(raw: String, format: CodeFormat = CodeFormat.QR_CODE): ParsedCode {
        val text = raw.trim()
        if (text.isEmpty()) return ParsedCode.Text(raw)
        return runCatching { parseOrNull(text, format) }.getOrNull() ?: ParsedCode.Text(raw)
    }

    private fun parseOrNull(text: String, format: CodeFormat): ParsedCode? {
        val upper = text.uppercase(Locale.ROOT)
        return when {
            upper.startsWith("BEGIN:VCARD") -> parseVCard(text)
            upper.startsWith("BEGIN:VCALENDAR") || upper.startsWith("BEGIN:VEVENT") -> parseEvent(text)
            upper.startsWith("WIFI:") -> parseWifi(text.substring(5))
            upper.startsWith("MECARD:") -> parseMeCard(text.substring(7))
            upper.startsWith("MATMSG:") -> parseMatMsg(text.substring(7))
            upper.startsWith("MAILTO:") -> parseMailto(text.substring(7))
            upper.startsWith("TEL:") -> parseTel(text.substring(4))
            upper.startsWith("SMSTO:") || upper.startsWith("MMSTO:") -> parseSms(text.substring(6), colonBody = true)
            upper.startsWith("SMS:") || upper.startsWith("MMS:") -> parseSms(text.substring(4), colonBody = false)
            upper.startsWith("GEO:") -> parseGeo(text)
            upper.startsWith("HTTP://") || upper.startsWith("HTTPS://") -> parseUrl(text)
            upper.startsWith("WWW.") -> parseUrl("https://$text")
            format.isProduct && text.all(Char::isDigit) -> ParsedCode.Product(text, format)
            EMAIL_REGEX.matches(text) -> ParsedCode.Email(text, null, null)
            E164_REGEX.matches(text) -> ParsedCode.Phone(text)
            else -> null
        }
    }

    // ---------------------------------------------------------------- URL

    private val URL_REGEX = Regex("^(https?)://([^\\s/?#]+)[^\\s]*$", RegexOption.IGNORE_CASE)
    private val IPV4_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
    private val NUMERIC_HOST_REGEX = Regex("^(0x[0-9a-f]+|\\d+)(\\.(0x[0-9a-f]+|\\d+))*$")
    private val BIDI_CHARS = "‎‏‪‫‬‭‮⁦⁧⁨⁩"
    private val SHORTENERS = setOf(
        "bit.ly", "t.co", "tinyurl.com", "goo.gl", "ow.ly", "is.gd", "buff.ly", "rebrand.ly", "cutt.ly",
        "shorturl.at", "tiny.cc", "rb.gy", "t.ly", "lnkd.in", "s.id",
    )

    private fun parseUrl(text: String): ParsedCode? {
        val m = URL_REGEX.matchEntire(text) ?: return null
        val isHttps = m.groupValues[1].equals("https", ignoreCase = true)
        val authority = m.groupValues[2]
        // Browsers treat "\" like "/", and %, control or bidi characters can disguise the real host: do not guess, show as text.
        if (authority.any { it == '\\' ||it == '%' || it.isISOControl() || it in BIDI_CHARS }) return null
        val at = authority.lastIndexOf('@')
        val hasUserInfo = at >= 0
        val hostPort = if (hasUserInfo) authority.substring(at + 1) else authority
        val host = if (hostPort.startsWith("[")) {
            val end = hostPort.indexOf(']')
            if (end < 0) return null
            hostPort.substring(0, end + 1)
        } else {
            hostPort.substringBefore(':')
        }.trimEnd('.').lowercase(Locale.ROOT)
        if (host.isEmpty() || !host.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' || it == '[' || it == ']' || it == ':' }) return null

        val warnings = buildList {
            if (!isHttps) add(UrlWarning.NOT_HTTPS)
            if (IPV4_REGEX.matches(host) || NUMERIC_HOST_REGEX.matches(host) || host.startsWith("[")) add(UrlWarning.IP_ADDRESS)
            if (host.any { it.code > 127 }) add(UrlWarning.NON_ASCII_HOST)
            if (host.split('.').any { it.startsWith("xn--") }) add(UrlWarning.PUNYCODE)
            if (hasUserInfo) add(UrlWarning.USER_INFO)
            if (host.removePrefix("www.") in SHORTENERS) add(UrlWarning.SHORTENER)
        }
        return ParsedCode.Url(url = text, host = host.removePrefix("www."), isHttps = isHttps, warnings = warnings)
    }

    // ---------------------------------------------------------------- Wi-Fi

    private fun parseWifi(body: String): ParsedCode? {
        val fields = parseKeyed(body)
        val ssid = fields["S"]?.let(::stripQuotes)?.takeIf { it.isNotEmpty() } ?: return null
        val password = fields["P"]?.let(::stripQuotes)?.takeIf { it.isNotEmpty() }
        val auth = when (fields["T"]?.uppercase(Locale.ROOT)) {
            "WPA3", "SAE" -> WifiAuth.WPA3
            "WEP" -> WifiAuth.WEP
            "NOPASS", "NONE" -> WifiAuth.OPEN
            "WPA", "WPA2", "WPA/WPA2", "WPA2-EAP", "WPA-EAP" -> WifiAuth.WPA2
            else -> if (password == null) WifiAuth.OPEN else WifiAuth.WPA2
        }
        val hidden = fields["H"].equals("true", ignoreCase = true)
        return ParsedCode.Wifi(ssid, if (auth == WifiAuth.OPEN) null else password, auth, hidden)
    }

    private fun stripQuotes(s: String) = if (s.length >= 2 && s.startsWith('"') && s.endsWith('"')) s.substring(1, s.length - 1) else s

    // ---------------------------------------------------------------- Contacts

    private fun parseMeCard(body: String): ParsedCode? {
        val tokens = splitUnescaped(body, ';').filter { it.isNotEmpty() }
        val phones = mutableListOf<String>()
        val emails = mutableListOf<String>()
        var name: String? = null
        var org: String? = null
        var address: String? = null
        var url: String? = null
        var note: String? = null
        for (t in tokens) {
            val i = indexOfUnescaped(t, ':')
            if (i < 0) continue
            val key = t.substring(0, i).uppercase(Locale.ROOT)
            val value = unescape(t.substring(i + 1)).trim()
            if (value.isEmpty()) continue
            when (key) {
                "N" -> name = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.reversed().joinToString(" ")
                "TEL", "TEL-AV" -> phones += value
                "EMAIL" -> emails += value
                "ORG" -> org = value
                "ADR" -> address = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                "URL" -> url = value
                "NOTE" -> note = value
            }
        }
        if (name == null && phones.isEmpty() && emails.isEmpty() && org == null) return null
        return ParsedCode.Contact(name, phones, emails, org, null, address, url, note)
    }

    private fun parseVCard(text: String): ParsedCode? {
        var name: String? = null
        var structuredName: String? = null
        val phones = mutableListOf<String>()
        val emails = mutableListOf<String>()
        var org: String? = null
        var title: String? = null
        var address: String? = null
        var url: String? = null
        var note: String? = null
        for (line in unfold(text)) {
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val prop = line.substring(0, colon).substringBefore(';').substringAfterLast('.').uppercase(Locale.ROOT)
            val value = line.substring(colon + 1)
            when (prop) {
                "FN" -> name = unescapeVCard(value).trim().ifEmpty { null }
                "N" -> {
                    val p = splitUnescaped(value, ';').map { unescapeVCard(it).trim() }
                    // Family;Given;Additional;Prefix;Suffix
                    structuredName = listOf(p.getOrNull(3), p.getOrNull(1), p.getOrNull(2), p.getOrNull(0), p.getOrNull(4))
                        .filterNot { it.isNullOrEmpty() }.joinToString(" ").ifEmpty { null }
                }
                "TEL" -> unescapeVCard(value).trim().takeIf { it.isNotEmpty() }?.let(phones::add)
                "EMAIL" -> unescapeVCard(value).trim().takeIf { it.isNotEmpty() }?.let(emails::add)
                "ORG" -> org = splitUnescaped(value, ';').map { unescapeVCard(it).trim() }.filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { null }
                "TITLE" -> title = unescapeVCard(value).trim().ifEmpty { null }
                "ADR" -> if (address == null) {
                    // PO box;extended;street;city;region;postal code;country
                    address = splitUnescaped(value, ';').map { unescapeVCard(it).trim() }.filter { it.isNotEmpty() }
                        .joinToString(", ").ifEmpty { null }
                }
                "URL" -> if (url == null) url = unescapeVCard(value).trim().ifEmpty { null }
                "NOTE" -> note = unescapeVCard(value).trim().ifEmpty { null }
            }
        }
        val displayName = name ?: structuredName
        if (displayName == null && phones.isEmpty() && emails.isEmpty() && org == null) return null
        return ParsedCode.Contact(displayName, phones, emails, org, title, address, url, note)
    }

    // ---------------------------------------------------------------- Phone / SMS / Email

    private val PHONE_REGEX = Regex("^\\+?[0-9][0-9 ()./-]{2,30}$")
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+'-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$")
    private val E164_REGEX = Regex("^\\+\\d{7,15}$")

    private fun parseTel(rest: String): ParsedCode? {
        val number = decode(rest.substringBefore(';')).trim()
        return if (PHONE_REGEX.matches(number)) ParsedCode.Phone(number) else null
    }

    private fun parseSms(rest: String, colonBody: Boolean): ParsedCode? {
        val number: String
        var body: String? = null
        val q = rest.indexOf('?')
        if (q >= 0) {
            number = decode(rest.substring(0, q))
            body = queryParams(rest.substring(q + 1))["body"]
        } else if (colonBody && rest.contains(':')) {
            number = decode(rest.substringBefore(':'))
            body = rest.substringAfter(':')
        } else {
            number = decode(rest)
        }
        val n = number.trim()
        return if (PHONE_REGEX.matches(n)) ParsedCode.Sms(n, body?.ifEmpty { null }) else null
    }

    private fun parseMailto(rest: String): ParsedCode? {
        val q = rest.indexOf('?')
        val address = decode(if (q >= 0) rest.substring(0, q) else rest).trim()
        if (!address.contains('@')) return null
        val params = if (q >= 0) queryParams(rest.substring(q + 1)) else emptyMap()
        return ParsedCode.Email(address, params["subject"], params["body"])
    }

    private fun parseMatMsg(body: String): ParsedCode? {
        val f = parseKeyed(body)
        val to = f["TO"]?.trim()?.takeIf { it.contains('@') } ?: return null
        return ParsedCode.Email(to, f["SUB"], f["BODY"])
    }

    // ---------------------------------------------------------------- Geo

    private val GEO_REGEX = Regex("^geo:(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)(?:,[^;?]*)?(?:;[^?]*)?(?:\\?(.*))?$", RegexOption.IGNORE_CASE)
    private val GEO_LABEL_REGEX = Regex("\\(([^)]+)\\)")

    private fun parseGeo(text: String): ParsedCode? {
        val m = GEO_REGEX.matchEntire(text) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lon = m.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        val q = m.groupValues[3].takeIf { it.isNotEmpty() }?.let { queryParams(it)["q"] }
        val label = q?.let { GEO_LABEL_REGEX.find(it)?.groupValues?.get(1) ?: it.takeIf { s -> !s.first().isDigit() && s.first() != '-' } }
        return ParsedCode.Geo(lat, lon, label?.ifBlank { null })
    }

    // ---------------------------------------------------------------- Calendar

    private fun parseEvent(text: String): ParsedCode? {
        var inEvent = false
        var summary: String? = null
        var location: String? = null
        var description: String? = null
        var start: Pair<Long, Boolean>? = null
        var end: Pair<Long, Boolean>? = null
        var sawEvent = false
        for (line in unfold(text)) {
            val upper = line.uppercase(Locale.ROOT)
            if (upper == "BEGIN:VEVENT") { inEvent = true; sawEvent = true; continue }
            if (upper == "END:VEVENT") { inEvent = false; continue }
            if (!inEvent) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val nameWithParams = line.substring(0, colon)
            val prop = nameWithParams.substringBefore(';').uppercase(Locale.ROOT)
            val value = line.substring(colon + 1)
            when (prop) {
                "SUMMARY" -> summary = unescapeVCard(value).trim().ifEmpty { null }
                "LOCATION" -> location = unescapeVCard(value).trim().ifEmpty { null }
                "DESCRIPTION" -> description = unescapeVCard(value).trim().ifEmpty { null }
                "DTSTART" -> start = parseIcalDate(nameWithParams, value)
                "DTEND" -> end = parseIcalDate(nameWithParams, value)
            }
        }
        if (!sawEvent || (summary == null && start == null)) return null
        return ParsedCode.CalendarEvent(summary, location, description, start?.first, end?.first, start?.second ?: false)
    }

    private val ICAL_DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val ICAL_DATE = DateTimeFormatter.ofPattern("yyyyMMdd")

    /** Returns epoch millis and whether it is an all-day (date-only) value. All-day values use UTC midnight. */
    internal fun parseIcalDate(nameWithParams: String, value: String): Pair<Long, Boolean>? {
        val v = value.trim()
        return try {
            if (v.length == 8) {
                LocalDate.parse(v, ICAL_DATE).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() to true
            } else {
                val utc = v.endsWith("Z", ignoreCase = true)
                val local = LocalDateTime.parse(v.removeSuffix("Z").removeSuffix("z"), ICAL_DATE_TIME)
                val tzid = nameWithParams.split(';').drop(1).firstOrNull { it.startsWith("TZID=", ignoreCase = true) }?.substringAfter('=')
                val zone = when {
                    utc -> ZoneOffset.UTC
                    tzid != null -> runCatching { ZoneId.of(tzid) }.getOrDefault(ZoneId.systemDefault())
                    else -> ZoneId.systemDefault()
                }
                local.atZone(zone).toInstant().toEpochMilli() to false
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------- helpers

    /** "K:V;K:V;;" with backslash escapes -> map with upper-cased keys (first occurrence wins). */
    private fun parseKeyed(body: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (token in splitUnescaped(body, ';')) {
            if (token.isEmpty()) continue
            val i = indexOfUnescaped(token, ':')
            if (i <= 0) continue
            out.getOrPut(token.substring(0, i).uppercase(Locale.ROOT)) { unescape(token.substring(i + 1)) }
        }
        return out
    }

    private fun splitUnescaped(s: String, sep: Char): List<String> {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                cur.append(c).append(s[i + 1])
                i += 2
                continue
            }
            if (c == sep) {
                parts += cur.toString()
                cur.setLength(0)
            } else {
                cur.append(c)
            }
            i++
        }
        parts += cur.toString()
        return parts
    }

    private fun indexOfUnescaped(s: String, ch: Char): Int {
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\') { i += 2; continue }
            if (s[i] == ch) return i
            i++
        }
        return -1
    }

    private fun unescape(s: String): String {
        if (!s.contains('\\')) return s
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) { sb.append(s[i + 1]); i += 2 } else { sb.append(s[i]); i++ }
        }
        return sb.toString()
    }

    private fun unescapeVCard(s: String): String {
        if (!s.contains('\\')) return s
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                val n = s[i + 1]
                sb.append(if (n == 'n' || n == 'N') '\n' else n)
                i += 2
            } else {
                sb.append(s[i]); i++
            }
        }
        return sb.toString()
    }

    private fun unfold(text: String): List<String> =
        text.replace("\r\n", "\n").replace('\r', '\n').replace(Regex("\n[ \t]"), "").split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    /** Percent-decoding that keeps '+' literal (RFC 6068 for mailto/sms/tel). */
    private fun decode(s: String): String = try {
        URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        s
    }

    private fun queryParams(query: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val i = pair.indexOf('=')
            val k = decode(if (i < 0) pair else pair.substring(0, i)).lowercase(Locale.ROOT)
            val v = if (i < 0) "" else decode(pair.substring(i + 1))
            out.getOrPut(k) { v }
        }
        return out
    }
}
