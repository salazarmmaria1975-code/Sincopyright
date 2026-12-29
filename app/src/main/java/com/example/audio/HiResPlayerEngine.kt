package com.example.audio

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.example.model.PlaybackUiState
import com.example.model.RepeatMode
import com.example.model.TrackItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

/**
 * High-resolution playback engine backed exclusively by Jetpack Media3 ExoPlayer.
 * Supports FLAC, WAV (16/24/32-bit/float), ALAC, AIFF, OPUS, OGG/Vorbis, AAC/M4A,
 * MP3, AC-3/E-AC-3, MKA/WebM, AMR and real 32-bit float PCM AudioSink processing.
 */
@OptIn(UnstableApi::class)
class HiResPlayerEngine(
    private val context: Context,
    private val onAudioSessionChanged: (Int) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var exoPlayer: ExoPlayer? = null
    private var progressJob: Job? = null
    private var queue: List<TrackItem> = emptyList()
    private var preferFloatOutput: Boolean = true

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    spectrumLevels = if (isPlaying) it.spectrumLevels else List(28) { 0.06f }
                )
            }
            val current = _state.value.currentTrack
            if (current != null) {
                PlaybackService.startOrUpdate(context, current.title, current.artist, isPlaying)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            if (playbackState == Player.STATE_READY) {
                val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                    ?: _state.value.currentTrack?.durationMs
                    ?: 1000L
                _state.update { it.copy(durationMs = dur, errorMessage = null) }
                if (player.audioSessionId > 0) {
                    onAudioSessionChanged(player.audioSessionId)
                }
            } else if (playbackState == Player.STATE_ENDED) {
                PlaybackService.stop(context)
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId > 0) {
                onAudioSessionChanged(audioSessionId)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId ?: return
            val match = queue.firstOrNull { it.id == id } ?: return
            _state.update {
                it.copy(
                    currentTrack = match,
                    durationMs = match.durationMs.coerceAtLeast(1000L),
                    positionMs = 0L,
                    errorMessage = null
                )
            }
            PlaybackService.startOrUpdate(context, match.title, match.artist, _state.value.isPlaying)
        }

        override fun onTracksChanged(tracks: Tracks) {
            for (group in tracks.groups) {
                if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                    for (i in 0 until group.length) {
                        if (group.isTrackSelected(i)) {
                            val fmt = group.getTrackFormat(i)
                            val bitDepth = when (fmt.pcmEncoding) {
                                C.ENCODING_PCM_FLOAT -> "32-BIT FLOAT"
                                C.ENCODING_PCM_32BIT -> "32-BIT"
                                C.ENCODING_PCM_24BIT -> "24-BIT"
                                C.ENCODING_PCM_24BIT_BIG_ENDIAN -> "24-BIT"
                                C.ENCODING_PCM_16BIT -> "16-BIT"
                                else -> ""
                            }
                            _state.update { cur ->
                                cur.copy(
                                    liveSampleRateHz = if (fmt.sampleRate > 0) fmt.sampleRate else cur.liveSampleRateHz,
                                    liveChannelCount = if (fmt.channelCount > 0) fmt.channelCount else cur.liveChannelCount,
                                    liveBitrateKbps = if (fmt.bitrate > 0) fmt.bitrate / 1000 else cur.liveBitrateKbps,
                                    liveBitDepthLabel = bitDepth.ifBlank { cur.liveBitDepthLabel },
                                    liveCodecLabel = resolveCodecLabel(fmt.sampleMimeType, fmt.codecs)
                                )
                            }
                            return
                        }
                    }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = "Formato o archivo no compatible con los decodificadores de este dispositivo (${error.errorCodeName})."
                )
            }
            PlaybackService.stop(context)
        }
    }

    init {
        createPlayer(preferFloatOutput)
        startProgressLoop()
    }

    private fun createPlayer(floatOutput: Boolean) {
        val oldPos = exoPlayer?.currentPosition ?: 0L
        val oldTrack = _state.value.currentTrack
        val wasPlaying = exoPlayer?.isPlaying ?: false

        exoPlayer?.removeListener(playerListener)
        exoPlayer?.release()

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(floatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.repeatMode = toExoRepeatMode(_state.value.repeatMode)
        player.shuffleModeEnabled = _state.value.shuffleEnabled
        player.addListener(playerListener)
        exoPlayer = player

        if (queue.isNotEmpty() && oldTrack != null) {
            val idx = queue.indexOfFirst { it.id == oldTrack.id }.coerceAtLeast(0)
            player.setMediaItems(queue.map { it.toMediaItem() }, idx, oldPos)
            player.prepare()
            player.playWhenReady = wasPlaying
        }
    }

    fun updateQueue(tracks: List<TrackItem>) {
        queue = tracks
    }

    fun setPreferFloatOutput(enabled: Boolean) {
        if (preferFloatOutput == enabled) return
        preferFloatOutput = enabled
        createPlayer(enabled)
    }

    fun playTrack(track: TrackItem, queueOverride: List<TrackItem>? = null) {
        if (queueOverride != null) {
            queue = queueOverride
        }
        val activeQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
        queue = activeQueue
        val startIndex = activeQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        val player = exoPlayer ?: run {
            createPlayer(preferFloatOutput)
            exoPlayer ?: return
        }

        _state.update {
            it.copy(
                currentTrack = track,
                isPlaying = true,
                positionMs = 0L,
                durationMs = track.durationMs.coerceAtLeast(1000L),
                liveSampleRateHz = track.sampleRateHz,
                liveBitDepthLabel = track.bitDepthLabel,
                liveChannelCount = track.channelCount,
                liveBitrateKbps = track.bitrateKbps,
                liveCodecLabel = track.formatLabel,
                errorMessage = null
            )
        }

        player.setMediaItems(activeQueue.map { it.toMediaItem() }, startIndex, 0L)
        player.prepare()
        player.play()
        PlaybackService.startOrUpdate(context, track.title, track.artist, true)
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (_state.value.currentTrack == null) {
            val first = queue.firstOrNull() ?: return
            playTrack(first)
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val target = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun next() {
        val player = exoPlayer ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.play()
        } else if (queue.isNotEmpty()) {
            player.seekTo(0, 0L)
            player.play()
        }
    }

    fun previous() {
        val player = exoPlayer ?: return
        if (player.currentPosition > 4000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
            player.play()
        } else {
            player.seekTo(0L)
        }
    }

    fun toggleShuffle(): Boolean {
        val next = !_state.value.shuffleEnabled
        exoPlayer?.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
        return next
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        exoPlayer?.repeatMode = toExoRepeatMode(next)
        _state.update { it.copy(repeatMode = next) }
    }

    fun stopAll() {
        exoPlayer?.stop()
        _state.update {
            it.copy(
                currentTrack = null,
                isPlaying = false,
                positionMs = 0L,
                spectrumLevels = List(28) { 0.06f }
            )
        }
        PlaybackService.stop(context)
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var tick = 0f
            while (isActive) {
                val player = exoPlayer
                if (player != null && player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                        ?: _state.value.durationMs
                    tick += 0.14f
                    val hiRes = _state.value.currentTrack?.isHiRes == true
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur.coerceAtLeast(1000L),
                            spectrumLevels = harmonicSpectrumForPlayback(tick, hiRes)
                        )
                    }
                }
                delay(65L)
            }
        }
    }

    private fun harmonicSpectrumForPlayback(t: Float, hiRes: Boolean): List<Float> {
        val bins = 28
        val topTilt = if (hiRes) 0.94f else 0.76f
        return List(bins) { idx ->
            val x = idx.toFloat() / (bins - 1)
            val bass = (1f - x * 0.68f) * (0.55f + 0.45f * abs(sin((t * 1.9f + idx * 0.2f).toDouble())).toFloat())
            val mid = (0.5f + 0.5f * sin((t * 2.7f + idx * 0.55f).toDouble()).toFloat()) * 0.7f
            val air = (x * topTilt) * (0.4f + 0.6f * abs(sin((t * 3.8f + idx * 0.85f).toDouble())).toFloat())
            (bass * 0.55f + mid * 0.30f + air * 0.28f).coerceIn(0.08f, 0.96f)
        }
    }

    private fun toExoRepeatMode(mode: RepeatMode): Int = when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun TrackItem.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(uriString))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .build()
            )
            .build()

    private fun resolveCodecLabel(mime: String?, codecs: String?): String {
        val m = mime?.lowercase() ?: ""
        return when {
            m.contains("flac") -> "FLAC"
            m.contains("alac") -> "ALAC"
            m.contains("opus") -> "OPUS"
            m.contains("vorbis") -> "VORBIS"
            m.contains("ac3") && m.contains("e") -> "E-AC-3"
            m.contains("ac3") -> "AC-3"
            m.contains("mp4a") || m.contains("aac") -> "AAC"
            m.contains("mpeg") -> "MP3"
            m.contains("raw") -> "PCM"
            m.contains("amr") -> "AMR"
            !codecs.isNullOrBlank() -> codecs.uppercase()
            else -> ""
        }
    }

    fun release() {
        progressJob?.cancel()
        progressJob = null
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.release()
        exoPlayer = null
    }
}
