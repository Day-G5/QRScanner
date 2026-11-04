package com.dextral.qrscanner.ui.result

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.dextral.qrscanner.AppContainer
import com.dextral.qrscanner.R
import com.dextral.qrscanner.actions.CodeActions
import com.dextral.qrscanner.scan.ParsedCode
import com.dextral.qrscanner.scan.ScanResult
import com.dextral.qrscanner.scan.UrlWarning
import com.dextral.qrscanner.scan.WifiAuth
import com.dextral.qrscanner.ui.common.ActionButton
import com.dextral.qrscanner.ui.common.SectionTitle
import com.dextral.qrscanner.ui.common.findActivity
import com.dextral.qrscanner.ui.common.icon
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Shows what a code means and the actions that fit it. [onClose] pops the screen; an interstitial may run first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(container: AppContainer, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val result by container.currentResult.collectAsState()
    val r = result
    if (r == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val closing = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    fun close() {
        if (!closing.compareAndSet(false, true)) return // ignore double taps: popping twice would empty the back stack
        val activity = context.findActivity()
        if (activity == null) onClose() else container.adsManager.onActionFinished(activity, onClose)
    }
    BackHandler { close() }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(r.parsed.type.label) },
            navigationIcon = {
                IconButton(::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            },
            actions = {
                val id = r.historyId
                if (id != null) {
                    IconButton({
                        scope.launch {
                            container.historyRepository.setFavorite(id, !r.favorite)
                            container.currentResult.value = r.copy(favorite = !r.favorite)
                        }
                    }) {
                        Icon(
                            if (r.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = stringResource(if (r.favorite) R.string.unfavourite else R.string.favourite),
                        )
                    }
                }
            },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(r.parsed.type.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(r.format.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (val p = r.parsed) {
                is ParsedCode.Url -> UrlResult(p)
                is ParsedCode.Wifi -> WifiResult(p)
                is ParsedCode.Contact -> ContactResult(p)
                is ParsedCode.Phone -> Headline(p.number)
                is ParsedCode.Sms -> {
                    Headline(p.number)
                    p.body?.let { Body(it) }
                }
                is ParsedCode.Email -> {
                    Headline(p.address)
                    p.subject?.let { Labeled(stringResource(R.string.subject), it) }
                    p.body?.let { Body(it) }
                }
                is ParsedCode.Geo -> {
                    Headline(p.title)
                    Labeled(stringResource(R.string.coordinates), "%.6f, %.6f".format(java.util.Locale.US, p.latitude, p.longitude))
                }
                is ParsedCode.CalendarEvent -> EventResult(p)
                is ParsedCode.Product -> {
                    Headline(p.code)
                    Text(
                        stringResource(if (p.isIsbn) R.string.product_isbn else R.string.product_hint),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is ParsedCode.Text -> Body(p.text)
            }

            SectionTitle(stringResource(R.string.actions))
            Actions(r)

            SectionTitle(stringResource(R.string.raw_content))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                SelectionContainer {
                    Text(
                        r.raw, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ CodeActions.copy(context, r.raw, sensitive = r.parsed is ParsedCode.Wifi) }) { Text(stringResource(R.string.copy)) }
                TextButton({ CodeActions.shareText(context, r.raw) }) { Text(stringResource(R.string.share)) }
            }
        }
    }
}

@Composable
private fun Actions(r: ScanResult) {
    val context = LocalContext.current
    when (val p = r.parsed) {
        is ParsedCode.Url -> {
            ActionButton(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.open_in_browser), { CodeActions.openUrl(context, p.url) }, primary = true)
            ActionButton(Icons.Filled.ContentCopy, stringResource(R.string.copy_link), { CodeActions.copy(context, p.url) })
            ActionButton(Icons.Filled.Share, stringResource(R.string.share), { CodeActions.shareText(context, p.url) })
        }
        is ParsedCode.Wifi -> {
            if (CodeActions.canSuggestWifi(p)) {
                ActionButton(Icons.Filled.Wifi, stringResource(R.string.connect_wifi), { CodeActions.connectWifi(context, p) }, primary = true)
            }
            if (p.password != null) {
                ActionButton(Icons.Filled.ContentCopy, stringResource(R.string.copy_password), { CodeActions.copy(context, p.password, sensitive = true) }, primary = !CodeActions.canSuggestWifi(p))
            }
            ActionButton(Icons.Filled.ContentCopy, stringResource(R.string.copy_network_name), { CodeActions.copy(context, p.ssid) })
        }
        is ParsedCode.Contact -> {
            ActionButton(Icons.Filled.Contacts, stringResource(R.string.add_contact), { CodeActions.addContact(context, p) }, primary = true)
            p.phones.firstOrNull()?.let { ActionButton(Icons.Filled.Phone, stringResource(R.string.call_number, it), { CodeActions.dial(context, it) }) }
            p.emails.firstOrNull()?.let { ActionButton(Icons.Filled.Email, stringResource(R.string.send_email), { CodeActions.email(context, it, null, null) }) }
        }
        is ParsedCode.Phone -> {
            ActionButton(Icons.Filled.Phone, stringResource(R.string.call_number, p.number), { CodeActions.dial(context, p.number) }, primary = true)
            ActionButton(Icons.Filled.Sms, stringResource(R.string.send_sms), { CodeActions.sms(context, p.number, null) })
            ActionButton(Icons.Filled.ContentCopy, stringResource(R.string.copy_number), { CodeActions.copy(context, p.number) })
        }
        is ParsedCode.Sms -> {
            ActionButton(Icons.Filled.Sms, stringResource(R.string.send_sms), { CodeActions.sms(context, p.number, p.body) }, primary = true)
            ActionButton(Icons.Filled.Phone, stringResource(R.string.call_number, p.number), { CodeActions.dial(context, p.number) })
        }
        is ParsedCode.Email -> {
            ActionButton(Icons.Filled.Email, stringResource(R.string.send_email), { CodeActions.email(context, p.address, p.subject, p.body) }, primary = true)
            ActionButton(Icons.Filled.ContentCopy, stringResource(R.string.copy_address), { CodeActions.copy(context, p.address) })
        }
        is ParsedCode.Geo -> {
            ActionButton(Icons.Filled.Place, stringResource(R.string.show_on_map), { CodeActions.showOnMap(context, p) }, primary = true)
        }
        is ParsedCode.CalendarEvent -> {
            ActionButton(Icons.Filled.Event, stringResource(R.string.add_to_calendar), { CodeActions.addEvent(context, p) }, primary = true)
        }
        is ParsedCode.Product -> {
            ActionButton(Icons.Filled.Search, stringResource(R.string.search_web), { CodeActions.searchWeb(context, p.code) }, primary = true)
            ActionButton(Icons.Filled.ContentCopy, stringResource(R.string.copy_number), { CodeActions.copy(context, p.code) })
        }
        is ParsedCode.Text -> {
            ActionButton(Icons.Filled.ContentCopy, stringResource(R.string.copy), { CodeActions.copy(context, p.text) }, primary = true)
            ActionButton(Icons.Filled.Share, stringResource(R.string.share), { CodeActions.shareText(context, p.text) })
            ActionButton(Icons.Filled.Search, stringResource(R.string.search_web), { CodeActions.searchWeb(context, p.text.take(200)) })
        }
    }
}

@Composable
private fun Headline(text: String) {
    SelectionContainer { Text(text, style = MaterialTheme.typography.headlineSmall) }
}

@Composable
private fun Body(text: String) {
    SelectionContainer { Text(text, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
private fun Labeled(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Text(value, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun UrlResult(p: ParsedCode.Url) {
    Text(stringResource(R.string.opens_site), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // The domain is the part that matters for trust, so it is shown large and on its own.
    SelectionContainer { Text(p.host, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary) }
    SelectionContainer { Text(p.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    for (w in p.warnings) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
                Text(
                    stringResource(
                        when (w) {
                            UrlWarning.NOT_HTTPS -> R.string.warn_not_https
                            UrlWarning.IP_ADDRESS -> R.string.warn_ip
                            UrlWarning.PUNYCODE -> R.string.warn_punycode
                            UrlWarning.USER_INFO -> R.string.warn_user_info
                            UrlWarning.SHORTENER -> R.string.warn_shortener
                            UrlWarning.NON_ASCII_HOST -> R.string.warn_non_ascii
                        }
                    ),
                    color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun WifiResult(p: ParsedCode.Wifi) {
    var show by remember { mutableStateOf(false) }
    Headline(p.ssid)
    Labeled(
        stringResource(R.string.security),
        stringResource(
            when (p.security) {
                WifiAuth.OPEN -> R.string.sec_open
                WifiAuth.WEP -> R.string.sec_wep
                WifiAuth.WPA2 -> R.string.sec_wpa2
                WifiAuth.WPA3 -> R.string.sec_wpa3
            }
        ) + if (p.hidden) " · " + stringResource(R.string.hidden_network) else "",
    )
    if (p.password != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.password), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer {
                    Text(if (show) p.password else "•".repeat(p.password.length.coerceIn(6, 24)), style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
                }
            }
            TextButton({ show = !show }) { Text(stringResource(if (show) R.string.hide else R.string.show)) }
        }
    }
    if (!CodeActions.canSuggestWifi(p) && p.security == WifiAuth.WEP) {
        Text(stringResource(R.string.wep_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ContactResult(p: ParsedCode.Contact) {
    Headline(p.title)
    p.organization?.let { Labeled(stringResource(R.string.organization), it + (p.jobTitle?.let { t -> " · $t" } ?: "")) }
    p.phones.forEach { Labeled(stringResource(R.string.phone), it) }
    p.emails.forEach { Labeled(stringResource(R.string.email), it) }
    p.address?.let { Labeled(stringResource(R.string.address), it) }
    p.website?.let { Labeled(stringResource(R.string.website), it) }
    p.note?.let { Labeled(stringResource(R.string.note), it) }
}

@Composable
private fun EventResult(p: ParsedCode.CalendarEvent) {
    Headline(p.title)
    val fmt = if (p.allDay) DateFormat.getDateInstance(DateFormat.MEDIUM) else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    // All-day values are stored as UTC midnight, so format them in UTC to show the intended date.
    if (p.allDay) fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
    p.startMs?.let { Labeled(stringResource(R.string.starts), fmt.format(Date(it))) }
    p.endMs?.let { Labeled(stringResource(R.string.ends), fmt.format(Date(it))) }
    p.location?.let { Labeled(stringResource(R.string.location), it) }
    p.description?.let { Body(it) }
}
