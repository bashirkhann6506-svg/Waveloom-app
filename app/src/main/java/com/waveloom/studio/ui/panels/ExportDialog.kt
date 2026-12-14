package com.waveloom.studio.ui.panels

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.waveloom.studio.core.export.ExportConfig
import com.waveloom.studio.core.export.ExportFps
import com.waveloom.studio.core.export.ExportResolution
import com.waveloom.studio.core.export.ExportState
import com.waveloom.studio.core.export.Mp4VideoExporter
import com.waveloom.studio.core.model.ProjectState
import com.waveloom.studio.core.model.TrackMetadata
import com.waveloom.studio.ui.theme.WaveLoomColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

@Composable
fun ExportDialog(
    project: ProjectState,
    track: TrackMetadata,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exporter = remember(context) { Mp4VideoExporter(context.applicationContext) }

    var resolution by remember { mutableStateOf(ExportResolution.FHD_1080P) }
    var fps by remember { mutableStateOf(ExportFps.FPS_30) }
    var exportState by remember { mutableStateOf<ExportState>(ExportState.Idle) }
    val cancelFlag = remember { AtomicBoolean(false) }

    var savedNotice by remember { mutableStateOf<String?>(null) }

    val saveMp4Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { destUri: Uri? ->
        val completed = exportState as? ExportState.Completed ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            runCatching {
                exporter.copyToUri(completed.outputFile, destUri)
            }.onSuccess {
                savedNotice = "Saved MP4 to phone storage"
            }.onFailure { err ->
                savedNotice = err.message ?: "Save failed"
            }
        }
    }

    Dialog(onDismissRequest = {
        if (exportState !is ExportState.Running) {
            onDismiss()
        }
    }) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = WaveLoomColors.Surface,
            border = BorderStroke(1.dp, WaveLoomColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = WaveLoomColors.CyanAccent
                        )
                        Text(
                            text = "Export MP4 Video",
                            style = MaterialTheme.typography.titleMedium,
                            color = WaveLoomColors.TextPrimary
                        )
                    }

                    if (exportState !is ExportState.Running) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = WaveLoomColors.TextSecondary,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onDismiss() }
                        )
                    }
                }

                when (val state = exportState) {
                    ExportState.Idle,
                    ExportState.Cancelled -> {
                        val (w, h) = resolution.dimensionsFor(project.aspectRatio)
                        Text(
                            text = "Canvas: ${project.aspectRatio.label} (${w}×${h}) · Track: ${track.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WaveLoomColors.TextSecondary
                        )

                        Text("RESOLUTION", style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.CyanAccent)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExportResolution.entries.forEach { res ->
                                SelectChip(
                                    label = res.label,
                                    selected = resolution == res,
                                    modifier = Modifier.weight(1f)
                                ) { resolution = res }
                            }
                        }

                        Text("FRAME RATE", style = MaterialTheme.typography.labelMedium, color = WaveLoomColors.CyanAccent)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExportFps.entries.forEach { f ->
                                SelectChip(
                                    label = f.label,
                                    selected = fps == f,
                                    modifier = Modifier.weight(1f)
                                ) { fps = f }
                            }
                        }

                        if (state == ExportState.Cancelled) {
                            Text(
                                text = "Export cancelled.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = WaveLoomColors.CoralBeat
                            )
                        }

                        if (track.uri == null) {
                            Text(
                                text = "Pick a song in the editor before exporting.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = WaveLoomColors.CoralBeat
                            )
                        }

                        Button(
                            onClick = {
                                cancelFlag.set(false)
                                savedNotice = null
                                exportState = ExportState.Running(0f, "Starting...", 0, 1)
                                scope.launch {
                                    try {
                                        val file: File = exporter.export(
                                            project = project,
                                            track = track,
                                            config = ExportConfig(resolution, fps),
                                            isCancelled = { cancelFlag.get() },
                                            onProgress = { progressState ->
                                                exportState = progressState
                                            }
                                        )
                                        exportState = ExportState.Completed(file)
                                    } catch (_: CancellationException) {
                                        exportState = ExportState.Cancelled
                                    } catch (t: Throwable) {
                                        exportState = ExportState.Failed(
                                            t.message ?: "Export failed on this device."
                                        )
                                    }
                                }
                            },
                            enabled = track.uri != null,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaveLoomColors.CyanAccent,
                                contentColor = Color(0xFF041318)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Start Offline Render")
                        }
                    }

                    is ExportState.Running -> {
                        val pct = (state.progress * 100f).roundToInt().coerceIn(0, 100)
                        Text(
                            text = state.stageLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = WaveLoomColors.TextPrimary
                        )

                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            color = WaveLoomColors.CyanAccent,
                            trackColor = WaveLoomColors.Border,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Frame ${state.currentFrame} / ${state.totalFrames}",
                                style = MaterialTheme.typography.labelMedium,
                                color = WaveLoomColors.TextSecondary
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium,
                                color = WaveLoomColors.CyanAccent
                            )
                        }

                        OutlinedButton(
                            onClick = { cancelFlag.set(true) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, WaveLoomColors.CoralBeat),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel Export", color = WaveLoomColors.CoralBeat)
                        }
                    }

                    is ExportState.Completed -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = WaveLoomColors.CyanAccent
                            )
                            Column {
                                Text(
                                    text = "Export Complete",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = WaveLoomColors.TextPrimary
                                )
                                val mb = state.outputFile.length() / (1024f * 1024f)
                                Text(
                                    text = String.format(
                                        java.util.Locale.US,
                                        "%s · %s · %.1f MB",
                                        resolution.label,
                                        fps.label,
                                        mb
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WaveLoomColors.TextSecondary
                                )
                            }
                        }

                        if (savedNotice != null) {
                            Text(
                                text = savedNotice.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = WaveLoomColors.CyanAccent
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val cleanName = track.title
                                        .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                                        .ifBlank { "WaveLoom_Video" }
                                    saveMp4Launcher.launch("$cleanName.mp4")
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = WaveLoomColors.CyanAccent,
                                    contentColor = Color(0xFF041318)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save MP4")
                            }

                            OutlinedButton(
                                onClick = {
                                    val intent = exporter.createShareVideoIntent(state.outputFile, track.title)
                                    context.startActivity(Intent.createChooser(intent, "Share MP4 Video"))
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                        }
                    }

                    is ExportState.Failed -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = WaveLoomColors.CoralBeat
                        )
                        Button(
                            onClick = { exportState = ExportState.Idle },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Back")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) WaveLoomColors.CyanAccent else WaveLoomColors.SurfaceElevated,
        border = BorderStroke(1.dp, if (selected) WaveLoomColors.CyanAccent else WaveLoomColors.Border),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color(0xFF041318) else WaveLoomColors.TextPrimary,
            modifier = Modifier.padding(vertical = 10.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
