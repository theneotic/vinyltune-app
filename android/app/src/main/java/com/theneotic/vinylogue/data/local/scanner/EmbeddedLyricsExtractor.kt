package com.theneotic.vinylogue.data.local.scanner

import android.content.ContentResolver
import android.net.Uri
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class EmbeddedLyricsExtractor(private val contentResolver: ContentResolver) {

    fun extract(contentUri: Uri, displayName: String?, mimeType: String?): String? {
        return try {
            extractExternalLrc(contentUri)
                ?: extractId3Lyrics(contentUri)
                ?: when {
                    isMp4(displayName, mimeType) -> extractMp4Lyrics(contentUri)
                    isFlac(displayName, mimeType) -> extractFlacLyrics(contentUri)
                    isOgg(displayName, mimeType) -> extractVorbisCommentLyrics(contentUri)
                    else -> null
                }
        } catch (e: Exception) {
            Timber.w(e, "Failed to extract lyrics from %s", contentUri)
            null
        }
    }

    private fun extractExternalLrc(contentUri: Uri): String? {
        val path = contentUri.path ?: return null
        val lrcFile = File(path.substringBeforeLast('.') + ".lrc")
        return if (lrcFile.exists() && lrcFile.isFile) {
            try { lrcFile.readText() } catch (_: Exception) { null }
        } else null
    }

    private fun extractId3Lyrics(contentUri: Uri): String? {
        return contentResolver.openInputStream(contentUri)?.buffered()?.use { input ->
            val header = input.readByteArray(10) ?: return null
            if (header.size < 10 || header[0].toInt() != 0x49 || header[1].toInt() != 0x44 || header[2].toInt() != 0x33) {
                return null
            }
            val majorVersion = header[3].toInt() and 0xFF
            if (majorVersion !in 2..4) return null

            val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
                          ((header[7].toInt() and 0x7F) shl 14) or
                          ((header[8].toInt() and 0x7F) shl 7) or
                          (header[9].toInt() and 0x7F)

            if (tagSize <= 0 || tagSize > 10 * 1024 * 1024) return null
            val tagBytes = input.readByteArray(tagSize) ?: return null
            parseId3Frames(tagBytes, majorVersion)
        }
    }

    private fun parseId3Frames(bytes: ByteArray, majorVersion: Int): String? {
        var offset = 0
        var usltLyrics: String? = null

        while (offset + 10 <= bytes.size) {
            val frameId = if (majorVersion == 2) {
                if (offset + 6 > bytes.size) break
                val id = String(bytes, offset, 3, StandardCharsets.ISO_8859_1)
                offset += 6
                id
            } else {
                val id = String(bytes, offset, 4, StandardCharsets.ISO_8859_1)
                val frameSize = if (majorVersion == 4) {
                    ((bytes[offset + 4].toInt() and 0x7F) shl 21) or
                    ((bytes[offset + 5].toInt() and 0x7F) shl 14) or
                    ((bytes[offset + 6].toInt() and 0x7F) shl 7) or
                    (bytes[offset + 7].toInt() and 0x7F)
                } else {
                    ((bytes[offset + 4].toInt() and 0xFF) shl 24) or
                    ((bytes[offset + 5].toInt() and 0xFF) shl 16) or
                    ((bytes[offset + 6].toInt() and 0xFF) shl 8) or
                    (bytes[offset + 7].toInt() and 0xFF)
                }
                offset += 10
                if (frameSize <= 0 || offset + frameSize > bytes.size) break
                val payload = bytes.copyOfRange(offset, offset + frameSize)
                offset += frameSize

                if (id == "USLT" || id == "SYLT") {
                    val decoded = decodeLyricsPayload(payload)
                    if (!decoded.isNullOrBlank()) return decoded
                }
                id
            }

            if (frameId.isBlank() || frameId[0] == '\u0000') break
        }
        return usltLyrics
    }

    private fun decodeLyricsPayload(payload: ByteArray): String? {
        if (payload.size <= 4) return null
        val encoding = payload[0].toInt() and 0xFF
        val charset = when (encoding) {
            1 -> StandardCharsets.UTF_16
            2 -> StandardCharsets.UTF_16BE
            3 -> StandardCharsets.UTF_8
            else -> StandardCharsets.ISO_8859_1
        }
        // skip encoding byte + 3 bytes language
        val textBytes = payload.copyOfRange(4, payload.size)
        return try {
            val text = String(textBytes, charset)
            val nullPos = text.indexOf('\u0000')
            if (nullPos >= 0 && nullPos + 1 < text.length) text.substring(nullPos + 1).trim() else text.trim()
        } catch (_: Exception) {
            null
        }
    }

    private fun extractMp4Lyrics(contentUri: Uri): String? {
        // Quick MP4 metadata scan
        return contentResolver.openInputStream(contentUri)?.buffered()?.use { input ->
            val buf = ByteArray(128 * 1024)
            val read = input.read(buf)
            if (read > 0) {
                val str = String(buf, 0, read, StandardCharsets.ISO_8859_1)
                val lyrIdx = str.indexOf("\u00a9lyr")
                if (lyrIdx in 0..(read - 16)) {
                    val dataIdx = str.indexOf("data", lyrIdx)
                    if (dataIdx in lyrIdx..(lyrIdx + 32)) {
                        return str.substring(dataIdx + 8, (dataIdx + 8 + 4000).coerceAtMost(read)).trim()
                    }
                }
            }
            null
        }
    }

    private fun extractFlacLyrics(contentUri: Uri): String? = extractVorbisCommentLyrics(contentUri)

    private fun extractVorbisCommentLyrics(contentUri: Uri): String? {
        return contentResolver.openInputStream(contentUri)?.buffered()?.use { input ->
            val buf = ByteArray(256 * 1024)
            val read = input.read(buf)
            if (read > 0) {
                val str = String(buf, 0, read, StandardCharsets.UTF_8)
                val key = "LYRICS="
                val idx = str.indexOf(key, ignoreCase = true)
                if (idx != -1) {
                    val endIdx = str.indexOf('\u0000', idx)
                    return if (endIdx != -1) str.substring(idx + key.length, endIdx).trim()
                           else str.substring(idx + key.length, (idx + key.length + 4000).coerceAtMost(read)).trim()
                }
            }
            null
        }
    }

    private fun isMp4(displayName: String?, mimeType: String?): Boolean =
        displayName?.endsWith(".m4a", ignoreCase = true) == true || mimeType?.contains("mp4") == true

    private fun isFlac(displayName: String?, mimeType: String?): Boolean =
        displayName?.endsWith(".flac", ignoreCase = true) == true || mimeType?.contains("flac") == true

    private fun isOgg(displayName: String?, mimeType: String?): Boolean =
        displayName?.endsWith(".ogg", ignoreCase = true) == true || mimeType?.contains("ogg") == true

    private fun InputStream.readByteArray(size: Int): ByteArray? {
        val bytes = ByteArray(size)
        var totalRead = 0
        while (totalRead < size) {
            val read = read(bytes, totalRead, size - totalRead)
            if (read == -1) break
            totalRead += read
        }
        return if (totalRead == size) bytes else null
    }
}
