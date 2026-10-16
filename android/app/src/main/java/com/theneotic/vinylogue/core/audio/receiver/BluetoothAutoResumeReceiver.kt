package com.theneotic.vinylogue.core.audio.receiver

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.theneotic.vinylogue.service.VinyloguePlaybackService
import timber.log.Timber

/**
 * Automatically resumes playback when connecting to a trusted Bluetooth audio device (headphones, car).
 */
class BluetoothAutoResumeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED) {
            val device = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            Timber.i("Bluetooth connected: ${device?.name ?: "Audio Device"}, auto-resuming playback")
            val service = VinyloguePlaybackService.instance
            if (service != null && !service.isPlaying()) {
                service.resume()
            }
        }
    }
}
