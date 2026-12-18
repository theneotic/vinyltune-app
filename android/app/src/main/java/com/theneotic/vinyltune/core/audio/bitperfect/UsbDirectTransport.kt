/*
 * Copyright (C) 2026 Vinyltune Project
 * Bit-Perfect USB DAC Direct Transport
 */
package com.theneotic.vinyltune.core.audio.bitperfect

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import timber.log.Timber

/**
 * Bit-perfect direct transport to USB Audio Class (UAC1/UAC2) DACs.
 */
class UsbDirectTransport(private val context: Context) {
    private val usbManager: UsbManager? = UsbDirectDevices.manager(context)
    private var activeDevice: UsbDevice? = null
    private var activeConnection: UsbDeviceConnection? = null
    private var activeInterface: UsbInterface? = null
    private var audioEndpoint: UsbEndpoint? = null

    var isBitPerfectActive: Boolean = false
        private set

    fun initialize() {
        UsbDirectDevices.init(context)
        UsbDirectDevices.onChanged = {
            evaluateConnectedDac()
        }
        UsbDirectDevices.onDetached = { deviceId ->
            close()
        }
    }

    fun evaluateConnectedDac(): UsbDevice? {
        val manager = usbManager ?: return null
        val device = UsbDirectDevices.audioDevice(manager)
        if (device != null && manager.hasPermission(device)) {
            activeDevice = device
            return device
        }
        return null
    }

    fun open(device: UsbDevice): Boolean {
        val manager = usbManager ?: return false
        if (!manager.hasPermission(device)) return false
        val conn = manager.openDevice(device) ?: return false

        try {
            // Find audio streaming interface
            for (i in 0 until device.interfaceCount) {
                val iface = device.getInterface(i)
                if (iface.interfaceClass == 1 && iface.interfaceSubclass == 2) { // Audio Streaming
                    if (conn.claimInterface(iface, true)) {
                        activeConnection = conn
                        activeDevice = device
                        activeInterface = iface
                        // Find isochronous OUT endpoint
                        for (e in 0 until iface.endpointCount) {
                            val ep = iface.getEndpoint(e)
                            if (ep.direction == 0) { // OUT
                                audioEndpoint = ep
                                break
                            }
                        }
                        isBitPerfectActive = true
                        Timber.i("Bit-Perfect USB Transport opened on ${device.productName}")
                        return true
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to claim USB DAC interface")
        }
        conn.close()
        return false
    }

    fun close() {
        try {
            activeInterface?.let { activeConnection?.releaseInterface(it) }
            activeConnection?.close()
        } catch (e: Exception) {
            Timber.e(e, "Error closing USB connection")
        }
        activeConnection = null
        activeInterface = null
        audioEndpoint = null
        activeDevice = null
        isBitPerfectActive = false
    }
}
