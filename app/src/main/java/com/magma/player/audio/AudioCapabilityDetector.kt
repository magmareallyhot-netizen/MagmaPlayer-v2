package com.magma.player.audio

import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import com.magma.player.data.model.DeviceAudioCapability
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the capabilities the device *declares* for its output path.
 *
 * Magma Player deliberately does NOT claim bit-perfect or Hi-Res output:
 * the reported values describe what the audio HAL advertises, which is the
 * upper bound of what can reach the DAC. The UI shows these numbers together
 * with an explicit disclaimer.
 */
@Singleton
class AudioCapabilityDetector @Inject constructor(
    private val audioManager: AudioManager,
) {

    fun detect(): DeviceAudioCapability {
        val nativeRate = audioManager
            .getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
            ?.toIntOrNull()

        val outputs = try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        } catch (_: Throwable) {
            emptyList()
        }

        val encodings = outputs
            .flatMap { it.encodings.toList() }
            .distinct()
            .sorted()
            .mapNotNull { encodingName(it) }

        // The platform no longer exposes PROPERTY_OUTPUT_BITS_PER_SAMPLE, so the
        // native bit depth is derived from the encodings the outputs declare.
        val nativeBits = when {
            encodings.any { it.contains("24") } -> 24
            encodings.any { it.contains("16") } -> 16
            encodings.any { it.contains("8") } -> 8
            else -> null
        }

        val sampleRates = outputs
            .flatMap { it.sampleRates.toList() }
            .distinct()
            .sorted()

        val maxChannels = outputs
            .flatMap { it.channelCounts.toList() }
            .maxOrNull()

        val mainOutput = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        } ?: outputs.firstOrNull()

        return DeviceAudioCapability(
            nativeSampleRateHz = nativeRate,
            nativeBitDepth = nativeBits,
            encodings = encodings,
            outputSampleRates = sampleRates,
            maxChannelCount = maxChannels,
            outputName = mainOutput?.productName?.toString()?.takeIf { it.isNotBlank() },
            transport = mainOutput?.let { transportName(it.type) },
        )
    }

    private fun encodingName(encoding: Int): String? = when (encoding) {
        AudioFormat.ENCODING_PCM_8BIT -> "PCM 8-bit"
        AudioFormat.ENCODING_PCM_16BIT -> "PCM 16-bit"
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> "PCM 24-bit"
        AudioFormat.ENCODING_PCM_32BIT -> "PCM 32-bit"
        AudioFormat.ENCODING_PCM_FLOAT -> "PCM float"
        AudioFormat.ENCODING_AC3 -> "AC3"
        AudioFormat.ENCODING_E_AC3 -> "E-AC3"
        AudioFormat.ENCODING_DTS -> "DTS"
        AudioFormat.ENCODING_DTS_HD -> "DTS-HD"
        AudioFormat.ENCODING_DOLBY_TRUEHD -> "Dolby TrueHD"
        AudioFormat.ENCODING_AAC_LC -> "AAC-LC"
        AudioFormat.ENCODING_MP3 -> "MP3"
        AudioFormat.ENCODING_E_AC3_JOC -> "E-AC3-JOC"
        else -> null
    }

    private fun transportName(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Altoparlante interno"
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
            "Cuffie cablate"
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_BROADCAST -> "Bluetooth LE"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI ARC"
        else -> "Uscita audio"
    }
}
