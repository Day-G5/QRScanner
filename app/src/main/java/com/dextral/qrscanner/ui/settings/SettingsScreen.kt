package com.dextral.qrscanner.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dextral.qrscanner.AppContainer
import com.dextral.qrscanner.BuildConfig
import com.dextral.qrscanner.R
import com.dextral.qrscanner.settings.ThemeMode
import com.dextral.qrscanner.ui.common.SectionTitle
import com.dextral.qrscanner.ui.common.findActivity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(container: AppContainer) {
    val context = LocalContext.current
    val settings by container.settings.settings.collectAsState()
    val adsRemoved by container.billingManager.adsRemoved.collectAsState()
    val price by container.billingManager.price.collectAsState()
    val privacyOptions by container.adsManager.privacyOptionsRequired.collectAsState()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.settings)) })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.scanning))
            ToggleRow(stringResource(R.string.beep), null, settings.beep) { v -> container.settings.update { it.copy(beep = v) } }
            ToggleRow(stringResource(R.string.vibrate), null, settings.vibrate) { v -> container.settings.update { it.copy(vibrate = v) } }
            ToggleRow(stringResource(R.string.auto_open), stringResource(R.string.auto_open_desc), settings.autoOpenUrls) { v ->
                container.settings.update { it.copy(autoOpenUrls = v) }
            }
            ToggleRow(stringResource(R.string.save_scans), stringResource(R.string.save_scans_desc), settings.saveScans) { v ->
                container.settings.update { it.copy(saveScans = v) }
            }

            SectionTitle(stringResource(R.string.theme))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in ThemeMode.entries) {
                    FilterChip(
                        selected = settings.theme == m, onClick = { container.settings.update { it.copy(theme = m) } },
                        label = { Text(stringResource(when (m) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark })) },
                    )
                }
            }

            SectionTitle(stringResource(R.string.ads))
            if (adsRemoved) {
                Text(stringResource(R.string.ads_removed), color = MaterialTheme.colorScheme.primary)
            } else {
                Button(
                    onClick = { context.findActivity()?.let(container.billingManager::purchase) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(price?.let { stringResource(R.string.remove_ads_price, it) } ?: stringResource(R.string.remove_ads)) }
            }
            OutlinedButton({ container.billingManager.start() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.restore_purchase)) }
            if (privacyOptions) {
                OutlinedButton({ context.findActivity()?.let(container.adsManager::showPrivacyOptions) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.privacy_choices))
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.about))
            TextButton({
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_POLICY_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text(stringResource(R.string.privacy_policy)) }
            Text(
                stringResource(R.string.version_fmt, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun ToggleRow(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}
