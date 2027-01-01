package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object QrisImageCodec {
    const val MAX_BASE64_LENGTH = 240_000
    private val MAX_DIMENSIONS = listOf(800, 680, 560, 480)
    private val JPEG_QUALITIES = listOf(85, 78, 70, 62, 54)

    suspend fun encodeUriToBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                } ?: error("Tidak dapat membuka gambar QRIS yang dipilih.")

                val srcW = bounds.outWidth
                val srcH = bounds.outHeight
                if (srcW <= 0 || srcH <= 0) {
                    error("File yang dipilih bukan gambar yang valid.")
                }

                val targetMax = MAX_DIMENSIONS.first()
                var sampleSize = 1
                while (max(srcW / sampleSize, srcH / sampleSize) > targetMax * 2) {
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBitmap = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: error("Gagal membaca gambar QRIS.")

                try {
                    val flattened = flattenOntoWhite(rawBitmap)
                    try {
                        for (maxDim in MAX_DIMENSIONS) {
                            val scaled = scaleDownIfNeeded(flattened, maxDim)
                            try {
                                for (quality in JPEG_QUALITIES) {
                                    val baos = ByteArrayOutputStream()
                                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                                    val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                                    if (encoded.length <= MAX_BASE64_LENGTH) {
                                        return@runCatching encoded
                                    }
                                }
                            } finally {
                                if (scaled !== flattened) scaled.recycle()
                            }
                        }
                        error("Ukuran gambar QRIS terlalu besar. Silakan pilih gambar/tangkapan layar QRIS yang lebih ringkas.")
                    } finally {
                        if (flattened !== rawBitmap) flattened.recycle()
                    }
                } finally {
                    rawBitmap.recycle()
                }
            }
        }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun flattenOntoWhite(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)
        return out
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxSide: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxSide) return source
        val ratio = maxSide.toFloat() / longest.toFloat()
        val targetW = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }
}
