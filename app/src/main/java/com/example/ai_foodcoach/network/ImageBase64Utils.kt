package com.example.ai_foodcoach.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File

object ImageBase64Utils {

    /**
     * 將 CameraX 拍下來的照片縮小後轉成 Base64。
     *
     * 這樣可以避免直接傳送超大原始照片，
     * 降低記憶體不足與 API 請求過大的問題。
     */
    fun fileToBase64(
        file: File,
        maxWidth: Int = 1280,
        quality: Int = 85
    ): String {

        require(file.exists()) {
            "找不到照片：${file.absolutePath}"
        }

        val originalBitmap =
            BitmapFactory.decodeFile(
                file.absolutePath
            ) ?: throw IllegalArgumentException(
                "無法讀取照片"
            )

        val resizedBitmap =
            resizeBitmap(
                bitmap = originalBitmap,
                maxWidth = maxWidth
            )

        val outputStream =
            ByteArrayOutputStream()

        resizedBitmap.compress(
            Bitmap.CompressFormat.JPEG,
            quality,
            outputStream
        )

        val imageBytes =
            outputStream.toByteArray()

        if (resizedBitmap !== originalBitmap) {
            resizedBitmap.recycle()
        }

        originalBitmap.recycle()
        outputStream.close()

        return Base64.encodeToString(
            imageBytes,
            Base64.NO_WRAP
        )
    }

    /**
     * 如果照片太寬，就依比例縮小。
     */
    private fun resizeBitmap(
        bitmap: Bitmap,
        maxWidth: Int
    ): Bitmap {

        if (bitmap.width <= maxWidth) {
            return bitmap
        }

        val ratio =
            maxWidth.toFloat() /
                    bitmap.width.toFloat()

        val targetHeight =
            (bitmap.height * ratio)
                .toInt()
                .coerceAtLeast(1)

        return Bitmap.createScaledBitmap(
            bitmap,
            maxWidth,
            targetHeight,
            true
        )
    }
}