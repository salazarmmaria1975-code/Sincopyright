package com.example.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.model.BluetoothAudioState
import com.example.model.PairedBtDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors real Android audio routing, Bluetooth outputs, hardware sample rate,
 * buffer frame size, and supported PCM encodings via AudioManager and BluetoothManager.
 */
class BluetoothAudioMonitor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val _state = MutableStateFlow(BluetoothAudioState())
    val state: StateFlow<BluetoothAudioState> = _state.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }
    }

    fun startMonitoring() {
        refresh()
        audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
    }

    fun stopMonitoring() {
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
    }

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun refresh() {
        val hasPerm = hasBluetoothPermission()
        val nativeSr = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
            ?.toIntOrNull() ?: 48_000
        val framesPerBuf = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
            ?.toIntOrNull() ?: 256

        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val prioritized = pickBestOutput(outputs)

        val isBt = prioritized != null && isBluetoothType(prioritized.type)
        val isUsb = prioritized != null && (
            prioritized.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                prioritized.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                prioritized.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            )
        val isWired = prioritized != null && (
            prioritized.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                prioritized.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            )

        val outputName = when {
            prioritized == null -> "Altavoz interno"
            !prioritized.productName.isNullOrBlank() -> prioritized.productName.toString()
            isBt -> "Dispositivo Bluetooth"
            isUsb -> "DAC / Auriculares USB"
            isWired -> "Auriculares con cable"
            else -> "Altavoz interno"
        }

        val typeLabel = when (prioritized?.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth HFP/SCO"
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth LE Audio"
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio Directo"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Cable 3.5 mm"
            else -> "Altavoz del dispositivo"
        }

        val sampleRates = prioritized?.sampleRates?.takeIf { it.isNotEmpty() }?.sorted()
            ?: listOf(44_100, 48_000)
        val channelCounts = prioritized?.channelCounts?.takeIf { it.isNotEmpty() }?.sorted()
            ?: listOf(2)
        val encodings = prioritized?.encodings?.toList()?.mapNotNull { formatEncoding(it) }?.distinct()
            ?.takeIf { it.isNotEmpty() } ?: listOf("PCM 16-bit")

        val latencyMs = when {
            isBt && prioritized?.type == AudioDeviceInfo.TYPE_BLE_HEADSET -> 35
            isBt -> 140 + ((framesPerBuf * 1000) / nativeSr.coerceAtLeast(1))
            isUsb -> maxOf(10, (framesPerBuf * 2 * 1000) / nativeSr.coerceAtLeast(1))
            else -> maxOf(12, (framesPerBuf * 2 * 1000) / nativeSr.coerceAtLeast(1))
        }

        val recommendedProfile = when {
            isUsb -> "PCM Directo 24/32-bit"
            isWired -> "Analógico Hi-Fi"
            prioritized?.type == AudioDeviceInfo.TYPE_BLE_HEADSET -> "LC3 · LE Audio"
            isBt && sampleRates.any { it >= 96_000 } -> "LDAC / LHDC 96 kHz"
            isBt -> "LDAC 990 kbps o aptX HD"
            else -> "Conecta auriculares BT / DAC"
        }

        val paired = if (hasPerm) {
            runCatching {
                bluetoothManager?.adapter?.bondedDevices?.map { dev ->
                    PairedBtDevice(
                        name = dev.name ?: "Dispositivo BT",
                        addressSuffix = dev.address?.takeLast(5) ?: "--:--",
                        isConnected = dev.name != null && dev.name.equals(outputName, ignoreCase = true),
                        typeLabel = "Vinculado"
                    )
                }?.sortedByDescending { it.isConnected } ?: emptyList()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val supportsLeAudio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                bluetoothManager?.adapter?.isLeAudioSupported ==
                    android.bluetooth.BluetoothStatusCodes.FEATURE_SUPPORTED
            }.getOrDefault(false)
        } else {
            false
        }

        _state.value = BluetoothAudioState(
            activeOutputName = outputName,
            outputTypeLabel = typeLabel,
            isBluetooth = isBt,
            isUsbDac = isUsb,
            isWired = isWired,
            hardwareSampleRateHz = nativeSr,
            framesPerBuffer = framesPerBuf,
            supportedSampleRates = sampleRates,
            supportedEncodings = encodings,
            channelCounts = channelCounts,
            estimatedLatencyMs = latencyMs,
            recommendedProfile = recommendedProfile,
            bluetoothPermissionGranted = hasPerm,
            pairedDevices = paired,
            sdkSupportsLeAudio = supportsLeAudio
        )
    }

    private fun pickBestOutput(outputs: Array<AudioDeviceInfo>): AudioDeviceInfo? {
        return outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
    }

    private fun isBluetoothType(type: Int): Boolean {
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
    }

    private fun formatEncoding(enc: Int): String? = when (enc) {
        AudioFormat.ENCODING_PCM_16BIT -> "PCM 16-bit"
        AudioFormat.ENCODING_PCM_FLOAT -> "PCM Float 32-bit"
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> "PCM 24-bit"
        AudioFormat.ENCODING_PCM_32BIT -> "PCM 32-bit"
        AudioFormat.ENCODING_PCM_8BIT -> "PCM 8-bit"
        AudioFormat.ENCODING_AC3 -> "Dolby AC-3"
        AudioFormat.ENCODING_E_AC3 -> "E-AC-3"
        AudioFormat.ENCODING_AAC_LC -> "AAC"
        else -> null
    }

    fun openBluetoothSettings(): Boolean {
        return runCatching {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openDeveloperOptions(): Boolean {
        val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(devIntent)
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }
}
