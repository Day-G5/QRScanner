package com.dextral.qrscanner.actions

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.PersistableBundle
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Toast
import com.dextral.qrscanner.R
import com.dextral.qrscanner.scan.ParsedCode
import com.dextral.qrscanner.scan.WifiAuth
import java.net.URLEncoder

/** Everything the result screen can do with a code. All use plain intents or the clipboard: no extra permissions. */
object CodeActions {

    private fun Context.toast(resId: Int) = Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()

    private fun Context.start(intent: Intent, chooserTitle: Int? = null): Boolean = try {
        val i = if (chooserTitle != null) Intent.createChooser(intent, getString(chooserTitle)) else intent
        if (this !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        true
    } catch (_: ActivityNotFoundException) {
        toast(R.string.no_app_for_action)
        false
    } catch (_: SecurityException) {
        toast(R.string.no_app_for_action)
        false
    }

    fun copy(context: Context, text: String, sensitive: Boolean = false) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("code", text)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply {
                if (Build.VERSION.SDK_INT >= 33) putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                else putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        cm.setPrimaryClip(clip)
        // Android 13+ shows its own "copied" confirmation.
        if (Build.VERSION.SDK_INT < 33) context.toast(R.string.copied)
    }

    fun shareText(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.start(send, R.string.share)
    }

    /** Only http(s) URLs are ever opened. */
    fun openUrl(context: Context, url: String) {
        val uri = try { Uri.parse(url) } catch (_: Exception) { return }
        if ((uri.scheme != "http" && uri.scheme != "https") || uri.host.isNullOrEmpty()) return
        context.start(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
    }

    fun dial(context: Context, number: String) {
        context.start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
    }

    fun sms(context: Context, number: String, body: String?) {
        val i = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
        if (!body.isNullOrEmpty()) i.putExtra("sms_body", body)
        context.start(i)
    }

    fun email(context: Context, to: String, subject: String?, body: String?) {
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
        if (!subject.isNullOrEmpty()) i.putExtra(Intent.EXTRA_SUBJECT, subject)
        if (!body.isNullOrEmpty()) i.putExtra(Intent.EXTRA_TEXT, body)
        context.start(i)
    }

    fun showOnMap(context: Context, geo: ParsedCode.Geo) {
        val label = geo.label?.let { "(" + Uri.encode(it) + ")" }.orEmpty()
        val uri = Uri.parse("geo:0,0?q=${geo.latitude},${geo.longitude}$label")
        context.start(Intent(Intent.ACTION_VIEW, uri))
    }

    fun addContact(context: Context, c: ParsedCode.Contact) {
        val i = Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
        c.name?.let { i.putExtra(ContactsContract.Intents.Insert.NAME, it) }
        c.organization?.let { i.putExtra(ContactsContract.Intents.Insert.COMPANY, it) }
        c.jobTitle?.let { i.putExtra(ContactsContract.Intents.Insert.JOB_TITLE, it) }
        c.phones.getOrNull(0)?.let { i.putExtra(ContactsContract.Intents.Insert.PHONE, it) }
        c.phones.getOrNull(1)?.let { i.putExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE, it) }
        c.emails.getOrNull(0)?.let { i.putExtra(ContactsContract.Intents.Insert.EMAIL, it) }
        c.emails.getOrNull(1)?.let { i.putExtra(ContactsContract.Intents.Insert.SECONDARY_EMAIL, it) }
        c.address?.let { i.putExtra(ContactsContract.Intents.Insert.POSTAL, it) }
        val notes = listOfNotNull(c.website, c.note).joinToString("\n")
        if (notes.isNotEmpty()) i.putExtra(ContactsContract.Intents.Insert.NOTES, notes)
        context.start(i)
    }

    fun addEvent(context: Context, e: ParsedCode.CalendarEvent) {
        val i = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        e.summary?.let { i.putExtra(CalendarContract.Events.TITLE, it) }
        e.location?.let { i.putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
        e.description?.let { i.putExtra(CalendarContract.Events.DESCRIPTION, it) }
        e.startMs?.let { i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it) }
        e.endMs?.let { i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it) }
        if (e.allDay) i.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        context.start(i)
    }

    /** Web search for a retail barcode or any other text. Opens the browser; nothing is sent from the app itself. */
    fun searchWeb(context: Context, query: String) {
        val q = URLEncoder.encode(query, "UTF-8")
        context.start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q")))
    }

    /** Whether [connectWifi] can add the network directly (open/WPA2/WPA3 on Android 10+). Otherwise copy the password. */
    fun canSuggestWifi(wifi: ParsedCode.Wifi): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && wifi.security != WifiAuth.WEP &&
            (wifi.security == WifiAuth.OPEN || isValidPassphrase(wifi.password))

    /** WPA passphrases are 8-63 printable ASCII characters; the framework throws for anything else. */
    internal fun isValidPassphrase(p: String?): Boolean = p != null && p.length in 8..63 && p.all { it.code in 32..126 }

    private fun suggestion(wifi: ParsedCode.Wifi): WifiNetworkSuggestion {
        val b = WifiNetworkSuggestion.Builder().setSsid(wifi.ssid).setIsHiddenSsid(wifi.hidden)
        when (wifi.security) {
            WifiAuth.WPA2 -> b.setWpa2Passphrase(wifi.password.orEmpty())
            WifiAuth.WPA3 -> b.setWpa3Passphrase(wifi.password.orEmpty())
            else -> Unit
        }
        return b.build()
    }

    /**
     * Android 11+: asks the system to save the network (the user confirms in a system dialog).
     * Android 10: adds a network suggestion (the user approves it from a notification).
     */
    fun connectWifi(context: Context, wifi: ParsedCode.Wifi) {
        if (!canSuggestWifi(wifi)) return
        val s = try { suggestion(wifi) } catch (_: IllegalArgumentException) {
            context.toast(R.string.wifi_failed)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val i = Intent(Settings.ACTION_WIFI_ADD_NETWORKS)
                .putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(s))
            context.start(i)
        } else {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            // Replace any earlier suggestion for the same network, then add it.
            wm.removeNetworkSuggestions(listOf(s))
            val status = try { wm.addNetworkSuggestions(listOf(s)) } catch (_: Exception) { -1 }
            context.toast(if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) R.string.wifi_suggested else R.string.wifi_failed)
        }
    }
}
