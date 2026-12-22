package com.example.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.StatFs
import java.io.File

data class MicInputOption(
    val id: Int,
    val label: String,
    val typeLabel: String,
    val deviceInfo: AudioDeviceInfo? = null
)

object AudioDeviceHelper {

    fun listInputMicrophones(context: Context): List<MicInputOption> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val result = mutableListOf(
            MicInputOption(id = -1, label = "System Default", typeLabel = "Auto-selected")
        )
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        for (device in devices) {
            val typeLabel = when (device.type) {
                AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Mic"
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Microphone"
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Mic"
                AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE Mic"
                else -> continue
            }
            val product = device.productName?.toString()?.trim().orEmpty()
            val label = if (product.isNotBlank() && !product.equals("Unknown", ignoreCase = true)) {
                "$product ($typeLabel)"
            } else {
                "$typeLabel #${device.id}"
            }
            result.add(
                MicInputOption(
                    id = device.id,
                    label = label,
                    typeLabel = typeLabel,
                    deviceInfo = device
                )
            )
        }
        return result.distinctBy { it.id }
    }

    fun findDeviceById(context: Context, deviceId: Int): AudioDeviceInfo? {
        if (deviceId < 0) return null
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.id == deviceId }
    }

    fun isBluetoothMic(device: AudioDeviceInfo?): Boolean {
        if (device == null) return false
        return device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            device.type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }

    fun getAvailableStorageBytes(dir: File): Long {
        return runCatching {
            if (!dir.exists()) dir.mkdirs()
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        }.getOrDefault(Long.MAX_VALUE)
    }

    fun getTotalStorageBytes(dir: File): Long {
        return runCatching {
            if (!dir.exists()) dir.mkdirs()
            val stat = StatFs(dir.absolutePath)
            stat.totalBytes
        }.getOrDefault(0L)
    }
}
