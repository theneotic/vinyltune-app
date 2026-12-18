package com.theneotic.vinyltune.data.remote.together

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

enum class ListenTogetherProtocolMode {
    /** BitChord Go JSON room protocol over Socket.IO / WebSockets */
    BITCHORD_JSON,
    /** metroserver-master Protobuf Envelope (with optional gzip compression) */
    METRO_PROTOBUF,
}

/**
 * Isolated binary codec compatible with `metroserver-master`'s Protobuf `Envelope`
 * (`type = 1`, `payload = 2`, `compressed = 3`, `request_id = 4`) so Vinyltune can connect
 * to self-hosted Rust metroserver instances without altering BitChord's JSON wire codec.
 */
object MetroListenTogetherCompat {
    data class EnvelopeFrame(
        val type: String,
        val payload: ByteArray,
        val requestId: Long = 0L,
    )

    fun encodeEnvelope(
        type: String,
        payload: ByteArray,
        requestId: Long = 0L,
        gzipCompress: Boolean = payload.size > 512,
    ): ByteArray {
        val wirePayload = if (gzipCompress) gzip(payload) else payload
        val out = ByteArrayOutputStream()
        val cos = CodedOutputStream.newInstance(out)
        cos.writeString(1, type)
        if (wirePayload.isNotEmpty()) cos.writeByteArray(2, wirePayload)
        if (gzipCompress) cos.writeBool(3, true)
        if (requestId != 0L) cos.writeUInt64(4, requestId)
        cos.flush()
        return out.toByteArray()
    }

    fun decodeEnvelope(bytes: ByteArray): EnvelopeFrame? = runCatching {
        val cis = CodedInputStream.newInstance(bytes)
        var type = ""
        var payload = ByteArray(0)
        var compressed = false
        var requestId = 0L
        while (!cis.isAtEnd) {
            val tag = cis.readTag()
            if (tag == 0) break
            when (tag ushr 3) {
                1 -> type = cis.readString()
                2 -> payload = cis.readByteArray()
                3 -> compressed = cis.readBool()
                4 -> requestId = cis.readUInt64()
                else -> cis.skipField(tag)
            }
        }
        val plain = if (compressed && payload.isNotEmpty()) gunzip(payload) else payload
        if (type.isBlank()) null else EnvelopeFrame(type = type, payload = plain, requestId = requestId)
    }.getOrNull()

    private fun gzip(raw: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(raw) }
        return baos.toByteArray()
    }

    private fun gunzip(compressed: ByteArray): ByteArray =
        GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
}
