package com.theneotic.vinylogue.core.audio.offload

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

data class AudioDeviceSpecs(
    val deviceName: String,
    val isUsbDac: Boolean,
    val sampleRates: List<Int>,
    val channelCounts: List<Int>,
    val encodings: List<Int>
)

class AudioOutputResolver(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun detectActiveAudioOutput(): AudioDeviceSpecs {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioManager != null) {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val usbDevice = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }

            if (usbDevice != null) {
                return AudioDeviceSpecs(
                    deviceName = usbDevice.productName.toString().ifBlank { "External USB DAC" },
                    isUsbDac = true,
                    sampleRates = usbDevice.sampleRates.toList().ifEmpty { listOf(44100, 48000, 96000, 192000) },
                    channelCounts = usbDevice.channelCounts.toList().ifEmpty { listOf(2) },
                    encodings = usbDevice.encodings.toList()
                )
            }

            val bluetoothDevice = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
            if (bluetoothDevice != null) {
                return AudioDeviceSpecs(
                    deviceName = bluetoothDevice.productName.toString().ifBlank { "Bluetooth Audio" },
                    isUsbDac = false,
                    sampleRates = bluetoothDevice.sampleRates.toList().ifEmpty { listOf(44100, 48000) },
                    channelCounts = listOf(2),
                    encodings = emptyList()
                )
            }
        }

        return AudioDeviceSpecs(
            deviceName = "Internal Speaker / Wired Headset",
            isUsbDac = false,
            sampleRates = listOf(44100, 48000),
            channelCounts = listOf(2),
            encodings = emptyList()
        )
    }

    fun isDirectOffloadSupported(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && audioManager != null) {
            try {
                val format = android.media.AudioFormat.Builder()
                    .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(48000)
                    .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
                val attrs = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                AudioManager.isOffloadedPlaybackSupported(format, attrs)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    }
}
