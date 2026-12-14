package com.example.data.repository

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.example.audio.interfaces.AudioDeviceInterface
import com.example.audio.models.AudioDeviceDescriptor

class AudioDeviceRepository(context: Context) : AudioDeviceInterface {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var selectedId: Int? = null

    override fun getAvailableOutputDevices(): List<AudioDeviceDescriptor> {
        val systemDefault = AudioDeviceDescriptor(
            id = -1,
            name = "System Default Output",
            typeLabel = "Auto Route",
            isDefault = true
        )
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .map { info ->
                val typeStr = mapDeviceType(info.type)
                val productName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeStr
                } else {
                    typeStr
                }
                AudioDeviceDescriptor(
                    id = info.id,
                    name = "$productName ($typeStr)",
                    typeLabel = typeStr,
                    isDefault = false,
                    channelCounts = info.channelCounts.toList().ifEmpty { listOf(2) },
                    sampleRates = info.sampleRates.toList().ifEmpty { listOf(44100, 48000) }
                )
            }
            .distinctBy { it.id }

        return listOf(systemDefault) + devices
    }

    override suspend fun selectOutputDevice(deviceId: Int?): AudioDeviceDescriptor {
        selectedId = deviceId
        val all = getAvailableOutputDevices()
        return all.firstOrNull { it.id == deviceId } ?: all.first()
    }

    fun findAudioDeviceInfo(deviceId: Int?): AudioDeviceInfo? {
        if (deviceId == null || deviceId < 0) return null
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.id == deviceId }
    }

    private fun mapDeviceType(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Device Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio Device"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI Out"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line Out (Analog)"
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Digital Out"
        else -> "Audio Output ($type)"
    }
}
