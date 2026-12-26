package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class ScanFilterMode(val amharicLabel: String) {
    CRISP_BW("ጥርት ጥቁር/ነጭ (ሰነድ)"),
    ENHANCED_COLOR("ደማቅ ቀለም (ማህተም)"),
    ORIGINAL("ዋናው ፎቶ")
}

object DocumentScannerUtil {
    private const val SCAN_MAX_DIM = 1600

    fun createTempCaptureUri(context: Context): Pair<File, Uri> {
        val dir = File(context.filesDir, "case_images").apply { mkdirs() }
        val file = File(dir, "scan_tmp_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    suspend fun loadForScanner(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while ((bounds.outWidth / sample) > SCAN_MAX_DIM || (bounds.outHeight / sample) > SCAN_MAX_DIM) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }

    fun applyScanTransform(
        source: Bitmap,
        rotationDegrees: Int,
        mode: ScanFilterMode
    ): Bitmap {
        val rotated = if (rotationDegrees % 360 != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        if (mode == ScanFilterMode.ORIGINAL) return rotated

        val out = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val colorMatrix = when (mode) {
            ScanFilterMode.CRISP_BW -> {
                val grayscale = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 1.65f
                val brightness = -70f
                val cm = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.preConcat(grayscale)
                cm
            }
            ScanFilterMode.ENHANCED_COLOR -> {
                val sat = ColorMatrix().apply { setSaturation(1.22f) }
                val contrast = 1.28f
                val brightness = -20f
                val cm = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.preConcat(sat)
                cm
            }
            ScanFilterMode.ORIGINAL -> ColorMatrix()
        }

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(rotated, 0f, 0f, paint)
        if (rotated !== source) {
            rotated.recycle()
        }
        return out
    }

    suspend fun saveScannedBitmap(
        context: Context,
        bitmap: Bitmap,
        prefix: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "case_images").apply { mkdirs() }
            val dest = File(dir, "${prefix}_scan_${UUID.randomUUID()}.jpg")
            FileOutputStream(dest).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            dest.absolutePath
        }
    }
}
