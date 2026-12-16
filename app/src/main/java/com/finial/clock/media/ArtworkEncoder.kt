package com.finial.clock.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadata
import android.util.Base64
import androidx.core.graphics.scale
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

data class EncodedArtwork(
    val artworkBase64: String?,
    val artworkUrl: String?,
    val hashKey: String
)

object ArtworkEncoder {

    private const val MAX_DIM_PX = 320
    private const val MAX_RAW_BYTES = 360 * 1024 // Comfortably below Plinth's 384 KB decoded binary limit

    fun encodeFromMetadata(context: Context, metadata: MediaMetadata?): EncodedArtwork {
        if (metadata == null) {
            return EncodedArtwork(artworkBase64 = null, artworkUrl = null, hashKey = "none")
        }

        val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        if (bitmap != null) {
            return compressBitmap(bitmap)
        }

        val uriStr = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)

        if (uriStr.isNullOrBlank()) {
            return EncodedArtwork(artworkBase64 = null, artworkUrl = null, hashKey = "none")
        }

        if (uriStr.startsWith("http://", ignoreCase = true) ||
            uriStr.startsWith("https://", ignoreCase = true)
        ) {
            return EncodedArtwork(
                artworkBase64 = null,
                artworkUrl = uriStr,
                hashKey = "url:${sha256(uriStr.toByteArray())}"
            )
        }

        val decoded = runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uriStr.toUri())
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val maxSide = maxOf(width, height)
                if (maxSide > MAX_DIM_PX && maxSide > 0) {
                    val scale = MAX_DIM_PX.toFloat() / maxSide.toFloat()
                    decoder.setTargetSize(
                        (width * scale).toInt().coerceAtLeast(1),
                        (height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        }.getOrNull()

        return if (decoded != null) {
            compressBitmap(decoded)
        } else {
            EncodedArtwork(artworkBase64 = null, artworkUrl = null, hashKey = "none")
        }
    }

    fun decodeBase64ToBitmap(rawOrDataUri: String?): Bitmap? {
        if (rawOrDataUri.isNullOrBlank()) return null
        val base64 = rawOrDataUri.substringAfter("base64,", missingDelimiterValue = rawOrDataUri)
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun compressBitmap(source: Bitmap): EncodedArtwork {
        val scaled = scaleDownIfNeeded(source)
        var jpegBytes = compressJpeg(scaled, 82)
        if (jpegBytes.size > MAX_RAW_BYTES) {
            jpegBytes = compressJpeg(scaled, 65)
        }
        if (jpegBytes.size > MAX_RAW_BYTES) {
            jpegBytes = compressJpeg(scaled, 48)
        }
        if (jpegBytes.size > MAX_RAW_BYTES) {
            return EncodedArtwork(artworkBase64 = null, artworkUrl = null, hashKey = "none")
        }
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        return EncodedArtwork(
            artworkBase64 = "data:image/jpeg;base64,$b64",
            artworkUrl = null,
            hashKey = sha256(jpegBytes)
        )
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val maxSide = maxOf(width, height)
        if (maxSide <= MAX_DIM_PX || maxSide <= 0) return bitmap
        val ratio = MAX_DIM_PX.toFloat() / maxSide.toFloat()
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return bitmap.scale(targetW, targetH)
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
