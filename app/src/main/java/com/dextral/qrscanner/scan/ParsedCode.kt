package com.dextral.qrscanner.scan

/** What a scanned code means. Produced by [ResultParser]; the UI picks actions from the subtype. */
sealed interface ParsedCode {
    val type: CodeType

    /** Short human title for lists (history, headers). */
    val title: String

    data class Url(
        /** Full URL to open; always http(s). */
        val url: String,
        /** Host without a leading "www.", lower-case. This is what the UI shows prominently. */
        val host: String,
        val isHttps: Boolean,
        val warnings: List<UrlWarning>,
    ) : ParsedCode {
        override val type get() = CodeType.URL
        override val title get() = host
    }

    data class Wifi(
        val ssid: String,
        val password: String?,
        val security: WifiAuth,
        val hidden: Boolean,
    ) : ParsedCode {
        override val type get() = CodeType.WIFI
        override val title get() = ssid
    }

    data class Contact(
        val name: String?,
        val phones: List<String>,
        val emails: List<String>,
        val organization: String?,
        val jobTitle: String?,
        val address: String?,
        val website: String?,
        val note: String?,
    ) : ParsedCode {
        override val type get() = CodeType.CONTACT
        override val title get() = name ?: organization ?: phones.firstOrNull() ?: emails.firstOrNull() ?: "Contact"
    }

    data class Phone(val number: String) : ParsedCode {
        override val type get() = CodeType.PHONE
        override val title get() = number
    }

    data class Sms(val number: String, val body: String?) : ParsedCode {
        override val type get() = CodeType.SMS
        override val title get() = number
    }

    data class Email(val address: String, val subject: String?, val body: String?) : ParsedCode {
        override val type get() = CodeType.EMAIL
        override val title get() = address
    }

    data class Geo(val latitude: Double, val longitude: Double, val label: String?) : ParsedCode {
        override val type get() = CodeType.GEO
        override val title get() = label ?: "%.5f, %.5f".format(java.util.Locale.US, latitude, longitude)
    }

    data class CalendarEvent(
        val summary: String?,
        val location: String?,
        val description: String?,
        val startMs: Long?,
        val endMs: Long?,
        val allDay: Boolean,
    ) : ParsedCode {
        override val type get() = CodeType.EVENT
        override val title get() = summary ?: "Event"
    }

    /** EAN/UPC retail barcode. */
    data class Product(val code: String, val format: CodeFormat) : ParsedCode {
        override val type get() = CodeType.PRODUCT
        override val title get() = code

        /** ISBN barcodes are EAN-13 starting with 978/979. */
        val isIsbn: Boolean get() = format == CodeFormat.EAN_13 && (code.startsWith("978") || code.startsWith("979"))
    }

    data class Text(val text: String) : ParsedCode {
        override val type get() = CodeType.TEXT
        override val title get() = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(80) ?: ""
    }
}

enum class CodeType(val label: String) {
    URL("Website"),
    WIFI("Wi-Fi"),
    CONTACT("Contact"),
    PHONE("Phone"),
    SMS("SMS"),
    EMAIL("Email"),
    GEO("Location"),
    EVENT("Event"),
    PRODUCT("Product"),
    TEXT("Text");

    companion object {
        fun fromName(name: String?): CodeType = entries.firstOrNull { it.name == name } ?: TEXT
    }
}

enum class WifiAuth { OPEN, WEP, WPA2, WPA3 }

enum class UrlWarning {
    /** Plain http: traffic can be read or altered. */
    NOT_HTTPS,

    /** Host is a raw IP address. */
    IP_ADDRESS,

    /** Host uses punycode (xn--), which can disguise look-alike domains. */
    PUNYCODE,

    /** URL contains user@ before the host, a common spoofing trick. */
    USER_INFO,

    /** Host contains non-ASCII letters, which can imitate another site (homograph). */
    NON_ASCII_HOST,

    /** Known link shortener: the real destination is hidden. */
    SHORTENER,
}
