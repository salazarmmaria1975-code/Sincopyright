package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BluetoothAudioState
import com.example.model.PlaybackUiState
import com.example.model.RepeatMode
import com.example.model.TrackItem
import com.example.model.formatTimeMs
import com.example.ui.components.AnimatedCircleIconButton
import com.example.ui.components.AnimatedPlayPauseButton
import com.example.ui.components.CoverArtwork
import com.example.ui.components.HiResBadge
import com.example.ui.components.LiveDotIndicator
import com.example.ui.components.OutputStatusPill
import com.example.ui.components.SpectrumVisualizer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    playback: PlaybackUiState,
    btState: BluetoothAudioState,
    userTracks: List<TrackItem>,
    smoothAnimations: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (TrackItem) -> Unit,
    onSelectQueueTrack: (TrackItem) -> Unit,
    onOpenBluetooth: () -> Unit,
    onOpenEq: () -> Unit,
    onDismissError: () -> Unit,
    bottomContentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val activeTrack = playback.currentTrack
    val liveFavorite = remember(activeTrack, userTracks) {
        if (activeTrack == null) false
        else userTracks.firstOrNull { it.id == activeTrack.id }?.isFavorite ?: activeTrack.isFavorite
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    var showQueueSheet by remember { mutableStateOf(false) }

    val durationMs = playback.durationMs.coerceAtLeast(1L)
    val sliderPos = if (isScrubbing) scrubValue else (playback.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    val liveSr = if (playback.liveSampleRateHz > 0) playback.liveSampleRateHz
    else activeTrack?.sampleRateHz ?: btState.hardwareSampleRateHz
    val liveBr = if (playback.liveBitrateKbps > 0) playback.liveBitrateKbps
    else activeTrack?.bitrateKbps ?: 0
    val liveCodec = playback.liveCodecLabel.ifBlank { activeTrack?.formatLabel ?: "—" }
    val liveBits = playback.liveBitDepthLabel.ifBlank { activeTrack?.bitDepthLabel ?: "—" }
    val liveCh = if (playback.liveChannelCount > 2) "${playback.liveChannelCount} ch"
    else if (playback.liveChannelCount == 1) "Mono"
    else "Estéreo"

    val spotlightColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                // Lightweight GPU radial spotlight (zero lag on mid-range & high-end phones)
                if (smoothAnimations) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                spotlightColor.copy(alpha = if (playback.isPlaying) 0.14f else 0.06f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.30f),
                            radius = size.width * 0.72f
                        )
                    )
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with Output pill + Queue & EQ visible animated buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutputStatusPill(btState = btState, onClick = onOpenBluetooth)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimatedCircleIconButton(
                        icon = Icons.Rounded.QueueMusic,
                        contentDescription = "Ver cola de reproducción",
                        onClick = { showQueueSheet = true },
                        modifier = Modifier.testTag("player_queue_button")
                    )
                    AnimatedCircleIconButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Abrir ecualizador",
                        onClick = onOpenEq,
                        modifier = Modifier.testTag("player_open_eq_button")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Flagship Live Playback Status Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                LiveDotIndicator(isActive = playback.isPlaying && smoothAnimations)
                Text(
                    text = if (playback.isPlaying) "REPRODUCIENDO EN HI-RES" else "EN ESPERA · LISTO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(14.dp))

            // Flagship Artwork with razor-sharp white frame
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .border(
                        1.4.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = if (playback.isPlaying) 0.9f else 0.35f),
                        RoundedCornerShape(28.dp)
                    )
            ) {
                CoverArtwork(
                    coverPath = activeTrack?.coverPath,
                    contentDescription = activeTrack?.title ?: "Portada de reproducción",
                    cornerRadius = 28.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.height(16.dp))

            // Live Monochrome Spectrum Analyzer
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                SpectrumVisualizer(
                    levels = playback.spectrumLevels,
                    isPlaying = playback.isPlaying,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            // Title + Animated Favorite Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeTrack?.title ?: "Añade tu música en Biblioteca",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = activeTrack?.let { "${it.artist} · ${it.album}" }
                            ?: "Compatible con FLAC, WAV, ALAC, OPUS, OGG, M4A y MP3",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeTrack != null) {
                    Spacer(Modifier.width(8.dp))
                    AnimatedCircleIconButton(
                        icon = if (liveFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (liveFavorite) "Quitar de favoritas" else "Marcar favorita",
                        onClick = { onToggleFavorite(activeTrack) },
                        isActive = liveFavorite,
                        modifier = Modifier.testTag("player_favorite_button")
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Real Decoded Stream Telemetry Ribbon
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    TelemetryChip(
                        label = "CÓDEC",
                        value = liveCodec,
                        highlight = activeTrack?.isHiRes == true || activeTrack?.isLossless == true
                    )
                }
                item {
                    TelemetryChip(
                        label = "MUESTREO",
                        value = "${(liveSr / 1000f).let { if (it % 1f == 0f) "${it.toInt()}" else String.format(java.util.Locale.US, "%.1f", it) }} kHz",
                        highlight = liveSr > 48_000
                    )
                }
                if (liveBits != "—") {
                    item {
                        TelemetryChip(
                            label = "PCM",
                            value = liveBits,
                            highlight = liveBits.contains("24") || liveBits.contains("32")
                        )
                    }
                }
                if (liveBr > 0) {
                    item {
                        TelemetryChip(
                            label = "BITRATE",
                            value = "$liveBr kbps",
                            highlight = liveBr >= 900
                        )
                    }
                }
                item {
                    TelemetryChip(
                        label = "CANALES",
                        value = liveCh,
                        highlight = playback.liveChannelCount > 2
                    )
                }
                item {
                    TelemetryChip(
                        label = "SALIDA",
                        value = btState.outputTypeLabel,
                        highlight = btState.isBluetooth || btState.isUsbDac
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Scrubber
            Slider(
                value = sliderPos,
                onValueChange = {
                    isScrubbing = true
                    scrubValue = it
                },
                onValueChangeFinished = {
                    onSeekTo((scrubValue * durationMs).toLong())
                    isScrubbing = false
                },
                enabled = activeTrack != null,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("player_seek_slider")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTimeMs(if (isScrubbing) (scrubValue * durationMs).toLong() else playback.positionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatTimeMs(playback.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(14.dp))

            // Flagship Animated Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedCircleIconButton(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Reproducción aleatoria",
                    onClick = onToggleShuffle,
                    isActive = playback.shuffleEnabled,
                    buttonSize = 48.dp,
                    iconSize = 22.dp,
                    modifier = Modifier.testTag("player_shuffle_button")
                )
                AnimatedCircleIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Pista anterior",
                    onClick = onPrevious,
                    buttonSize = 58.dp,
                    iconSize = 32.dp,
                    modifier = Modifier.testTag("player_prev_button")
                )
                AnimatedPlayPauseButton(
                    isPlaying = playback.isPlaying,
                    onClick = onTogglePlayPause,
                    size = 78.dp,
                    iconSize = 42.dp,
                    smoothAnimations = smoothAnimations,
                    modifier = Modifier.testTag("player_play_pause_button")
                )
                AnimatedCircleIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Siguiente pista",
                    onClick = onNext,
                    buttonSize = 58.dp,
                    iconSize = 32.dp,
                    modifier = Modifier.testTag("player_next_button")
                )
                AnimatedCircleIconButton(
                    icon = if (playback.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Modo de repetición",
                    onClick = onCycleRepeat,
                    isActive = playback.repeatMode != RepeatMode.OFF,
                    buttonSize = 48.dp,
                    iconSize = 22.dp,
                    modifier = Modifier.testTag("player_repeat_button")
                )
            }

            if (playback.errorMessage != null) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = onDismissError,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = playback.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cola de Reproducción",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    HiResBadge(label = "${userTracks.size} PISTAS", isAmber = true)
                }
                Spacer(Modifier.height(12.dp))
                if (userTracks.isEmpty()) {
                    Text(
                        text = "Aún no hay canciones en la cola. Añade archivos desde Biblioteca.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        items(userTracks, key = { it.id }) { item ->
                            val isCurrent = item.id == activeTrack?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable {
                                        onSelectQueueTrack(item)
                                        showQueueSheet = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CoverArtwork(
                                    coverPath = item.coverPath,
                                    contentDescription = item.title,
                                    modifier = Modifier.size(42.dp),
                                    cornerRadius = 8.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.artist} · ${item.formatLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = "Actual",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    label: String,
    value: String,
    highlight: Boolean
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.border(
            1.dp,
            if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            RoundedCornerShape(10.dp)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f)
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
            )
        }
    }
}
