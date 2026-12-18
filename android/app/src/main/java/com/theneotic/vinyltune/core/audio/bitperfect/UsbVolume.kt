/*
 * Copyright (C) 2026 Vinyltune Project
 * Audiophile USB DAC Feature Unit Hardware Attenuation Controller
 */
package com.theneotic.vinyltune.core.audio.bitperfect

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Direct UAC1 / UAC2 Feature Unit volume attenuation without digital bit-depth truncation.
 */
object UsbVolume {
    private const val UAC1_SET_CUR = 0x01
    private const val UAC1_GET_CUR = 0x81
    private const val UAC1_GET_MIN = 0x82
    private const val UAC1_GET_MAX = 0x83
    private const val UAC1_GET_RES = 0x84

    private const val UAC2_CS_CUR = 0x01
    private const val UAC2_CS_RANGE = 0x02

    private const val FU_VOLUME_CONTROL = 0x02

    // Pre-connection safety attenuation to -40dB (protect hearing and high-gain amps)
    const val SAFETY_ATTENUATION_DB = -40.0

    /**
     * Sets volume attenuation in dB on the DAC hardware Feature Unit.
     */
    fun setHardwareVolume(
        connection: UsbDeviceConnection,
        controlInterface: UsbInterface,
        featureUnitId: Int,
        channel: Int,
        volumeDb: Double,
        isUac2: Boolean
    ): Boolean {
        val safeDb = volumeDb.coerceIn(-127.0, 0.0)
        return if (isUac2) {
            val raw = (safeDb * 256.0).roundToInt().toShort()
            val data = byteArrayOf((raw.toInt() and 0xFF).toByte(), ((raw.toInt() shr 8) and 0xFF).toByte())
            val transferred = connection.controlTransfer(
                UsbConstants.USB_DIR_OUT or UsbConstants.USB_TYPE_CLASS or 0x01 /* USB_RECIP_INTERFACE */,
                UAC2_CS_CUR,
                (FU_VOLUME_CONTROL shl 8) or channel,
                (featureUnitId shl 8) or controlInterface.id,
                data,
                data.size,
                500
            )
            transferred >= 0
        } else {
            val raw = (safeDb * 256.0).roundToInt().toShort()
            val data = byteArrayOf((raw.toInt() and 0xFF).toByte(), ((raw.toInt() shr 8) and 0xFF).toByte())
            val transferred = connection.controlTransfer(
                UsbConstants.USB_DIR_OUT or UsbConstants.USB_TYPE_CLASS or 0x01 /* USB_RECIP_INTERFACE */,
                UAC1_SET_CUR,
                (FU_VOLUME_CONTROL shl 8) or channel,
                (featureUnitId shl 8) or controlInterface.id,
                data,
                data.size,
                500
            )
            transferred >= 0
        }
    }
}
