package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.BluetoothAudioState
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import java.io.File

@Composable
fun monochromeColorFilter(): ColorFilter {
    return remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
}

@Composable
fun CoverArtwork(
    coverPath: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp
) {
    val hasLocalArt = !coverPath.isNullOrBlank() && File(coverPath).exists()
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_album_placeholder_1798561821296)
    } else {
        null
    }
    val model: Any = if (hasLocalArt) {
        File(coverPath)
    } else {
        R.drawable.img_album_placeholder_1798561821296
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            colorFilter = if (!hasLocalArt) monochromeColorFilter() else null,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun HiResBadge(
    label: String,
    isAmber: Boolean = true,
    isCyan: Boolean = false,
    isGreen: Boolean = false,
    modifier: Modifier = Modifier
) {
    val inverted = isAmber || isGreen
    val bg = if (inverted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (inverted) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onBackground
    }
    val borderColor = if (inverted || isCyan) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.9.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun OutputStatusPill(
    btState: BluetoothAudioState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "pill_scale"
    )

    val isExternal = btState.isBluetooth || btState.isUsbDac || btState.isWired
    val icon = when {
        btState.isBluetooth -> Icons.Rounded.BluetoothAudio
        btState.isUsbDac -> Icons.Rounded.Usb
        btState.isWired -> Icons.Rounded.Headphones
        else -> Icons.Rounded.Speaker
    }

    Surface(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag("output_status_pill"),
        color = if (isExternal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .border(
                    1.dp,
                    if (isExternal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(50)
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isExternal) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
            )
            Icon(
                imageVector = icon,
                contentDescription = btState.outputTypeLabel,
                tint = if (isExternal) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = btState.activeOutputName,
                style = MaterialTheme.typography.labelMedium,
                color = if (isExternal) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SpectrumVisualizer(
    levels: List<Float>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val white = MaterialTheme.colorScheme.primary
    val silver = MaterialTheme.colorScheme.onSurfaceVariant
    val muted = MaterialTheme.colorScheme.outline

    Canvas(modifier = modifier) {
        val count = levels.size.coerceAtLeast(1)
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val maxH = size.height

        for (i in 0 until count) {
            val amp = levels[i].coerceIn(0.05f, 1f)
            val barH = maxH * (if (isPlaying) amp else 0.08f)
            val x = i * (barWidth + gap)
            val y = maxH - barH

            val barBrush = if (isPlaying) {
                Brush.verticalGradient(
                    colors = listOf(white, silver.copy(alpha = 0.28f)),
                    startY = y,
                    endY = maxH
                )
            } else {
                Brush.verticalGradient(listOf(muted, muted.copy(alpha = 0.25f)))
            }

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )

            if (isPlaying && amp > 0.2f) {
                drawCircle(
                    color = white,
                    radius = (barWidth * 0.42f).coerceAtMost(3.5f),
                    center = Offset(x + barWidth / 2f, (y - 5f).coerceAtLeast(3f))
                )
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    playback: PlaybackUiState,
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track: TrackItem = playback.currentTrack ?: return
    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenPlayer)
            .testTag("mini_player_bar"),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoverArtwork(
                    coverPath = track.coverPath,
                    contentDescription = track.title,
                    modifier = Modifier.size(44.dp),
                    cornerRadius = 10.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = track.qualitySummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                AnimatedContent(
                    targetState = playback.isPlaying,
                    transitionSpec = {
                        (fadeIn(tween(120)) + scaleIn(initialScale = 0.7f))
                            .togetherWith(fadeOut(tween(100)) + scaleOut(targetScale = 0.7f))
                    },
                    label = "mini_play_icon"
                ) { playing ->
                    AnimatedCircleIconButton(
                        icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pausar" else "Reproducir",
                        onClick = onTogglePlay,
                        filled = true,
                        buttonSize = 48.dp,
                        iconSize = 24.dp,
                        modifier = Modifier.testTag("mini_play_pause_button")
                    )
                }
                Spacer(Modifier.width(4.dp))
                AnimatedCircleIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Siguiente pista",
                    onClick = onNext,
                    buttonSize = 48.dp,
                    iconSize = 22.dp,
                    modifier = Modifier.testTag("mini_next_button")
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            )
        }
    }
}
