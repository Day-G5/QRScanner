package com.dextral.qrscanner.generate

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Saving and sharing a generated code image without any storage permission. */
object ImageExport {
    fun toBitmap(pixels: IntArray, width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)

    /** Android 10+: inserts into MediaStore (Pictures/QR Scanner). Returns the Uri, or null on failure. */
    fun saveToGallery(context: Context, bitmap: Bitmap, baseName: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$baseName.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QR Scanner")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("no stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    /** Android 8/9 fallback: writes the PNG to a Uri chosen with the system "create document" picker. */
    fun writePng(context: Context, bitmap: Bitmap, target: Uri): Boolean = try {
        context.contentResolver.openOutputStream(target)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
    } catch (_: Exception) {
        false
    }

    /**
     * Writes the PNG to the app cache and returns a share chooser intent, or null on failure.
     * Does disk I/O: call from a background thread, then start the intent on the main thread.
     */
    fun prepareShare(context: Context, bitmap: Bitmap, baseName: String): Intent? = try {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        // Keep the cache from growing, but leave recent files alone in case a share is still reading one.
        val cutoff = System.currentTimeMillis() - 10 * 60_000L
        dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        val file = File(dir, "$baseName.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } catch (_: Exception) {
        null
    }
}
