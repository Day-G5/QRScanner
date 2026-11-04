package com.dextral.qrscanner.ui.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dextral.qrscanner.R
import com.dextral.qrscanner.scan.CameraHandle
import com.dextral.qrscanner.scan.CameraScanner
import com.dextral.qrscanner.scan.MlKitScanner
import com.dextral.qrscanner.scan.RawCode
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The camera screen. No ads are ever shown here. [onCode] is called once per detection; the screen then ignores
 * further frames until it is resumed again (after the user comes back from the result screen).
 */
@Composable
fun ScanScreen(onCode: (RawCode) -> Unit, showMessage: (Int) -> Unit) {
    val context = LocalContext.current
    val currentOnCode = rememberUpdatedState(onCode)
    var granted by remember { mutableStateOf(hasCamera(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    val handle = remember { CameraHandle() }
    val locked = remember { AtomicBoolean(false) }
    val debounce = remember { CodeDebounce() }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            MlKitScanner.scanImage(context, uri) { code ->
                if (code != null) currentOnCode.value(code) else showMessage(R.string.no_code_in_image)
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        locked.set(false)
        debounce.seenAt = SystemClock.elapsedRealtime()
        torch = false
        handle.setTorch(false)
        granted = hasCamera(context)
        if (!granted && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (granted) {
            CameraScanner(
                handle = handle,
                onCode = { code ->
                    val now = SystemClock.elapsedRealtime()
                    if (code.text == debounce.raw && now - debounce.seenAt < SAME_CODE_GAP_MS) {
                        // Same code still in view (e.g. back from the browser): wait until it leaves the frame.
                        debounce.seenAt = now
                    } else if (locked.compareAndSet(false, true)) {
                        debounce.raw = code.text
                        debounce.seenAt = now
                        currentOnCode.value(code)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Reticle(Modifier.fillMaxSize())
            Column(
                Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.55f)) {
                    Text(
                        stringResource(R.string.scan_hint), color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundTool(
                    checked = false, onChecked = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    icon = Icons.Filled.Image, description = stringResource(R.string.scan_from_gallery),
                )
                if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
                    RoundTool(
                        checked = torch, onChecked = { torch = it; handle.setTorch(it) },
                        icon = if (torch) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                        description = stringResource(if (torch) R.string.torch_off else R.string.torch_on),
                    )
                }
            }
        } else {
            PermissionPrompt(
                denied = denied,
                onAllow = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                onGallery = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            )
        }
    }
}

private const val SAME_CODE_GAP_MS = 1500L

/** Remembers the last accepted code and when it was last seen, so one code in view is not reported repeatedly. */
private class CodeDebounce {
    var raw: String? = null
    var seenAt: Long = 0L
}

private fun hasCamera(context: android.content.Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun RoundTool(checked: Boolean, onChecked: (Boolean) -> Unit, icon: androidx.compose.ui.graphics.vector.ImageVector, description: String) {
    FilledTonalIconToggleButton(
        checked = checked, onCheckedChange = onChecked,
        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(),
    ) {
        Icon(icon, contentDescription = description)
    }
}

/** Corner brackets showing the scan area. Purely decorative: the whole frame is analysed. */
@Composable
private fun Reticle(modifier: Modifier) {
    Canvas(modifier) {
        val side = size.minDimension * 0.66f
        val left = (size.width - side) / 2
        val top = (size.height - side) / 2 - size.height * 0.04f
        val arm = side * 0.18f
        val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
        val c = Color.White
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(c, Offset(x, y), Offset(x + dx * arm, y), stroke.width, StrokeCap.Round)
            drawLine(c, Offset(x, y), Offset(x, y + dy * arm), stroke.width, StrokeCap.Round)
        }
        corner(left, top, 1f, 1f)
        corner(left + side, top, -1f, 1f)
        corner(left, top + side, 1f, -1f)
        corner(left + side, top + side, -1f, -1f)
        drawRoundRect(
            Color.White.copy(alpha = 0.12f), Offset(left, top), Size(side, side), CornerRadius(16.dp.toPx()),
        )
    }
}

@Composable
private fun PermissionPrompt(denied: Boolean, onAllow: () -> Unit, onSettings: () -> Unit, onGallery: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.camera_needed_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.camera_needed_body), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onAllow, Modifier.fillMaxWidth()) { Text(stringResource(R.string.allow_camera)) }
        if (denied) {
            FilledTonalButton(onSettings, Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_settings)) }
        }
        OutlinedButton(onGallery, Modifier.fillMaxWidth()) { Text(stringResource(R.string.scan_from_gallery)) }
    }
}
