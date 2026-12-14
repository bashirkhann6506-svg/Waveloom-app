package com.waveloom.studio.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waveloom.studio.R
import com.waveloom.studio.core.audio.AudioPlayerController
import com.waveloom.studio.ui.theme.WaveLoomColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun Stage1AudioScreen(controller: AudioPlayerController) {
    val playbackState by controller.playbackState.collectAsStateWithLifecycle()
    val spectrumSettings by controller.spectrumSettings.collectAsStateWithLifecycle()
    val beatSettings by controller.beatSettings.collectAsStateWithLifecycle()
    val analysisFrame by controller.analysisFrame.collectAsStateWithLifecycle()

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            controller.loadSong(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WaveLoomColors.CanvasBg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Brand Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_waveloom_logo),
                    contentDescription = "WaveLoom Logo",
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Column {
                    Text(
                        text = "WaveLoom",
                        style = MaterialTheme.typography.titleLarge,
                        color = WaveLoomColors.TextPrimary
                    )
                    Text(
                        text = "STAGE 1 · AUDIO & FFT ENGINE",
                        style = MaterialTheme.typography.labelMedium,
                        color = WaveLoomColors.CyanAccent
                    )
                }
            }

            Button(
                onClick = { audioPicker.launch(arrayOf("audio/*")) },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WaveLoomColors.CyanAccent,
                    contentColor = Color(0xFF041318)
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.AudioFile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pick Song", style = MaterialTheme.typography.titleMedium)
            }
        }

        // Player & Seekbar Card
        StudioCard {
            val track = playbackState.track
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(WaveLoomColors.SurfaceElevated)
                        .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (track.albumArt != null) {
                        Image(
                            bitmap = track.albumArt.asImageBitmap(),
                            contentDescription = "Album Cover",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = WaveLoomColors.CyanAccent
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = WaveLoomColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaveLoomColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${playbackState.sampleRateHz} Hz · Offline PCM Tap",
                        style = MaterialTheme.typography.labelMedium,
                        color = WaveLoomColors.TextSecondary
                    )
                }

                FilledIconButton(
                    onClick = { controller.togglePlayPause() },
                    enabled = track.uri != null,
                    shape = RoundedCornerShape(10.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = WaveLoomColors.SurfaceElevated,
                        contentColor = WaveLoomColors.CyanAccent
                    ),
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) {
                            Icons.Rounded.Pause
                        } else {
                            Icons.Rounded.PlayArrow
                        },
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val durationMs = playbackState.durationMs.coerceAtLeast(1L)
            var isScrubbing by remember { mutableStateOf(false) }
            var scrubFraction by remember { mutableFloatStateOf(0f) }

            val sliderFraction = if (isScrubbing) {
                scrubFraction
            } else {
                (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            }

            Slider(
                value = sliderFraction,
                onValueChange = { value ->
                    isScrubbing = true
                    scrubFraction = value
                },
                onValueChangeFinished = {
                    val targetMs = (scrubFraction * durationMs).toLong()
                    controller.seekTo(targetMs)
                    isScrubbing = false
                },
                enabled = track.uri != null,
                colors = SliderDefaults.colors(
                    thumbColor = WaveLoomColors.CyanAccent,
                    activeTrackColor = WaveLoomColors.CyanAccent,
                    inactiveTrackColor = WaveLoomColors.Border
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val shownMs = if (isScrubbing) (scrubFraction * durationMs).toLong() else playbackState.positionMs
                Text(
                    text = formatTimeMs(shownMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaveLoomColors.TextSecondary
                )
                Text(
                    text = formatTimeMs(playbackState.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaveLoomColors.TextSecondary
                )
            }
        }

        // Live Spectrum + Independent Beat Monitor
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE SPECTRUM (${spectrumSettings.sampleCount} BARS)",
                    style = MaterialTheme.typography.labelMedium,
                    color = WaveLoomColors.TextSecondary
                )

                // Independent Beat Indicator
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val beatAlpha = (0.2f + analysisFrame.beatEnvelope * 0.8f).coerceIn(0.2f, 1f)
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(WaveLoomColors.CoralBeat.copy(alpha = beatAlpha))
                    )
                    Text(
                        text = "BEAT ${(analysisFrame.beatEnvelope * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (analysisFrame.beatEnvelope > 0.35f) {
                            WaveLoomColors.CoralBeat
                        } else {
                            WaveLoomColors.TextSecondary
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(WaveLoomColors.CanvasBg)
                    .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                val bars = analysisFrame.spectrum
                if (bars.isEmpty()) return@Canvas
                val barSlot = size.width / bars.size
                val barWidth = (barSlot * 0.72f).coerceAtLeast(1f)
                val gap = (barSlot - barWidth) * 0.5f

                val brush = Brush.verticalGradient(
                    colors = listOf(WaveLoomColors.CyanAccent, WaveLoomColors.VioletAccent)
                )

                for (i in bars.indices) {
                    val v = bars[i].coerceIn(0f, 1f)
                    val barHeight = (v * size.height).coerceAtLeast(2f)
                    val x = i * barSlot + gap
                    val y = size.height - barHeight
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Beat Band Energy vs Dynamic Threshold Meter
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(WaveLoomColors.CanvasBg)
                    .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(4.dp))
            ) {
                val scale = 8f
                val energyFrac = (analysisFrame.beatBandEnergy * scale).coerceIn(0f, 1f)
                val threshFrac = (analysisFrame.beatThreshold * scale).coerceIn(0f, 1f)

                drawRect(
                    color = WaveLoomColors.CoralBeat.copy(alpha = 0.85f),
                    size = Size(size.width * energyFrac, size.height)
                )
                val markerX = size.width * threshFrac
                drawLine(
                    color = Color.White,
                    start = Offset(markerX, 0f),
                    end = Offset(markerX, size.height),
                    strokeWidth = 3f
                )
            }
        }

        // Spectrum Settings Card
        StudioCard {
            Text(
                text = "SPECTRUM SETTINGS",
                style = MaterialTheme.typography.labelMedium,
                color = WaveLoomColors.CyanAccent
            )
            Spacer(modifier = Modifier.height(8.dp))

            LabeledSlider(
                label = "Sample Count",
                valueText = "${spectrumSettings.sampleCount}",
                value = spectrumSettings.sampleCount.toFloat(),
                range = 8f..512f,
                onValueChange = { v ->
                    controller.updateSpectrumSettings { it.copy(sampleCount = v.roundToInt()) }
                }
            )

            LabeledSlider(
                label = "Min Frequency",
                valueText = "${spectrumSettings.minHz.roundToInt()} Hz",
                value = spectrumSettings.minHz,
                range = 20f..5000f,
                onValueChange = { v ->
                    controller.updateSpectrumSettings {
                        val clampedMax = maxOf(it.maxHz, v + 50f)
                        it.copy(minHz = v, maxHz = clampedMax)
                    }
                }
            )

            LabeledSlider(
                label = "Max Frequency",
                valueText = "${spectrumSettings.maxHz.roundToInt()} Hz",
                value = spectrumSettings.maxHz,
                range = 200f..20000f,
                onValueChange = { v ->
                    controller.updateSpectrumSettings {
                        val clampedMin = minOf(it.minHz, v - 50f).coerceAtLeast(20f)
                        it.copy(minHz = clampedMin, maxHz = v)
                    }
                }
            )

            LabeledSlider(
                label = "Smoothing",
                valueText = "${(spectrumSettings.smoothing * 100).roundToInt()}%",
                value = spectrumSettings.smoothing,
                range = 0f..0.95f,
                onValueChange = { v ->
                    controller.updateSpectrumSettings { it.copy(smoothing = v) }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ToggleRow(
                    label = "Mirror",
                    checked = spectrumSettings.mirror,
                    onCheckedChange = { checked ->
                        controller.updateSpectrumSettings { it.copy(mirror = checked) }
                    },
                    modifier = Modifier.weight(1f)
                )
                ToggleRow(
                    label = "Flip",
                    checked = spectrumSettings.flip,
                    onCheckedChange = { checked ->
                        controller.updateSpectrumSettings { it.copy(flip = checked) }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Independent Beat Detector Card
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BEAT DETECTOR (INDEPENDENT)",
                    style = MaterialTheme.typography.labelMedium,
                    color = WaveLoomColors.CoralBeat
                )
                Switch(
                    checked = beatSettings.enabled,
                    onCheckedChange = { enabled ->
                        controller.updateBeatSettings { it.copy(enabled = enabled) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = WaveLoomColors.CoralBeat
                    )
                )
            }

            LabeledSlider(
                label = "Beat Min Hz",
                valueText = "${beatSettings.minHz.roundToInt()} Hz",
                value = beatSettings.minHz,
                range = 20f..4000f,
                accentColor = WaveLoomColors.CoralBeat,
                onValueChange = { v ->
                    controller.updateBeatSettings {
                        val clampedMax = maxOf(it.maxHz, v + 20f)
                        it.copy(minHz = v, maxHz = clampedMax)
                    }
                }
            )

            LabeledSlider(
                label = "Beat Max Hz",
                valueText = "${beatSettings.maxHz.roundToInt()} Hz",
                value = beatSettings.maxHz,
                range = 60f..10000f,
                accentColor = WaveLoomColors.CoralBeat,
                onValueChange = { v ->
                    controller.updateBeatSettings {
                        val clampedMin = minOf(it.minHz, v - 20f).coerceAtLeast(20f)
                        it.copy(minHz = clampedMin, maxHz = v)
                    }
                }
            )

            LabeledSlider(
                label = "Sensitivity",
                valueText = "${(beatSettings.sensitivity * 100).roundToInt()}%",
                value = beatSettings.sensitivity,
                range = 0.05f..1.0f,
                accentColor = WaveLoomColors.CoralBeat,
                onValueChange = { v ->
                    controller.updateBeatSettings { it.copy(sensitivity = v) }
                }
            )
        }
    }
}

@Composable
private fun StudioCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = WaveLoomColors.Surface,
        border = BorderStroke(1.dp, WaveLoomColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color = WaveLoomColors.CyanAccent,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = WaveLoomColors.TextPrimary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = WaveLoomColors.Border
            )
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WaveLoomColors.SurfaceElevated)
            .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = WaveLoomColors.TextPrimary
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF041318),
                checkedTrackColor = WaveLoomColors.CyanAccent
            )
        )
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
