package com.waveloom.studio.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waveloom.studio.R
import com.waveloom.studio.core.audio.AudioPlayerController
import com.waveloom.studio.core.model.AspectRatio
import com.waveloom.studio.core.model.DefaultTemplate
import com.waveloom.studio.core.model.EffectType
import com.waveloom.studio.core.model.ImageRole
import com.waveloom.studio.core.model.LayerNode
import com.waveloom.studio.core.model.ProjectState
import com.waveloom.studio.core.model.TextFont
import com.waveloom.studio.core.model.TextSource
import com.waveloom.studio.core.model.VisualizerStyle
import com.waveloom.studio.ui.components.GlPreviewSurface
import com.waveloom.studio.ui.theme.WaveLoomColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun Stage2PreviewScreen(controller: AudioPlayerController) {
    val context = LocalContext.current
    val playbackState by controller.playbackState.collectAsStateWithLifecycle()
    val analysisFrame by controller.analysisFrame.collectAsStateWithLifecycle()

    var project by remember { mutableStateOf(DefaultTemplate.create()) }
    var selectedLayerId by remember { mutableStateOf(project.layers.firstOrNull()?.id) }
    var imagePickTargetLayerId by remember { mutableStateOf<String?>(null) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) controller.loadSong(uri)
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetId = imagePickTargetLayerId
        if (uri != null && targetId != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            project = project.copy(
                layers = project.layers.map { layer ->
                    if (layer is LayerNode.ImageLayer && layer.id == targetId) {
                        layer.copy(imagePath = uri.toString(), useTrackArtwork = false)
                    } else layer
                }
            )
        }
    }

    fun updateLayer(updated: LayerNode) {
        project = project.copy(
            layers = project.layers.map { if (it.id == updated.id) updated else it }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WaveLoomColors.CanvasBg)
            .statusBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_waveloom_logo),
                    contentDescription = "WaveLoom",
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Column {
                    Text(
                        text = "WaveLoom",
                        style = MaterialTheme.typography.titleMedium,
                        color = WaveLoomColors.TextPrimary
                    )
                    Text(
                        text = "STAGE 2 · OPENGL ES PREVIEW",
                        style = MaterialTheme.typography.labelMedium,
                        color = WaveLoomColors.CyanAccent
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AspectRatio.entries.forEach { aspect ->
                    val selected = project.aspectRatio == aspect
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) WaveLoomColors.CyanAccent else WaveLoomColors.SurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (selected) WaveLoomColors.CyanAccent else WaveLoomColors.Border
                        ),
                        modifier = Modifier.clickable {
                            project = project.copy(aspectRatio = aspect)
                        }
                    ) {
                        Text(
                            text = aspect.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color(0xFF041318) else WaveLoomColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // OpenGL ES 3.0 Live Preview Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp)
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(10.dp))
        ) {
            GlPreviewSurface(
                project = project,
                analysis = analysisFrame,
                trackTitle = playbackState.track.title,
                trackArtist = playbackState.track.artist,
                trackAlbumArt = playbackState.track.albumArt,
                timeSec = playbackState.positionMs / 1000f,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Compact Transport Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledIconButton(
                onClick = { controller.togglePlayPause() },
                enabled = playbackState.track.uri != null,
                shape = RoundedCornerShape(8.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = WaveLoomColors.SurfaceElevated,
                    contentColor = WaveLoomColors.CyanAccent
                ),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause"
                )
            }

            val durationMs = playbackState.durationMs.coerceAtLeast(1L)
            var scrubbing by remember { mutableStateOf(false) }
            var scrubVal by remember { mutableFloatStateOf(0f) }
            val frac = if (scrubbing) scrubVal else (playbackState.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

            Slider(
                value = frac,
                onValueChange = {
                    scrubbing = true
                    scrubVal = it
                },
                onValueChangeFinished = {
                    controller.seekTo((scrubVal * durationMs).toLong())
                    scrubbing = false
                },
                enabled = playbackState.track.uri != null,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = WaveLoomColors.CyanAccent,
                    activeTrackColor = WaveLoomColors.CyanAccent,
                    inactiveTrackColor = WaveLoomColors.Border
                )
            )

            Text(
                text = formatMs(playbackState.positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = WaveLoomColors.TextSecondary
            )

            Button(
                onClick = { audioPicker.launch(arrayOf("audio/*")) },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WaveLoomColors.CyanAccent,
                    contentColor = Color(0xFF041318)
                ),
                modifier = Modifier.height(36.dp)
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Song", style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Layers List + Active Layer Inspector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Add Layer Row
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = WaveLoomColors.Surface,
                border = BorderStroke(1.dp, WaveLoomColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LAYERS (${project.layers.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = WaveLoomColors.CyanAccent
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AddChip("+ Image") {
                                val layer = LayerNode.ImageLayer(
                                    name = "Image ${project.layers.size + 1}",
                                    role = ImageRole.COVER,
                                    scale = 0.45f
                                )
                                project = project.copy(layers = project.layers + layer)
                                selectedLayerId = layer.id
                            }
                            AddChip("+ Vis") {
                                val layer = LayerNode.VisualizerLayer(
                                    name = "Visualizer ${project.layers.size + 1}",
                                    style = VisualizerStyle.ROUNDED_BARS,
                                    colorArgb = 0xFF00E5FF.toInt()
                                )
                                project = project.copy(layers = project.layers + layer)
                                selectedLayerId = layer.id
                            }
                            AddChip("+ Text") {
                                val layer = LayerNode.TextLayer(
                                    name = "Text ${project.layers.size + 1}",
                                    textSource = TextSource.CUSTOM,
                                    customText = "WaveLoom"
                                )
                                project = project.copy(layers = project.layers + layer)
                                selectedLayerId = layer.id
                            }
                            AddChip("+ Fx") {
                                val layer = LayerNode.EffectLayer(
                                    name = "Particles",
                                    effectType = EffectType.PARTICLES
                                )
                                project = project.copy(layers = project.layers + layer)
                                selectedLayerId = layer.id
                            }
                        }
                    }

                    project.layers.forEachIndexed { index, layer ->
                        val isSelected = layer.id == selectedLayerId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) WaveLoomColors.SurfaceElevated else WaveLoomColors.CanvasBg
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) WaveLoomColors.CyanAccent else WaveLoomColors.Border,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedLayerId = layer.id }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = layer.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (layer.visible) WaveLoomColors.TextPrimary else WaveLoomColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = layerTypeTag(layer),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WaveLoomColors.TextSecondary
                                )
                            }

                            IconButton(
                                onClick = { updateLayer(layer.copyVisible(!layer.visible)) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    contentDescription = "Toggle Visibility",
                                    tint = if (layer.visible) WaveLoomColors.CyanAccent else WaveLoomColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val mutable = project.layers.toMutableList()
                                        mutable[index] = mutable[index - 1].also { mutable[index - 1] = mutable[index] }
                                        project = project.copy(layers = mutable)
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                            }

                            IconButton(
                                onClick = {
                                    if (index < project.layers.lastIndex) {
                                        val mutable = project.layers.toMutableList()
                                        mutable[index] = mutable[index + 1].also { mutable[index + 1] = mutable[index] }
                                        project = project.copy(layers = mutable)
                                    }
                                },
                                enabled = index < project.layers.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                            }

                            IconButton(
                                onClick = {
                                    val remaining = project.layers.filterNot { it.id == layer.id }
                                    project = project.copy(layers = remaining)
                                    if (selectedLayerId == layer.id) {
                                        selectedLayerId = remaining.firstOrNull()?.id
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete Layer",
                                    tint = WaveLoomColors.CoralBeat,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Selected Layer Inspector
            val selectedLayer = project.layers.find { it.id == selectedLayerId }
            if (selectedLayer != null) {
                LayerInspectorCard(
                    layer = selectedLayer,
                    onUpdate = ::updateLayer,
                    onPickImage = { id ->
                        imagePickTargetLayerId = id
                        imagePicker.launch(arrayOf("image/*"))
                    }
                )
            }
        }
    }
}

@Composable
private fun LayerInspectorCard(
    layer: LayerNode,
    onUpdate: (LayerNode) -> Unit,
    onPickImage: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WaveLoomColors.Surface,
        border = BorderStroke(1.dp, WaveLoomColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "INSPECTOR · ${layer.name.uppercase()}",
                style = MaterialTheme.typography.labelMedium,
                color = WaveLoomColors.CyanAccent
            )

            InspectorSlider("Pos X", String.format(Locale.US, "%.2f", layer.x), layer.x, -1.2f..1.2f) {
                onUpdate(layer.copyTransform(x = it))
            }
            InspectorSlider("Pos Y", String.format(Locale.US, "%.2f", layer.y), layer.y, -1.2f..1.2f) {
                onUpdate(layer.copyTransform(y = it))
            }
            InspectorSlider("Scale", String.format(Locale.US, "%.2fx", layer.scale), layer.scale, 0.1f..2.5f) {
                onUpdate(layer.copyTransform(scale = it))
            }
            InspectorSlider("Rotation", "${layer.rotationDeg.roundToInt()}°", layer.rotationDeg, -180f..180f) {
                onUpdate(layer.copyTransform(rotationDeg = it))
            }

            when (layer) {
                is LayerNode.ImageLayer -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onPickImage(layer.id) },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Custom Image")
                        }
                        OutlinedButton(
                            onClick = { onUpdate(layer.copy(imagePath = null, useTrackArtwork = true)) },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Use Cover Art")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ImageRole.entries.forEach { role ->
                            ChoiceButton(role.name, layer.role == role) {
                                onUpdate(layer.copy(role = role))
                            }
                        }
                        ChoiceButton("Crop Fill", layer.cropToFill) {
                            onUpdate(layer.copy(cropToFill = !layer.cropToFill))
                        }
                    }

                    InspectorSlider("Blur", "${(layer.blur * 100).roundToInt()}%", layer.blur, 0f..1f) {
                        onUpdate(layer.copy(blur = it))
                    }
                    InspectorSlider("Brightness", "${(layer.brightness * 100).roundToInt()}%", layer.brightness, 0.1f..1.8f) {
                        onUpdate(layer.copy(brightness = it))
                    }

                    Text("BEAT REACTION", style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.CoralBeat)
                    val br = layer.beatReaction
                    BeatToggleSlider("Beat Zoom", br.zoomEnabled, br.zoomAmount, 0.01f..0.4f, br.zoomSpeed,
                        onToggle = { onUpdate(layer.copy(beatReaction = br.copy(zoomEnabled = it))) },
                        onAmount = { onUpdate(layer.copy(beatReaction = br.copy(zoomAmount = it))) },
                        onSpeed = { onUpdate(layer.copy(beatReaction = br.copy(zoomSpeed = it))) }
                    )
                    BeatToggleSlider("Beat Rotate", br.rotateEnabled, br.rotateAmount, 0.02f..1.0f, br.rotateSpeed,
                        onToggle = { onUpdate(layer.copy(beatReaction = br.copy(rotateEnabled = it))) },
                        onAmount = { onUpdate(layer.copy(beatReaction = br.copy(rotateAmount = it))) },
                        onSpeed = { onUpdate(layer.copy(beatReaction = br.copy(rotateSpeed = it))) }
                    )
                    BeatToggleSlider("Beat Shake", br.shakeEnabled, br.shakeAmount, 0.02f..1.0f, br.shakeSpeed,
                        onToggle = { onUpdate(layer.copy(beatReaction = br.copy(shakeEnabled = it))) },
                        onAmount = { onUpdate(layer.copy(beatReaction = br.copy(shakeAmount = it))) },
                        onSpeed = { onUpdate(layer.copy(beatReaction = br.copy(shakeSpeed = it))) }
                    )
                }

                is LayerNode.VisualizerLayer -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VisualizerStyle.entries.forEach { st ->
                            ChoiceButton(st.label, layer.style == st) {
                                onUpdate(layer.copy(style = st))
                            }
                        }
                    }
                    ColorPresetRow(selectedArgb = layer.colorArgb) { argb ->
                        onUpdate(layer.copy(colorArgb = argb))
                    }
                    InspectorSlider("Width", String.format(Locale.US, "%.2f", layer.width), layer.width, 0.15f..1.6f) {
                        onUpdate(layer.copy(width = it))
                    }
                    InspectorSlider("Height", String.format(Locale.US, "%.2f", layer.height), layer.height, 0.05f..1.0f) {
                        onUpdate(layer.copy(height = it))
                    }
                    InspectorSlider("Thickness", String.format(Locale.US, "%.2f", layer.thickness), layer.thickness, 0.1f..1.0f) {
                        onUpdate(layer.copy(thickness = it))
                    }
                    InspectorSlider("Softness", String.format(Locale.US, "%.2f", layer.softness), layer.softness, 0f..1f) {
                        onUpdate(layer.copy(softness = it))
                    }
                }

                is LayerNode.TextLayer -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextSource.entries.forEach { src ->
                            ChoiceButton(src.label, layer.textSource == src) {
                                onUpdate(layer.copy(textSource = src))
                            }
                        }
                    }
                    if (layer.textSource == TextSource.CUSTOM) {
                        OutlinedTextField(
                            value = layer.customText,
                            onValueChange = { onUpdate(layer.copy(customText = it)) },
                            label = { Text("Custom Text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextFont.entries.forEach { f ->
                            ChoiceButton(f.label, layer.font == f) {
                                onUpdate(layer.copy(font = f))
                            }
                        }
                    }
                    ColorPresetRow(selectedArgb = layer.colorArgb) { argb ->
                        onUpdate(layer.copy(colorArgb = argb))
                    }
                    InspectorSlider("Glow", "${(layer.glowRadius * 100).roundToInt()}%", layer.glowRadius, 0f..1f) {
                        onUpdate(layer.copy(glowRadius = it))
                    }
                }

                is LayerNode.EffectLayer -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EffectType.entries.forEach { fx ->
                            ChoiceButton(fx.label, layer.effectType == fx) {
                                onUpdate(layer.copy(effectType = fx, name = fx.label))
                            }
                        }
                    }
                    ColorPresetRow(selectedArgb = layer.colorArgb) { argb ->
                        onUpdate(layer.copy(colorArgb = argb))
                    }
                    InspectorSlider("Intensity", "${(layer.intensity * 100).roundToInt()}%", layer.intensity, 0f..1f) {
                        onUpdate(layer.copy(intensity = it))
                    }
                    InspectorSlider("Speed", String.format(Locale.US, "%.1fx", layer.speed), layer.speed, 0.2f..3.0f) {
                        onUpdate(layer.copy(speed = it))
                    }
                }
            }
        }
    }
}

@Composable
private fun BeatToggleSlider(
    title: String,
    enabled: Boolean,
    amount: Float,
    amountRange: ClosedFloatingPointRange<Float>,
    speed: Float,
    onToggle: (Boolean) -> Unit,
    onAmount: (Float) -> Unit,
    onSpeed: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = WaveLoomColors.TextPrimary)
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedTrackColor = WaveLoomColors.CoralBeat)
            )
        }
        if (enabled) {
            InspectorSlider("  Amount", String.format(Locale.US, "%.2f", amount), amount, amountRange, WaveLoomColors.CoralBeat, onAmount)
            InspectorSlider("  Speed", String.format(Locale.US, "%.1fx", speed), speed, 0.4f..2.5f, WaveLoomColors.CoralBeat, onSpeed)
        }
    }
}

@Composable
private fun ColorPresetRow(selectedArgb: Int, onPick: (Int) -> Unit) {
    val presets = listOf(
        0xFFFFFFFF.toInt(),
        0xFF00E5FF.toInt(),
        0xFFFF4D79.toInt(),
        0xFF7B61FF.toInt(),
        0xFFFFC857.toInt(),
        0xFF000000.toInt()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Color", style = MaterialTheme.typography.bodyMedium, color = WaveLoomColors.TextSecondary)
        presets.forEach { argb ->
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(argb))
                    .border(
                        width = if (argb == selectedArgb) 2.dp else 1.dp,
                        color = if (argb == selectedArgb) WaveLoomColors.CyanAccent else WaveLoomColors.Border,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onPick(argb) }
            )
        }
    }
}

@Composable
private fun AddChip(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = WaveLoomColors.SurfaceElevated,
        border = BorderStroke(1.dp, WaveLoomColors.Border),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = WaveLoomColors.CyanAccent, modifier = Modifier.size(12.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.TextPrimary)
        }
    }
}

@Composable
private fun ChoiceButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) WaveLoomColors.CyanAccent else WaveLoomColors.SurfaceElevated,
        border = BorderStroke(1.dp, if (selected) WaveLoomColors.CyanAccent else WaveLoomColors.Border),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color(0xFF041318) else WaveLoomColors.TextPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun InspectorSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color = WaveLoomColors.CyanAccent,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = WaveLoomColors.TextPrimary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = WaveLoomColors.Border
            )
        )
    }
}

private fun LayerNode.copyVisible(visible: Boolean): LayerNode = when (this) {
    is LayerNode.ImageLayer -> copy(visible = visible)
    is LayerNode.VisualizerLayer -> copy(visible = visible)
    is LayerNode.TextLayer -> copy(visible = visible)
    is LayerNode.EffectLayer -> copy(visible = visible)
}

private fun LayerNode.copyTransform(
    x: Float = this.x,
    y: Float = this.y,
    scale: Float = this.scale,
    rotationDeg: Float = this.rotationDeg
): LayerNode = when (this) {
    is LayerNode.ImageLayer -> copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
    is LayerNode.VisualizerLayer -> copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
    is LayerNode.TextLayer -> copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
    is LayerNode.EffectLayer -> copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
}

private fun layerTypeTag(layer: LayerNode): String = when (layer) {
    is LayerNode.ImageLayer -> "Image · ${layer.role.name}"
    is LayerNode.VisualizerLayer -> "Visualizer · ${layer.style.label}"
    is LayerNode.TextLayer -> "Text · ${layer.font.label}"
    is LayerNode.EffectLayer -> "Effect · ${layer.effectType.label}"
}

private fun formatMs(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
}
