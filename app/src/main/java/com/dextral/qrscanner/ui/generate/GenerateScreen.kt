package com.dextral.qrscanner.ui.generate

import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dextral.qrscanner.AppContainer
import com.dextral.qrscanner.R
import com.dextral.qrscanner.data.HistoryEntity
import com.dextral.qrscanner.generate.CodeGenerator
import com.dextral.qrscanner.generate.ImageExport
import com.dextral.qrscanner.generate.Payloads
import com.dextral.qrscanner.generate.WifiType
import com.dextral.qrscanner.scan.CodeFormat
import com.dextral.qrscanner.scan.CodeType
import com.dextral.qrscanner.scan.ResultParser
import com.dextral.qrscanner.ui.common.ActionButton
import com.dextral.qrscanner.ui.common.AdSlot
import com.dextral.qrscanner.ui.common.SectionTitle
import com.dextral.qrscanner.ui.common.findActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Kind(val label: Int) {
    TEXT(R.string.gen_text), URL(R.string.gen_url), WIFI(R.string.gen_wifi), CONTACT(R.string.gen_contact),
    EMAIL(R.string.gen_email), PHONE(R.string.gen_phone), BARCODE(R.string.gen_barcode),
}

private class Swatch(val name: String, val argb: Int)

private val FOREGROUNDS = listOf(
    Swatch("Black", 0xFF000000.toInt()), Swatch("Navy", 0xFF0B2A6F.toInt()), Swatch("Green", 0xFF0B6B3A.toInt()),
    Swatch("Crimson", 0xFF9B1C31.toInt()), Swatch("Purple", 0xFF4B2A8A.toInt()),
)
private val BACKGROUNDS = listOf(
    Swatch("White", 0xFFFFFFFF.toInt()), Swatch("Cream", 0xFFFFF8E1.toInt()), Swatch("Light blue", 0xFFE3F2FD.toInt()),
    Swatch("Light grey", 0xFFEEEEEE.toInt()),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenerateScreen(container: AppContainer, showAds: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var kind by rememberSaveable { mutableStateOf(Kind.TEXT) }
    var text by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var ssid by rememberSaveable { mutableStateOf("") }
    var wifiPass by rememberSaveable { mutableStateOf("") }
    var wifiType by rememberSaveable { mutableStateOf(WifiType.WPA) }
    var wifiHidden by rememberSaveable { mutableStateOf(false) }
    var cName by rememberSaveable { mutableStateOf("") }
    var cPhone by rememberSaveable { mutableStateOf("") }
    var cEmail by rememberSaveable { mutableStateOf("") }
    var cOrg by rememberSaveable { mutableStateOf("") }
    var eTo by rememberSaveable { mutableStateOf("") }
    var eSubject by rememberSaveable { mutableStateOf("") }
    var eBody by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var barcodeFormat by rememberSaveable { mutableStateOf(CodeFormat.CODE_128) }
    var barcodeText by rememberSaveable { mutableStateOf("") }
    var fgIndex by rememberSaveable { mutableStateOf(0) }
    var bgIndex by rememberSaveable { mutableStateOf(0) }

    val format = if (kind == Kind.BARCODE) barcodeFormat else CodeFormat.QR_CODE
    val payload: String = when (kind) {
        Kind.TEXT -> text
        Kind.URL -> if (url.isBlank()) "" else Payloads.url(url)
        Kind.WIFI -> if (ssid.isBlank()) "" else Payloads.wifi(ssid, wifiPass, wifiType, wifiHidden)
        Kind.CONTACT -> if (cName.isBlank() && cPhone.isBlank() && cEmail.isBlank()) "" else Payloads.contact(cName, cPhone, cEmail, cOrg)
        Kind.EMAIL -> if (eTo.isBlank()) "" else Payloads.email(eTo, eSubject, eBody)
        Kind.PHONE -> if (phone.isBlank()) "" else Payloads.phone(phone)
        Kind.BARCODE -> barcodeText
    }
    val fg = FOREGROUNDS[fgIndex].argb
    val bg = BACKGROUNDS[bgIndex].argb
    val validation = if (payload.isEmpty()) null else CodeGenerator.validate(format, payload)

    // Encoding runs off the main thread, debounced while the user is still typing.
    val bitmap by produceState<Bitmap?>(null, payload, format, fg, bg) {
        if (payload.isEmpty() || validation?.ok != true) {
            value = null
            return@produceState
        }
        delay(150)
        value = withContext(Dispatchers.Default) {
            runCatching {
                val m = CodeGenerator.encode(format, payload)
                ImageExport.toBitmap(CodeGenerator.toPixels(m, fg, bg), m.width, m.height)
            }.getOrNull()
        }
    }

    var recordedPayload by rememberSaveable { mutableStateOf<String?>(null) }
    fun recordOnce() {
        if (recordedPayload == payload) return
        recordedPayload = payload
        val parsed = ResultParser.parse(payload, format)
        scope.launch {
            container.historyRepository.add(
                HistoryEntity(
                    kind = HistoryEntity.CREATED, format = format.name,
                    type = (if (format == CodeFormat.QR_CODE) parsed.type else CodeType.TEXT).name,
                    content = payload, title = parsed.title, timestampMs = System.currentTimeMillis(),
                )
            )
        }
    }

    fun afterAd(action: () -> Unit) {
        val activity = context.findActivity()
        if (activity == null) action() else container.adsManager.onActionFinished(activity, action)
    }

    fun fileName() ="qr-" + System.currentTimeMillis() / 1000

    val legacySave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val bmp = bitmap
        if (uri != null && bmp != null) {
            val ok = ImageExport.writePng(context, bmp, uri)
            Toast.makeText(context, if (ok) R.string.saved else R.string.save_failed, Toast.LENGTH_SHORT).show()
            if (ok) {
                recordOnce()
                afterAd { }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.generate)) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in Kind.entries) FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(stringResource(k.label)) })
            }

            when (kind) {
                Kind.TEXT -> Field(text, { text = it }, stringResource(R.string.gen_text), singleLine = false)
                Kind.URL -> Field(url, { url = it }, stringResource(R.string.gen_url), keyboard = KeyboardType.Uri)
                Kind.WIFI -> {
                    Field(ssid, { ssid = it }, stringResource(R.string.network_name))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (t in WifiType.entries) FilterChip(selected = wifiType == t, onClick = { wifiType = t }, label = { Text(t.label) })
                    }
                    if (wifiType != WifiType.NONE) Field(wifiPass, { wifiPass = it }, stringResource(R.string.password), keyboard = KeyboardType.Password)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.hidden_network), Modifier.weight(1f))
                        Switch(wifiHidden, { wifiHidden = it })
                    }
                }
                Kind.CONTACT -> {
                    Field(cName, { cName = it }, stringResource(R.string.name))
                    Field(cPhone, { cPhone = it }, stringResource(R.string.phone), keyboard = KeyboardType.Phone)
                    Field(cEmail, { cEmail = it }, stringResource(R.string.email), keyboard = KeyboardType.Email)
                    Field(cOrg, { cOrg = it }, stringResource(R.string.organization))
                }
                Kind.EMAIL -> {
                    Field(eTo, { eTo = it }, stringResource(R.string.email_address), keyboard = KeyboardType.Email)
                    Field(eSubject, { eSubject = it }, stringResource(R.string.subject))
                    Field(eBody, { eBody = it }, stringResource(R.string.message), singleLine = false)
                }
                Kind.PHONE -> Field(phone, { phone = it }, stringResource(R.string.phone), keyboard = KeyboardType.Phone)
                Kind.BARCODE -> {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (f in CodeGenerator.creatable.filter { it != CodeFormat.QR_CODE }) {
                            FilterChip(selected = barcodeFormat == f, onClick = { barcodeFormat = f }, label = { Text(f.label) })
                        }
                    }
                    Field(barcodeText, { barcodeText = it }, stringResource(R.string.barcode_content), supporting = CodeGenerator.hint(barcodeFormat))
                }
            }

            SectionTitle(stringResource(R.string.colours))
            Text(stringResource(R.string.code_colour), style = MaterialTheme.typography.labelMedium)
            SwatchRow(FOREGROUNDS, fgIndex) { fgIndex = it }
            Text(stringResource(R.string.background_colour), style = MaterialTheme.typography.labelMedium)
            SwatchRow(BACKGROUNDS, bgIndex) { bgIndex = it }
            CodeGenerator.colorWarning(fg, bg)?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            SectionTitle(stringResource(R.string.preview))
            val bmp = bitmap
            when {
                validation != null && !validation.ok -> Text(validation.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                bmp != null -> {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(bg))) {
                        Image(
                            bmp.asImageBitmap(), contentDescription = stringResource(R.string.generated_code),
                            modifier = Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height).padding(8.dp),
                        )
                    }
                    ActionButton(Icons.Filled.Save, stringResource(R.string.save_to_gallery), {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { runCatching { ImageExport.saveToGallery(context, bmp, fileName()) }.getOrNull() != null }
                                Toast.makeText(context, if (ok) R.string.saved_to_gallery else R.string.save_failed, Toast.LENGTH_SHORT).show()
                                if (ok) {
                                    recordOnce()
                                    // The save has already happened; the ad (if the cap allows) only follows it.
                                    afterAd { }
                                }
                            }
                        } else {
                            legacySave.launch(fileName() + ".png")
                        }
                    }, primary = true)
                    ActionButton(Icons.Filled.Share, stringResource(R.string.share), {
                        scope.launch {
                            val intent = withContext(Dispatchers.IO) { ImageExport.prepareShare(context, bmp, fileName()) }
                            if (intent == null) {
                                Toast.makeText(context, R.string.save_failed, Toast.LENGTH_SHORT).show()
                            } else {
                                recordOnce()
                                context.startActivity(intent)
                            }
                        }
                    })
                }
                payload.isEmpty() -> Text(stringResource(R.string.enter_content), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AdSlot(showAds)
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    supporting: String? = null,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        supportingText = supporting?.let { { Text(it) } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SwatchRow(swatches: List<Swatch>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        swatches.forEachIndexed { i, s ->
            val isSelected = i == selected
            Box(
                Modifier
                    .size(40.dp)
                    .background(Color(s.argb), CircleShape)
                    .border(
                        BorderStroke(if (isSelected) 3.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        CircleShape,
                    )
                    .clickable { onSelect(i) }
                    .semantics { contentDescription = s.name + if (isSelected) ", selected" else "" },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    val check = if (Color(s.argb).luminanceIsLow()) Color.White else Color.Black
                    Icon(Icons.Filled.Check, contentDescription = null, tint = check, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private fun Color.luminanceIsLow() = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f
