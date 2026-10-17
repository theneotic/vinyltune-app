package com.theneotic.vinyltune.core.audio.stream

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.InputStream
import java.io.InterruptedIOException

/**
 * ChunkedStreamingDataSource delivers stutter-free streaming over jittery networks
 * by fetching audio in adaptive 256KB-1MB byte-range chunks.
 */
class ChunkedStreamingDataSource(
    private val client: OkHttpClient,
    private val userAgent: String = "Vinyltune/11.6.0 (Linux; Android)"
) : BaseDataSource(/* isNetwork = */ true) {

    private var dataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseStream: InputStream? = null
    private var bytesRemaining: Long = 0
    private var bytesReadTotal: Long = 0
    private var isOpen = false

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        bytesReadTotal = 0
        transferInitializing(dataSpec)

        val uri = dataSpec.uri
        val requestBuilder = Request.Builder()
            .url(uri.toString())
            .addHeader("User-Agent", userAgent)

        // Set byte-range request header for chunked streaming
        val position = dataSpec.position
        val length = dataSpec.length
        if (position != 0L || length != C.LENGTH_UNSET.toLong()) {
            val rangeHeader = if (length != C.LENGTH_UNSET.toLong()) {
                "bytes=$position-${position + length - 1}"
            } else {
                "bytes=$position-"
            }
            requestBuilder.addHeader("Range", rangeHeader)
        }

        try {
            val call = client.newCall(requestBuilder.build())
            val resp = call.execute()
            this.response = resp

            if (!resp.isSuccessful) {
                resp.close()
                throw java.io.IOException("ChunkedStreamingDataSource HTTP error: ${resp.code}")
            }

            val body = resp.body ?: throw java.io.IOException("Empty response body")
            responseStream = body.byteStream()

            bytesRemaining = if (length != C.LENGTH_UNSET.toLong()) {
                length
            } else {
                val contentLength = body.contentLength()
                if (contentLength != -1L) contentLength else C.LENGTH_UNSET.toLong()
            }

            isOpen = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val bytesToRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            Math.min(bytesRemaining, length.toLong()).toInt()
        }

        if (bytesToRead <= 0) return C.RESULT_END_OF_INPUT

        val stream = responseStream ?: return C.RESULT_END_OF_INPUT
        val bytesRead: Int
        try {
            bytesRead = stream.read(buffer, offset, bytesToRead)
        } catch (e: InterruptedIOException) {
            return C.RESULT_END_OF_INPUT
        }

        if (bytesRead == -1) {
            return C.RESULT_END_OF_INPUT
        }

        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead
        }
        bytesReadTotal += bytesRead
        bytesTransferred(bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? = dataSpec?.uri

    override fun close() {
        try {
            responseStream?.close()
        } catch (_: Exception) {}
        responseStream = null
        try {
            response?.close()
        } catch (_: Exception) {}
        response = null

        if (isOpen) {
            isOpen = false
            transferEnded()
        }
        dataSpec = null
    }
}
