package com.waveloom.studio.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waveloom.studio.R
import com.waveloom.studio.core.model.AspectRatio
import com.waveloom.studio.core.model.EffectType
import com.waveloom.studio.core.model.ImageRole
import com.waveloom.studio.core.model.LayerNode
import com.waveloom.studio.core.model.TextFont
import com.waveloom.studio.core.model.TextSource
import com.waveloom.studio.core.model.VisualizerStyle
import com.waveloom.studio.ui.components.InteractivePreviewStage
import com.waveloom.studio.ui.components.PrecisionSlider
import com.waveloom.studio.ui.editor.EditorController
import com.waveloom.studio.ui.editor.withVisible
import com.waveloom.studio.ui.panels.ExportDialog
import com.waveloom.studio.ui.panels.TemplatesPanel
import com.waveloom.studio.ui.theme.WaveLoomColors
import java.util.Locale
import kotlin.math.roundToInt

private enum class EditorTab(val label: String) {
    LAYERS("Layers"),
    AUDIO("Spectrum"),
    BEAT("Beat"),
    TEMPLATES("Templates")
}

@Composable
fun EditorScreen(editor: EditorController) {
    val context = LocalContext.current
    val audioController = editor.audioController

    val project by editor.projectState.collectAsStateWithLifecycle()
    val selectedLayerId by editor.selectedLayerId.collectAsStateWithLifecycle()
    val canUndo by editor.canUndo.collectAsStateWithLifecycle()
    val canRedo by editor.canRedo.collectAsStateWithLifecycle()

    val playbackState by audioController.playbackState.collectAsStateWithLifecycle()
    val analysisFrame by audioController.analysisFrame.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(EditorTab.LAYERS) }
    var imagePickTargetLayerId by remember { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) audioController.loadSong(uri)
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
            val target = project.layers.find { it.id == targetId } as? LayerNode.ImageLayer
            if (target != null) {
                editor.updateLayerDiscrete(target.copy(imagePath = uri.toString(), useTrackArtwork = false))
            }
        }
    }

    val selectedLayer = project.layers.find { it.id == selectedLayerId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WaveLoomColors.CanvasBg)
            .statusBarsPadding()
    ) {
        // Studio Top Bar: Logo, Aspect Ratios, Undo/Redo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Text(
                    text = "WaveLoom",
                    style = MaterialTheme.typography.titleMedium,
                    color = WaveLoomColors.TextPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AspectRatio.entries.forEach { aspect ->
                    val selected = project.aspectRatio == aspect
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) WaveLoomColors.CyanAccent else WaveLoomColors.SurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) WaveLoomColors.CyanAccent else WaveLoomColors.Border),
                        modifier = Modifier.clickable { editor.setAspectRatio(aspect) }
                    ) {
                        Text(
                            text = aspect.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color(0xFF041318) else WaveLoomColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.width(4.dp))

                IconButton(
                    onClick = { editor.undo() },
                    enabled = canUndo,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) WaveLoomColors.CyanAccent else WaveLoomColors.Border
                    )
                }

                IconButton(
                    onClick = { editor.redo() },
                    enabled = canRedo,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) WaveLoomColors.CyanAccent else WaveLoomColors.Border
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = WaveLoomColors.CoralBeat,
                    modifier = Modifier.clickable {
                        if (playbackState.isPlaying) {
                            audioController.togglePlayPause()
                        }
                        showExportDialog = true
                    }
                ) {
                    Text(
                        text = "Export",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Interactive OpenGL ES Preview Stage (Drag, Pinch, Rotate, Tap-to-Select)
        InteractivePreviewStage(
            project = project,
            selectedLayer = selectedLayer,
            analysis = analysisFrame,
            trackTitle = playbackState.track.title,
            trackArtist = playbackState.track.artist,
            trackAlbumArt = playbackState.track.albumArt,
            timeSec = playbackState.positionMs / 1000f,
            onTapSelect = { nx, ny -> editor.hitTestAndSelect(nx, ny) },
            onTransformGesture = { dx, dy, zoom, rot ->
                editor.applyTransformGesture(dx, dy, zoom, rot)
            },
            onGestureEnd = { editor.commitContinuousEdit() },
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp)
                .padding(horizontal = 12.dp)
        )

        // Transport Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledIconButton(
                onClick = { audioController.togglePlayPause() },
                enabled = playbackState.track.uri != null,
                shape = RoundedCornerShape(8.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = WaveLoomColors.SurfaceElevated,
                    contentColor = WaveLoomColors.CyanAccent
                ),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause"
                )
            }

            val beatAlpha = (0.25f + analysisFrame.beatEnvelope * 0.75f).coerceIn(0.25f, 1f)
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(WaveLoomColors.CoralBeat.copy(alpha = beatAlpha))
            )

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
                    audioController.seekTo((scrubVal * durationMs).toLong())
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
                text = formatTime(playbackState.positionMs),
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
                modifier = Modifier.height(34.dp)
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Song", style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Studio Inspector Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorTab.entries.forEach { tab ->
                val active = activeTab == tab
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) WaveLoomColors.SurfaceElevated else WaveLoomColors.Surface,
                    border = BorderStroke(1.dp, if (active) WaveLoomColors.CyanAccent else WaveLoomColors.Border),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { activeTab = tab }
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) WaveLoomColors.CyanAccent else WaveLoomColors.TextSecondary,
                        modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        // Scrollable Tab Content
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                EditorTab.LAYERS -> {
                    LayersTabContent(
                        layers = project.layers,
                        selectedLayer = selectedLayer,
                        editor = editor,
                        onPickImage = { id ->
                            imagePickTargetLayerId = id
                            imagePicker.launch(arrayOf("image/*"))
                        }
                    )
                }

                EditorTab.AUDIO -> {
                    SpectrumTabContent(editor = editor, settings = project.spectrumSettings)
                }

                EditorTab.BEAT -> {
                    BeatTabContent(
                        editor = editor,
                        settings = project.beatSettings,
                        beatEnergy = analysisFrame.beatBandEnergy,
                        beatThreshold = analysisFrame.beatThreshold
                    )
                }

                EditorTab.TEMPLATES -> {
                    TemplatesPanel(
                        project = project,
                        editor = editor
                    )
                }
            }
        }
    }

    if (showExportDialog) {
        ExportDialog(
            project = project,
            track = playbackState.track,
            onDismiss = { showExportDialog = false }
        )
    }
}

@Composable
private fun LayersTabContent(
    layers: List<LayerNode>,
    selectedLayer: LayerNode?,
    editor: EditorController,
    onPickImage: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WaveLoomColors.Surface,
        border = BorderStroke(1.dp, WaveLoomColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("LAYERS (${layers.size})", style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.CyanAccent)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallAddButton("+Img") {
                        editor.addLayer(LayerNode.ImageLayer(name = "Image ${layers.size + 1}", scale = 0.45f))
                    }
                    SmallAddButton("+Vis") {
                        editor.addLayer(
                            LayerNode.VisualizerLayer(
                                name = "Visualizer ${layers.size + 1}",
                                style = VisualizerStyle.ROUNDED_BARS,
                                colorArgb = 0xFF00E5FF.toInt()
                            )
                        )
                    }
                    SmallAddButton("+Txt") {
                        editor.addLayer(
                            LayerNode.TextLayer(
                                name = "Text ${layers.size + 1}",
                                textSource = TextSource.CUSTOM,
                                customText = "WaveLoom"
                            )
                        )
                    }
                    SmallAddButton("+Fx") {
                        editor.addLayer(LayerNode.EffectLayer(name = "Particles", effectType = EffectType.PARTICLES))
                    }
                }
            }

            layers.forEachIndexed { index, layer ->
                val isSelected = layer.id == selectedLayer?.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) WaveLoomColors.SurfaceElevated else WaveLoomColors.CanvasBg)
                        .border(
                            1.dp,
                            if (isSelected) WaveLoomColors.CyanAccent else WaveLoomColors.Border,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { editor.selectLayer(layer.id) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = layer.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (layer.visible) WaveLoomColors.TextPrimary else WaveLoomColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { editor.updateLayerDiscrete(layer.withVisible(!layer.visible)) }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = "Visibility",
                            tint = if (layer.visible) WaveLoomColors.CyanAccent else WaveLoomColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { editor.moveLayer(index, index - 1) },
                        enabled = index > 0,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Back", modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { editor.moveLayer(index, index + 1) },
                        enabled = index < layers.lastIndex,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Forward", modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = { editor.deleteLayer(layer.id) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = WaveLoomColors.CoralBeat, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }

    if (selectedLayer != null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = WaveLoomColors.Surface,
            border = BorderStroke(1.dp, WaveLoomColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "PRECISION INSPECTOR · ${selectedLayer.name.uppercase()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = WaveLoomColors.CyanAccent
                )

                PrecisionSlider(
                    label = "Position X",
                    valueText = String.format(Locale.US, "%.2f", selectedLayer.x),
                    value = selectedLayer.x,
                    range = -1.4f..1.4f,
                    step = 0.02f,
                    defaultValue = 0f,
                    onInteractionStart = { editor.beginContinuousEdit() },
                    onValueChange = { v -> editor.updateLayerLive({ it.withTransform(x = v) }) },
                    onInteractionEnd = { editor.commitContinuousEdit() },
                    onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.withTransform(x = v)) }
                )

                PrecisionSlider(
                    label = "Position Y",
                    valueText = String.format(Locale.US, "%.2f", selectedLayer.y),
                    value = selectedLayer.y,
                    range = -1.4f..1.4f,
                    step = 0.02f,
                    defaultValue = 0f,
                    onInteractionStart = { editor.beginContinuousEdit() },
                    onValueChange = { v -> editor.updateLayerLive({ it.withTransform(y = v) }) },
                    onInteractionEnd = { editor.commitContinuousEdit() },
                    onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.withTransform(y = v)) }
                )

                PrecisionSlider(
                    label = "Scale",
                    valueText = String.format(Locale.US, "%.2fx", selectedLayer.scale),
                    value = selectedLayer.scale,
                    range = 0.1f..3.0f,
                    step = 0.05f,
                    defaultValue = 1.0f,
                    onInteractionStart = { editor.beginContinuousEdit() },
                    onValueChange = { v -> editor.updateLayerLive({ it.withTransform(scale = v) }) },
                    onInteractionEnd = { editor.commitContinuousEdit() },
                    onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.withTransform(scale = v)) }
                )

                PrecisionSlider(
                    label = "Rotation",
                    valueText = "${selectedLayer.rotationDeg.roundToInt()}°",
                    value = selectedLayer.rotationDeg,
                    range = -180f..180f,
                    step = 5f,
                    defaultValue = 0f,
                    onInteractionStart = { editor.beginContinuousEdit() },
                    onValueChange = { v -> editor.updateLayerLive({ it.withTransform(rotationDeg = v) }) },
                    onInteractionEnd = { editor.commitContinuousEdit() },
                    onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.withTransform(rotationDeg = v)) }
                )

                when (selectedLayer) {
                    is LayerNode.ImageLayer -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onPickImage(selectedLayer.id) }, shape = RoundedCornerShape(8.dp)) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pick Image")
                            }
                            OutlinedButton(
                                onClick = {
                                    editor.updateLayerDiscrete(selectedLayer.copy(imagePath = null, useTrackArtwork = true))
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Use Album Art")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ImageRole.entries.forEach { role ->
                                EditorChoice(role.name, selectedLayer.role == role) {
                                    editor.updateLayerDiscrete(selectedLayer.copy(role = role))
                                }
                            }
                            EditorChoice("Crop Fill", selectedLayer.cropToFill) {
                                editor.updateLayerDiscrete(selectedLayer.copy(cropToFill = !selectedLayer.cropToFill))
                            }
                        }

                        PrecisionSlider(
                            label = "Blur",
                            valueText = "${(selectedLayer.blur * 100).roundToInt()}%",
                            value = selectedLayer.blur,
                            range = 0f..1f,
                            step = 0.05f,
                            defaultValue = 0f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v ->
                                editor.updateLayerLive({ (it as LayerNode.ImageLayer).copy(blur = v) })
                            },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(blur = v)) }
                        )

                        PrecisionSlider(
                            label = "Brightness",
                            valueText = "${(selectedLayer.brightness * 100).roundToInt()}%",
                            value = selectedLayer.brightness,
                            range = 0.1f..1.8f,
                            step = 0.05f,
                            defaultValue = 1.0f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v ->
                                editor.updateLayerLive({ (it as LayerNode.ImageLayer).copy(brightness = v) })
                            },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(brightness = v)) }
                        )

                        Text("BEAT REACTIVITY", style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.CoralBeat)
                        val br = selectedLayer.beatReaction

                        BeatReactionControls(
                            label = "Zoom on Beat",
                            enabled = br.zoomEnabled,
                            amount = br.zoomAmount,
                            amountRange = 0.01f..0.4f,
                            speed = br.zoomSpeed,
                            onToggle = { on -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(zoomEnabled = on))) },
                            editor = editor,
                            onAmountLive = { v ->
                                editor.updateLayerLive({ l ->
                                    val img = l as LayerNode.ImageLayer
                                    img.copy(beatReaction = img.beatReaction.copy(zoomAmount = v))
                                })
                            },
                            onAmountDiscrete = { v -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(zoomAmount = v))) },
                            onSpeedLive = { v ->
                                editor.updateLayerLive({ l ->
                                    val img = l as LayerNode.ImageLayer
                                    img.copy(beatReaction = img.beatReaction.copy(zoomSpeed = v))
                                })
                            },
                            onSpeedDiscrete = { v -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(zoomSpeed = v))) }
                        )

                        BeatReactionControls(
                            label = "Rotate on Beat",
                            enabled = br.rotateEnabled,
                            amount = br.rotateAmount,
                            amountRange = 0.02f..1.0f,
                            speed = br.rotateSpeed,
                            onToggle = { on -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(rotateEnabled = on))) },
                            editor = editor,
                            onAmountLive = { v ->
                                editor.updateLayerLive({ l ->
                                    val img = l as LayerNode.ImageLayer
                                    img.copy(beatReaction = img.beatReaction.copy(rotateAmount = v))
                                })
                            },
                            onAmountDiscrete = { v -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(rotateAmount = v))) },
                            onSpeedLive = { v ->
                                editor.updateLayerLive({ l ->
                                    val img = l as LayerNode.ImageLayer
                                    img.copy(beatReaction = img.beatReaction.copy(rotateSpeed = v))
                                })
                            },
                            onSpeedDiscrete = { v -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(rotateSpeed = v))) }
                        )

                        BeatReactionControls(
                            label = "Shake on Beat",
                            enabled = br.shakeEnabled,
                            amount = br.shakeAmount,
                            amountRange = 0.02f..1.0f,
                            speed = br.shakeSpeed,
                            onToggle = { on -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(shakeEnabled = on))) },
                            editor = editor,
                            onAmountLive = { v ->
                                editor.updateLayerLive({ l ->
                                    val img = l as LayerNode.ImageLayer
                                    img.copy(beatReaction = img.beatReaction.copy(shakeAmount = v))
                                })
                            },
                            onAmountDiscrete = { v -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(shakeAmount = v))) },
                            onSpeedLive = { v ->
                                editor.updateLayerLive({ l ->
                                    val img = l as LayerNode.ImageLayer
                                    img.copy(beatReaction = img.beatReaction.copy(shakeSpeed = v))
                                })
                            },
                            onSpeedDiscrete = { v -> editor.updateLayerDiscrete(selectedLayer.copy(beatReaction = br.copy(shakeSpeed = v))) }
                        )
                    }

                    is LayerNode.VisualizerLayer -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            VisualizerStyle.entries.forEach { st ->
                                EditorChoice(st.label, selectedLayer.style == st) {
                                    editor.updateLayerDiscrete(selectedLayer.copy(style = st))
                                }
                            }
                        }
                        EditorColorRow(selectedLayer.colorArgb) { c ->
                            editor.updateLayerDiscrete(selectedLayer.copy(colorArgb = c))
                        }
                        PrecisionSlider(
                            label = "Width",
                            valueText = String.format(Locale.US, "%.2f", selectedLayer.width),
                            value = selectedLayer.width,
                            range = 0.15f..1.6f,
                            step = 0.03f,
                            defaultValue = 0.8f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v -> editor.updateLayerLive({ (it as LayerNode.VisualizerLayer).copy(width = v) }) },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(width = v)) }
                        )
                        PrecisionSlider(
                            label = "Height",
                            valueText = String.format(Locale.US, "%.2f", selectedLayer.height),
                            value = selectedLayer.height,
                            range = 0.05f..1.0f,
                            step = 0.02f,
                            defaultValue = 0.28f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v -> editor.updateLayerLive({ (it as LayerNode.VisualizerLayer).copy(height = v) }) },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(height = v)) }
                        )
                        PrecisionSlider(
                            label = "Thickness",
                            valueText = String.format(Locale.US, "%.2f", selectedLayer.thickness),
                            value = selectedLayer.thickness,
                            range = 0.1f..1.0f,
                            step = 0.05f,
                            defaultValue = 0.5f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v -> editor.updateLayerLive({ (it as LayerNode.VisualizerLayer).copy(thickness = v) }) },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(thickness = v)) }
                        )
                        PrecisionSlider(
                            label = "Softness",
                            valueText = String.format(Locale.US, "%.2f", selectedLayer.softness),
                            value = selectedLayer.softness,
                            range = 0f..1f,
                            step = 0.05f,
                            defaultValue = 0.25f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v -> editor.updateLayerLive({ (it as LayerNode.VisualizerLayer).copy(softness = v) }) },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(softness = v)) }
                        )
                    }

                    is LayerNode.TextLayer -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextSource.entries.forEach { src ->
                                EditorChoice(src.label, selectedLayer.textSource == src) {
                                    editor.updateLayerDiscrete(selectedLayer.copy(textSource = src))
                                }
                            }
                        }
                        if (selectedLayer.textSource == TextSource.CUSTOM) {
                            OutlinedTextField(
                                value = selectedLayer.customText,
                                onValueChange = { txt ->
                                    editor.updateLayerDiscrete(selectedLayer.copy(customText = txt))
                                },
                                label = { Text("Custom Text") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextFont.entries.forEach { f ->
                                EditorChoice(f.label, selectedLayer.font == f) {
                                    editor.updateLayerDiscrete(selectedLayer.copy(font = f))
                                }
                            }
                        }
                        EditorColorRow(selectedLayer.colorArgb) { c ->
                            editor.updateLayerDiscrete(selectedLayer.copy(colorArgb = c))
                        }
                        PrecisionSlider(
                            label = "Glow",
                            valueText = "${(selectedLayer.glowRadius * 100).roundToInt()}%",
                            value = selectedLayer.glowRadius,
                            range = 0f..1f,
                            step = 0.05f,
                            defaultValue = 0.35f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v -> editor.updateLayerLive({ (it as LayerNode.TextLayer).copy(glowRadius = v) }) },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(glowRadius = v)) }
                        )
                    }

                    is LayerNode.EffectLayer -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EffectType.entries.forEach { fx ->
                                EditorChoice(fx.label, selectedLayer.effectType == fx) {
                                    editor.updateLayerDiscrete(selectedLayer.copy(effectType = fx, name = fx.label))
                                }
                            }
                        }
                        EditorColorRow(selectedLayer.colorArgb) { c ->
                            editor.updateLayerDiscrete(selectedLayer.copy(colorArgb = c))
                        }
                        PrecisionSlider(
                            label = "Intensity",
                            valueText = "${(selectedLayer.intensity * 100).roundToInt()}%",
                            value = selectedLayer.intensity,
                            range = 0f..1f,
                            step = 0.05f,
                            defaultValue = 0.55f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v -> editor.updateLayerLive({ (it as LayerNode.EffectLayer).copy(intensity = v) }) },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(intensity = v)) }
                        )
                        PrecisionSlider(
                            label = "Speed",
                            valueText = String.format(Locale.US, "%.1fx", selectedLayer.speed),
                            value = selectedLayer.speed,
                            range = 0.2f..3.0f,
                            step = 0.1f,
                            defaultValue = 1.0f,
                            onInteractionStart = { editor.beginContinuousEdit() },
                            onValueChange = { v -> editor.updateLayerLive({ (it as LayerNode.EffectLayer).copy(speed = v) }) },
                            onInteractionEnd = { editor.commitContinuousEdit() },
                            onDiscreteStep = { v -> editor.updateLayerDiscrete(selectedLayer.copy(speed = v)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpectrumTabContent(
    editor: EditorController,
    settings: com.waveloom.studio.core.model.SpectrumSettings
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WaveLoomColors.Surface,
        border = BorderStroke(1.dp, WaveLoomColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("SPECTRUM SETTINGS", style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.CyanAccent)

            PrecisionSlider(
                label = "Sample Count",
                valueText = "${settings.sampleCount}",
                value = settings.sampleCount.toFloat(),
                range = 8f..512f,
                step = 8f,
                defaultValue = 64f,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = { v -> editor.updateSpectrumLive { it.copy(sampleCount = v.roundToInt()) } },
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = { v -> editor.updateSpectrumDiscrete { it.copy(sampleCount = v.roundToInt()) } }
            )

            PrecisionSlider(
                label = "Min Hz",
                valueText = "${settings.minHz.roundToInt()} Hz",
                value = settings.minHz,
                range = 20f..5000f,
                step = 20f,
                defaultValue = 30f,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = { v -> editor.updateSpectrumLive { it.copy(minHz = v, maxHz = maxOf(it.maxHz, v + 50f)) } },
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = { v -> editor.updateSpectrumDiscrete { it.copy(minHz = v, maxHz = maxOf(it.maxHz, v + 50f)) } }
            )

            PrecisionSlider(
                label = "Max Hz",
                valueText = "${settings.maxHz.roundToInt()} Hz",
                value = settings.maxHz,
                range = 200f..20000f,
                step = 250f,
                defaultValue = 16000f,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = { v -> editor.updateSpectrumLive { it.copy(minHz = minOf(it.minHz, v - 50f).coerceAtLeast(20f), maxHz = v) } },
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = { v -> editor.updateSpectrumDiscrete { it.copy(minHz = minOf(it.minHz, v - 50f).coerceAtLeast(20f), maxHz = v) } }
            )

            PrecisionSlider(
                label = "Smoothing",
                valueText = "${(settings.smoothing * 100).roundToInt()}%",
                value = settings.smoothing,
                range = 0f..0.95f,
                step = 0.03f,
                defaultValue = 0.74f,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = { v -> editor.updateSpectrumLive { it.copy(smoothing = v) } },
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = { v -> editor.updateSpectrumDiscrete { it.copy(smoothing = v) } }
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EditorSwitchRow("Mirror", settings.mirror, Modifier.weight(1f)) { checked ->
                    editor.updateSpectrumDiscrete { it.copy(mirror = checked) }
                }
                EditorSwitchRow("Flip", settings.flip, Modifier.weight(1f)) { checked ->
                    editor.updateSpectrumDiscrete { it.copy(flip = checked) }
                }
            }
        }
    }
}

@Composable
private fun BeatTabContent(
    editor: EditorController,
    settings: com.waveloom.studio.core.model.BeatSettings,
    beatEnergy: Float,
    beatThreshold: Float
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = WaveLoomColors.Surface,
        border = BorderStroke(1.dp, WaveLoomColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("BEAT DETECTOR (INDEPENDENT)", style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.CoralBeat)
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = { on -> editor.updateBeatDiscrete { it.copy(enabled = on) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = WaveLoomColors.CoralBeat)
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(WaveLoomColors.CanvasBg)
                    .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(4.dp))
            ) {
                val scale = 8f
                val e = (beatEnergy * scale).coerceIn(0f, 1f)
                val t = (beatThreshold * scale).coerceIn(0f, 1f)
                drawRect(color = WaveLoomColors.CoralBeat, size = Size(size.width * e, size.height))
                drawLine(
                    color = Color.White,
                    start = androidx.compose.ui.geometry.Offset(size.width * t, 0f),
                    end = androidx.compose.ui.geometry.Offset(size.width * t, size.height),
                    strokeWidth = 3f
                )
            }

            PrecisionSlider(
                label = "Beat Min Hz",
                valueText = "${settings.minHz.roundToInt()} Hz",
                value = settings.minHz,
                range = 20f..4000f,
                step = 10f,
                defaultValue = 40f,
                accentColor = WaveLoomColors.CoralBeat,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = { v -> editor.updateBeatLive { it.copy(minHz = v, maxHz = maxOf(it.maxHz, v + 20f)) } },
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = { v -> editor.updateBeatDiscrete { it.copy(minHz = v, maxHz = maxOf(it.maxHz, v + 20f)) } }
            )

            PrecisionSlider(
                label = "Beat Max Hz",
                valueText = "${settings.maxHz.roundToInt()} Hz",
                value = settings.maxHz,
                range = 60f..10000f,
                step = 20f,
                defaultValue = 160f,
                accentColor = WaveLoomColors.CoralBeat,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = { v -> editor.updateBeatLive { it.copy(minHz = minOf(it.minHz, v - 20f).coerceAtLeast(20f), maxHz = v) } },
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = { v -> editor.updateBeatDiscrete { it.copy(minHz = minOf(it.minHz, v - 20f).coerceAtLeast(20f), maxHz = v) } }
            )

            PrecisionSlider(
                label = "Sensitivity",
                valueText = "${(settings.sensitivity * 100).roundToInt()}%",
                value = settings.sensitivity,
                range = 0.05f..1.0f,
                step = 0.05f,
                defaultValue = 0.58f,
                accentColor = WaveLoomColors.CoralBeat,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = { v -> editor.updateBeatLive { it.copy(sensitivity = v) } },
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = { v -> editor.updateBeatDiscrete { it.copy(sensitivity = v) } }
            )
        }
    }
}

@Composable
private fun BeatReactionControls(
    label: String,
    enabled: Boolean,
    amount: Float,
    amountRange: ClosedFloatingPointRange<Float>,
    speed: Float,
    onToggle: (Boolean) -> Unit,
    editor: EditorController,
    onAmountLive: (Float) -> Unit,
    onAmountDiscrete: (Float) -> Unit,
    onSpeedLive: (Float) -> Unit,
    onSpeedDiscrete: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = WaveLoomColors.TextPrimary)
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedTrackColor = WaveLoomColors.CoralBeat)
            )
        }
        if (enabled) {
            PrecisionSlider(
                label = "  Amount",
                valueText = String.format(Locale.US, "%.2f", amount),
                value = amount,
                range = amountRange,
                step = 0.02f,
                accentColor = WaveLoomColors.CoralBeat,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = onAmountLive,
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = onAmountDiscrete
            )
            PrecisionSlider(
                label = "  Speed",
                valueText = String.format(Locale.US, "%.1fx", speed),
                value = speed,
                range = 0.4f..2.5f,
                step = 0.1f,
                defaultValue = 1.0f,
                accentColor = WaveLoomColors.CoralBeat,
                onInteractionStart = { editor.beginContinuousEdit() },
                onValueChange = onSpeedLive,
                onInteractionEnd = { editor.commitContinuousEdit() },
                onDiscreteStep = onSpeedDiscrete
            )
        }
    }
}

@Composable
private fun SmallAddButton(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = WaveLoomColors.SurfaceElevated,
        border = BorderStroke(1.dp, WaveLoomColors.Border),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = WaveLoomColors.CyanAccent, modifier = Modifier.size(12.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.TextPrimary)
        }
    }
}

@Composable
private fun EditorChoice(label: String, selected: Boolean, onClick: () -> Unit) {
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
private fun EditorColorRow(selectedArgb: Int, onPick: (Int) -> Unit) {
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
                    .size(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(argb))
                    .border(
                        width = if (argb == selectedArgb) 2.dp else 1.dp,
                        color = if (argb == selectedArgb) WaveLoomColors.CyanAccent else WaveLoomColors.Border,
                        shape = RoundedCornerShape(5.dp)
                    )
                    .clickable { onPick(argb) }
            )
        }
    }
}

@Composable
private fun EditorSwitchRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WaveLoomColors.SurfaceElevated)
            .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = WaveLoomColors.TextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = WaveLoomColors.CyanAccent)
        )
    }
}

private fun formatTime(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
}
