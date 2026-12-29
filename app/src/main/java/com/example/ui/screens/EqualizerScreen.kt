package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AudioEngineState
import com.example.model.EqBandState
import com.example.model.EqPreset
import com.example.model.EqPresets
import com.example.ui.components.AnimatedCircleIconButton
import com.example.ui.components.HiResBadge
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    engineState: AudioEngineState,
    onToggleDsp: (Boolean) -> Unit,
    onApplyPreset: (EqPreset) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onLoudnessChange: (Int) -> Unit,
    onToggleFloatOutput: (Boolean) -> Unit,
    onToggleSmoothAnimations: (Boolean) -> Unit,
    bottomContentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Master DSP Switch
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ecualizador DSP",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (engineState.hardwareEqAvailable)
                            "Enlazado al procesador de audio hardware"
                        else
                            "Listo · se vincula automáticamente al reproducir",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (engineState.hardwareEqAvailable)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = engineState.dspEnabled,
                    onCheckedChange = onToggleDsp,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        uncheckedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.testTag("dsp_master_switch")
                )
            }
        }

        // High-Contrast Presets Row
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EqPresets.all, key = { it.id }) { preset ->
                    val selected = engineState.activePresetId == preset.id
                    FilterChip(
                        selected = selected,
                        onClick = { onApplyPreset(preset) },
                        label = { Text(preset.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.outline,
                            selectedBorderColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("eq_preset_${preset.id}")
                    )
                }
            }
            val currentPreset = EqPresets.all.firstOrNull { it.id == engineState.activePresetId }
            Spacer(Modifier.height(4.dp))
            Text(
                text = currentPreset?.subtitle ?: "Curva personalizada por el usuario",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Monochrome Frequency Response Curve Preview
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Curva de Respuesta",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            HiResBadge(
                                label = "${engineState.eqBands.size} BANDAS",
                                isAmber = engineState.dspEnabled
                            )
                        }
                        AnimatedCircleIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Restablecer a plana",
                            onClick = { onApplyPreset(EqPresets.Flat) },
                            iconSize = 20.dp,
                            modifier = Modifier.testTag("eq_reset_flat_button")
                        )
                    }

                    EqCurveCanvas(
                        bands = engineState.eqBands,
                        enabled = engineState.dspEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .padding(vertical = 8.dp)
                    )

                    Spacer(Modifier.height(8.dp))

                    engineState.eqBands.forEach { band ->
                        EqBandRow(
                            band = band,
                            enabled = engineState.dspEnabled,
                            onValueChange = { onBandChange(band.index, it) }
                        )
                    }
                }
            }
        }

        // Spatial & Dynamics Effects Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Escena y Dinámica",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    DspEffectSlider(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Refuerzo de Sub-Graves",
                        valueLabel = "${engineState.bassBoostStrength / 10}%",
                        value = engineState.bassBoostStrength / 1000f,
                        enabled = engineState.dspEnabled,
                        onChange = { onBassChange((it * 1000f).roundToInt()) },
                        tag = "slider_bass_boost"
                    )

                    DspEffectSlider(
                        icon = Icons.Rounded.SpatialAudio,
                        title = "Espacialización Estéreo",
                        valueLabel = "${engineState.virtualizerStrength / 10}%",
                        value = engineState.virtualizerStrength / 1000f,
                        enabled = engineState.dspEnabled,
                        onChange = { onVirtualizerChange((it * 1000f).roundToInt()) },
                        tag = "slider_virtualizer"
                    )

                    DspEffectSlider(
                        icon = Icons.Rounded.VolumeUp,
                        title = "Preamplificador (Loudness)",
                        valueLabel = String.format(java.util.Locale.US, "+%.1f dB", engineState.loudnessGainMb / 100f),
                        value = engineState.loudnessGainMb / 1200f,
                        enabled = engineState.dspEnabled,
                        onChange = { onLoudnessChange((it * 1200f).roundToInt()) },
                        tag = "slider_loudness"
                    )
                }
            }
        }

        // Output Precision & Performance Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Salida PCM 32-bit Float",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mayor rango dinámico en el motor de audio Media3 ExoPlayer",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = engineState.preferFloatOutput,
                            onCheckedChange = onToggleFloatOutput,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                uncheckedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.testTag("switch_float_output")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Animaciones fluidas (Gama Alta / Media)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Desactívalo si buscas máximo ahorro de batería en gama media",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = engineState.smoothAnimations,
                            onCheckedChange = onToggleSmoothAnimations,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                uncheckedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.testTag("switch_smooth_animations")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EqBandRow(
    band: EqBandState,
    enabled: Boolean,
    onValueChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = band.freqLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp)
        )
        Slider(
            value = band.levelMb.toFloat(),
            valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
            enabled = enabled,
            onValueChange = { onValueChange(it.roundToInt()) },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("eq_band_${band.index}")
        )
        Text(
            text = String.format(java.util.Locale.US, "%+.1f", band.gainDb),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled && band.levelMb != 0) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(46.dp)
        )
    }
}

@Composable
private fun DspEffectSlider(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    valueLabel: String,
    value: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    tag: String
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
    }
}

@Composable
private fun EqCurveCanvas(
    bands: List<EqBandState>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val white = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 14.dp)) {
            val midY = size.height / 2f
            drawLine(grid, Offset(0f, 0f), Offset(size.width, 0f), 1f)
            drawLine(grid.copy(alpha = 0.9f), Offset(0f, midY), Offset(size.width, midY), 1.5f)
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1f)

            if (bands.isEmpty()) return@Canvas
            val pts = bands.mapIndexed { idx, band ->
                val x = if (bands.size == 1) size.width / 2f else (idx.toFloat() / (bands.size - 1)) * size.width
                val range = maxOf(1, band.maxLevelMb - band.minLevelMb).toFloat()
                val norm = ((band.levelMb - band.minLevelMb) / range).coerceIn(0f, 1f)
                val y = size.height * (1f - norm)
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 0 until pts.lastIndex) {
                    val cX = (pts[i].x + pts[i + 1].x) / 2f
                    cubicTo(cX, pts[i].y, cX, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(pts.last().x, midY)
                lineTo(pts.first().x, midY)
                close()
            }

            val activeColor = if (enabled) white else grid

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(activeColor.copy(alpha = 0.22f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = activeColor,
                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            )
            pts.forEach { pt ->
                drawCircle(color = activeColor, radius = 5.dp.toPx(), center = pt)
                if (enabled) {
                    drawCircle(color = Color.Black, radius = 2.dp.toPx(), center = pt)
                }
            }
        }
    }
}
