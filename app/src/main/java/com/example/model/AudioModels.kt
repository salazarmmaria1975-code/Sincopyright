package com.example.model

data class TrackItem(
    val id: String,
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val mimeType: String,
    val formatLabel: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val bitDepthLabel: String,
    val channelCount: Int = 2,
    val isHiRes: Boolean,
    val isLossless: Boolean,
    val coverPath: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false
) {
    val qualitySummary: String
        get() = buildString {
            append(formatLabel)
            if (bitDepthLabel.isNotBlank()) {
                append(" · ")
                append(bitDepthLabel)
            }
            if (sampleRateHz > 0) {
                val khz = if (sampleRateHz % 1000 == 0) {
                    "${sampleRateHz / 1000} kHz"
                } else {
                    String.format(java.util.Locale.US, "%.1f kHz", sampleRateHz / 1000f)
                }
                append(" · ")
                append(khz)
            }
        }
}

data class AudioFormatSpec(
    val extension: String,
    val label: String,
    val tier: String,
    val isLossless: Boolean
)

object SupportedAudioFormats {
    val all: List<AudioFormatSpec> = listOf(
        AudioFormatSpec("FLAC", "Free Lossless Audio Codec", "Lossless Hi-Res", true),
        AudioFormatSpec("WAV", "PCM sin comprimir 16/24/32-bit", "Studio Master", true),
        AudioFormatSpec("ALAC", "Apple Lossless (M4A)", "Lossless Hi-Res", true),
        AudioFormatSpec("AIFF", "Audio Interchange sin pérdida", "Studio Master", true),
        AudioFormatSpec("OPUS", "Alta eficiencia baja latencia", "Alta Calidad", false),
        AudioFormatSpec("OGG", "Vorbis / Ogg Audio", "Alta Calidad", false),
        AudioFormatSpec("AAC", "M4A / ADTS / HE-AAC", "Estándar", false),
        AudioFormatSpec("MP3", "MPEG Layer 3 hasta 320 kbps", "Universal", false),
        AudioFormatSpec("AC-3", "Dolby Digital / E-AC-3", "Multicanal", false),
        AudioFormatSpec("MKA", "Contenedor Matroska / WebM", "Flexible", false),
        AudioFormatSpec("AMR", "Audio móvil / Voz", "Compatible", false)
    )
}

enum class RepeatMode { OFF, ALL, ONE }

enum class LibraryFilter(val label: String) {
    ALL("Todas"),
    HIRES("Hi-Res"),
    LOSSLESS("Lossless"),
    FAVORITES("Favoritas")
}

data class PairedBtDevice(
    val name: String,
    val addressSuffix: String,
    val isConnected: Boolean,
    val typeLabel: String
)

data class BluetoothAudioState(
    val activeOutputName: String = "Altavoz interno",
    val outputTypeLabel: String = "Salida local",
    val isBluetooth: Boolean = false,
    val isUsbDac: Boolean = false,
    val isWired: Boolean = false,
    val hardwareSampleRateHz: Int = 48_000,
    val framesPerBuffer: Int = 256,
    val supportedSampleRates: List<Int> = listOf(44_100, 48_000),
    val supportedEncodings: List<String> = listOf("PCM 16-bit"),
    val channelCounts: List<Int> = listOf(2),
    val estimatedLatencyMs: Int = 0,
    val recommendedProfile: String = "SBC / AAC",
    val bluetoothPermissionGranted: Boolean = false,
    val pairedDevices: List<PairedBtDevice> = emptyList(),
    val sdkSupportsLeAudio: Boolean = false
)

data class EqBandState(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500
) {
    val freqLabel: String
        get() = when {
            centerFreqHz >= 1000 -> {
                val khz = centerFreqHz / 1000f
                if (khz % 1f == 0f) "${khz.toInt()} kHz"
                else String.format(java.util.Locale.US, "%.1f k", khz)
            }
            else -> "$centerFreqHz Hz"
        }

    val gainDb: Float get() = levelMb / 100f
}

data class EqPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val curveNorm: List<Float>,
    val bassBoost: Int,
    val virtualizer: Int,
    val loudnessGainMb: Int
)

object EqPresets {
    val Flat = EqPreset(
        id = "flat",
        name = "Plana",
        subtitle = "Referencia bit-perfect sin coloración",
        curveNorm = listOf(0f, 0f, 0f, 0f, 0f),
        bassBoost = 0,
        virtualizer = 0,
        loudnessGainMb = 0
    )
    val LdacStudio = EqPreset(
        id = "ldac_studio",
        name = "LDAC Studio",
        subtitle = "Aire superior y graves controlados",
        curveNorm = listOf(0.18f, 0.06f, 0f, 0.14f, 0.24f),
        bassBoost = 120,
        virtualizer = 220,
        loudnessGainMb = 150
    )
    val DeepBass = EqPreset(
        id = "deep_bass",
        name = "Graves",
        subtitle = "Sub-graves potentes sin saturar medios",
        curveNorm = listOf(0.45f, 0.28f, -0.05f, 0.08f, 0.16f),
        bassBoost = 520,
        virtualizer = 100,
        loudnessGainMb = 200
    )
    val Vocals = EqPreset(
        id = "vocals",
        name = "Vocales",
        subtitle = "Claridad en presencia y voces cercanas",
        curveNorm = listOf(-0.12f, 0.05f, 0.34f, 0.26f, 0.12f),
        bassBoost = 0,
        virtualizer = 180,
        loudnessGainMb = 180
    )
    val VShape = EqPreset(
        id = "v_shape",
        name = "V-Shape",
        subtitle = "Escena enérgica audiófila para Bluetooth",
        curveNorm = listOf(0.38f, 0.12f, -0.18f, 0.20f, 0.40f),
        bassBoost = 320,
        virtualizer = 300,
        loudnessGainMb = 200
    )
    val Acoustic = EqPreset(
        id = "acoustic",
        name = "Acústica",
        subtitle = "Detalle en cuerdas, jazz y directos",
        curveNorm = listOf(0.14f, 0.08f, 0.10f, 0.22f, 0.30f),
        bassBoost = 80,
        virtualizer = 380,
        loudnessGainMb = 100
    )

    val all: List<EqPreset> = listOf(Flat, LdacStudio, DeepBass, Vocals, VShape, Acoustic)
}

data class AudioEngineState(
    val dspEnabled: Boolean = true,
    val eqBands: List<EqBandState> = defaultDisplayBands(),
    val activePresetId: String = "ldac_studio",
    val bassBoostStrength: Int = 120,
    val virtualizerStrength: Int = 220,
    val loudnessGainMb: Int = 150,
    val preferFloatOutput: Boolean = true,
    val autoOptimizeBt: Boolean = true,
    val smoothAnimations: Boolean = true,
    val hardwareEqAvailable: Boolean = false,
    val hardwareBassAvailable: Boolean = false,
    val hardwareVirtualizerAvailable: Boolean = false,
    val hardwareLoudnessAvailable: Boolean = false
) {
    companion object {
        fun defaultDisplayBands(): List<EqBandState> = listOf(
            EqBandState(0, 60, 270),
            EqBandState(1, 230, 90),
            EqBandState(2, 910, 0),
            EqBandState(3, 3600, 210),
            EqBandState(4, 14000, 360)
        )
    }
}

data class CodecSpec(
    val name: String,
    val maxBitrate: String,
    val maxSampleRate: String,
    val qualityTier: String,
    val notes: String,
    val isHiRes: Boolean
)

object BluetoothCodecs {
    val catalog: List<CodecSpec> = listOf(
        CodecSpec(
            name = "LHDC 5.0",
            maxBitrate = "1000 kbps",
            maxSampleRate = "24-bit / 192 kHz",
            qualityTier = "Hi-Res Ultra",
            notes = "Ancho de banda extremo con baja latencia en auriculares compatibles.",
            isHiRes = true
        ),
        CodecSpec(
            name = "LDAC",
            maxBitrate = "990 kbps",
            maxSampleRate = "32-bit / 96 kHz",
            qualityTier = "Hi-Res Estándar",
            notes = "El códec Hi-Res más extendido en Android. Fija 990/909 kbps en Opciones de desarrollador.",
            isHiRes = true
        ),
        CodecSpec(
            name = "aptX Lossless / Adaptive",
            maxBitrate = "1200 kbps / 420 kbps",
            maxSampleRate = "24-bit / 96 kHz",
            qualityTier = "CD Lossless / Hi-Res",
            notes = "Calidad sin pérdidas a 16-bit/44.1 kHz en dispositivos Snapdragon Sound.",
            isHiRes = true
        ),
        CodecSpec(
            name = "aptX HD",
            maxBitrate = "576 kbps",
            maxSampleRate = "24-bit / 48 kHz",
            qualityTier = "Alta Definición",
            notes = "Excelente estabilidad de señal y bajo ruido de fondo.",
            isHiRes = true
        ),
        CodecSpec(
            name = "AAC",
            maxBitrate = "256–320 kbps",
            maxSampleRate = "16-bit / 48 kHz",
            qualityTier = "Estándar",
            notes = "Eficiente y estable, pero con compresión perceptible frente a FLAC.",
            isHiRes = false
        ),
        CodecSpec(
            name = "SBC",
            maxBitrate = "328 kbps",
            maxSampleRate = "16-bit / 48 kHz",
            qualityTier = "Básico",
            notes = "Compatibilidad universal de respaldo. Evítalo si tus auriculares soportan LDAC o aptX.",
            isHiRes = false
        )
    )
}

data class PlaybackUiState(
    val currentTrack: TrackItem? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val liveSampleRateHz: Int = 0,
    val liveBitDepthLabel: String = "",
    val liveChannelCount: Int = 2,
    val liveBitrateKbps: Int = 0,
    val liveCodecLabel: String = "",
    val spectrumLevels: List<Float> = List(28) { 0.08f },
    val errorMessage: String? = null
)

fun formatTimeMs(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
}
