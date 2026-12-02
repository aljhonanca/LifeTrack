package com.example.utils

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter

object QrCodeUtils {
    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return try {
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun extractInviteCode(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("lifetrack://join", ignoreCase = true)) {
            val query = trimmed.substringAfter('?', "")
            val codeParam = query.split('&')
                .firstOrNull { it.startsWith("code=", ignoreCase = true) }
                ?.substringAfter('=')
                ?.trim()
                ?.uppercase()
            codeParam?.takeIf { it.isNotEmpty() } ?: trimmed.substringAfterLast('=').trim().uppercase()
        } else {
            trimmed.uppercase()
        }
    }
}

class QrCodeAnalyzer(
    private val onQrDetected: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val reader = MultiFormatReader()
    private var lastDetectedAt = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastDetectedAt < 1200L) {
                return
            }
            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val data = ByteArray(buffer.remaining())
            buffer.get(data)
            val source = PlanarYUVLuminanceSource(
                data,
                plane.rowStride,
                image.height,
                0,
                0,
                image.width,
                image.height,
                false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val result = reader.decode(bitmap)
            if (result.text.isNotBlank()) {
                lastDetectedAt = now
                onQrDetected(result.text)
            }
        } catch (_: Exception) {
            // Frame had no QR code
        } finally {
            reader.reset()
            image.close()
        }
    }
}
