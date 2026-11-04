package com.dextral.qrscanner.scan

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Size
import androidx.camera.core.CameraInfo
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/** A decoded barcode: raw text plus format. */
data class RawCode(val text: String, val format: CodeFormat)

object MlKitScanner {
    /** All symbologies the app supports. */
    fun newClient(): BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE, Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E, Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_CODE_93,
                Barcode.FORMAT_CODABAR, Barcode.FORMAT_ITF, Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_PDF417,
                Barcode.FORMAT_AZTEC,
            )
            .build()
    )

    fun mapFormat(format: Int): CodeFormat = when (format) {
        Barcode.FORMAT_QR_CODE -> CodeFormat.QR_CODE
        Barcode.FORMAT_EAN_13 -> CodeFormat.EAN_13
        Barcode.FORMAT_EAN_8 -> CodeFormat.EAN_8
        Barcode.FORMAT_UPC_A -> CodeFormat.UPC_A
        Barcode.FORMAT_UPC_E -> CodeFormat.UPC_E
        Barcode.FORMAT_CODE_128 -> CodeFormat.CODE_128
        Barcode.FORMAT_CODE_39 -> CodeFormat.CODE_39
        Barcode.FORMAT_CODE_93 -> CodeFormat.CODE_93
        Barcode.FORMAT_CODABAR -> CodeFormat.CODABAR
        Barcode.FORMAT_ITF -> CodeFormat.ITF
        Barcode.FORMAT_DATA_MATRIX -> CodeFormat.DATA_MATRIX
        Barcode.FORMAT_PDF417 -> CodeFormat.PDF_417
        Barcode.FORMAT_AZTEC -> CodeFormat.AZTEC
        else -> CodeFormat.UNKNOWN
    }

    fun toRaw(codes: List<Barcode>): RawCode? =
        codes.firstNotNullOfOrNull { b -> b.rawValue?.takeIf { it.isNotEmpty() }?.let { RawCode(it, mapFormat(b.format)) } }

    /** Decodes a code from an image chosen with the system photo picker. [onResult] gets null if none was found. */
    fun scanImage(context: Context, uri: Uri, onResult: (RawCode?) -> Unit) {
        val client = newClient()
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (_: Exception) {
            client.close()
            onResult(null)
            return
        }
        client.process(image)
            .addOnSuccessListener { onResult(toRaw(it)) }
            .addOnFailureListener { onResult(null) }
            .addOnCompleteListener { client.close() }
    }
}

/** Controls the camera from the UI (torch). Filled in once the camera is bound. */
class CameraHandle {
    internal var controller: LifecycleCameraController? = null
    val hasTorch: Boolean get() = controller?.cameraInfo?.hasFlashUnit() == true
    fun setTorch(on: Boolean) {
        controller?.enableTorch(on)
    }

    val cameraInfo: CameraInfo? get() = controller?.cameraInfo
}

/**
 * CameraX preview + ML Kit scanning. Pinch-to-zoom and tap-to-focus come from [LifecycleCameraController] /
 * [PreviewView]. [onCode] runs on the main thread for each decoded code; the caller decides when to stop reacting.
 */
@SuppressLint("UnsafeOptInUsageError")
@Composable
fun CameraScanner(handle: CameraHandle, onCode: (RawCode) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val callback = rememberUpdatedState(onCode)
    val scanner = remember { MlKitScanner.newClient() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(LifecycleCameraController.IMAGE_ANALYSIS)
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            imageAnalysisResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build()
        }
    }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(lifecycleOwner) {
        // The preview is always bound when the PreviewView has a controller; only analysis is enabled on top of it.
        controller.setImageAnalysisAnalyzer(executor) { proxy ->
            val media = proxy.image
            if (media == null) {
                proxy.close()
                return@setImageAnalysisAnalyzer
            }
            scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
                .addOnSuccessListener { codes -> MlKitScanner.toRaw(codes)?.let { callback.value(it) } }
                .addOnCompleteListener { proxy.close() }
        }
        previewView.controller = controller
        controller.bindToLifecycle(lifecycleOwner)
        handle.controller = controller
        onDispose {
            handle.controller = null
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            previewView.controller = null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            scanner.close()
            executor.shutdown()
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}
