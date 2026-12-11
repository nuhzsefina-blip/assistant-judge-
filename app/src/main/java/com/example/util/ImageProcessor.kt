package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ImageProcessor {
    private const val MAX_WIDTH = 1280
    private const val JPEG_QUALITY = 80

    suspend fun compressAndSaveImages(
        context: Context,
        uris: List<Uri>
    ): List<String> = withContext(Dispatchers.IO) {
        val outputDir = File(context.filesDir, "case_images").apply { mkdirs() }
        val savedPaths = mutableListOf<String>()

        for (uri in uris) {
            runCatching {
                val tempFile = File(context.cacheDir, "tmp_${UUID.randomUUID()}.img")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }

                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tempFile.absolutePath, boundsOpts)

                var sampleSize = 1
                while (boundsOpts.outWidth / sampleSize > MAX_WIDTH * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                var bitmap = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                if (bitmap != null) {
                    val rotation = readExifRotation(tempFile.absolutePath)
                    if (rotation != 0) {
                        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                        val rotated = Bitmap.createBitmap(
                            bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
                        )
                        if (rotated !== bitmap) {
                            bitmap.recycle()
                            bitmap = rotated
                        }
                    }

                    if (bitmap.width > MAX_WIDTH) {
                        val ratio = MAX_WIDTH.toFloat() / bitmap.width.toFloat()
                        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
                        val scaled = bitmap.scale(MAX_WIDTH, targetHeight)
                        if (scaled !== bitmap) {
                            bitmap.recycle()
                            bitmap = scaled
                        }
                    }

                    val outFile = File(outputDir, "${UUID.randomUUID()}.jpg")
                    FileOutputStream(outFile).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                    }
                    bitmap.recycle()
                    savedPaths.add(outFile.absolutePath)
                }
                tempFile.delete()
            }
        }
        savedPaths
    }

    suspend fun loadBitmaps(paths: List<String>): List<Bitmap> = withContext(Dispatchers.IO) {
        paths.mapNotNull { path ->
            runCatching {
                val file = File(path)
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            }.getOrNull()
        }
    }

    fun deleteImageFile(path: String) {
        runCatching { File(path).delete() }
    }

    private fun readExifRotation(path: String): Int {
        return runCatching {
            val exif = ExifInterface(path)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
    }
}
