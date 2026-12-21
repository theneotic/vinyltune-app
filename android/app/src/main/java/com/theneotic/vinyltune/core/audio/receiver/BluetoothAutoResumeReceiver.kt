package com.theneotic.vinyltune.core.audio.receiver

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import timber.log.Timber

/**
 * Automatically resumes playback when connecting to a trusted Bluetooth audio device.
 * Checks API 31+ BLUETOOTH_CONNECT permission and audio device class before resuming.
 */
class BluetoothAutoResumeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val prefs = context.getSharedPreferences("vinyltune_runtime_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("auto_resume_bluetooth", true)) return

        val hasConnectPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

        if (!hasConnectPermission) {
            Timber.d("BluetoothAutoResumeReceiver: BLUETOOTH_CONNECT not granted; skipping auto-resume")
            return
        }

        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        } ?: return

        val isAudioDevice = runCatching {
            device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
        }.getOrDefault(false)
        if (!isAudioDevice) return

        val name = runCatching { device.name }.getOrNull() ?: "Audio Device"
        Timber.i("Bluetooth audio connected: $name, auto-resuming playback")
        val service = VinyltunePlaybackService.instance
        if (service != null && !service.snapshotIsPlaying) {
            runCatching { service.resume() }
        }
    }
}
