package com.waveloom.studio.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.waveloom.studio.core.model.AnalysisFrame
import com.waveloom.studio.core.model.LayerNode
import com.waveloom.studio.core.model.ProjectState
import com.waveloom.studio.ui.theme.WaveLoomColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun InteractivePreviewStage(
    project: ProjectState,
    selectedLayer: LayerNode?,
    analysis: AnalysisFrame,
    trackTitle: String,
    trackArtist: String,
    trackAlbumArt: Bitmap?,
    timeSec: Float,
    onTapSelect: (ndcX: Float, ndcY: Float) -> Unit,
    onTransformGesture: (dxNdc: Float, dyNdc: Float, zoom: Float, rotationDeltaDeg: Float) -> Unit,
    onGestureEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    var isGesturing by remember { mutableStateOf(false) }

    val canvasAspect = project.aspectRatio.ratio

    fun activeCanvasRect(): Pair<Float, Float> {
        val sw = viewportSize.width.coerceAtLeast(1).toFloat()
        val sh = viewportSize.height.coerceAtLeast(1).toFloat()
        val surfaceAspect = sw / sh
        return if (surfaceAspect > canvasAspect) {
            (sh * canvasAspect) to sh
        } else {
            sw to (sw / canvasAspect)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(10.dp))
            .onSizeChanged { viewportSize = it }
            .pointerInput(project.aspectRatio) {
                detectTapGestures { offset ->
                    val (vpW, vpH) = activeCanvasRect()
                    val vpX = (viewportSize.width - vpW) * 0.5f
                    val vpY = (viewportSize.height - vpH) * 0.5f
                    val ndcX = ((offset.x - vpX) / vpW) * 2f - 1f
                    val ndcY = 1f - ((offset.y - vpY) / vpH) * 2f
                    if (ndcX in -1.05f..1.05f && ndcY in -1.05f..1.05f) {
                        onTapSelect(ndcX, ndcY)
                    }
                }
            }
            .pointerInput(selectedLayer?.id, project.aspectRatio) {
                detectTransformGestures(panZoomLock = false) { _, pan, zoom, rotation ->
                    isGesturing = true
                    val (vpW, vpH) = activeCanvasRect()
                    val dxNdc = pan.x * (2f / vpW)
                    val dyNdc = -pan.y * (2f / vpH)
                    // Compose clockwise rotation (+deg) corresponds to OpenGL negative CCW angle
                    onTransformGesture(dxNdc, dyNdc, zoom, -rotation)
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        if (!anyPressed && isGesturing) {
                            isGesturing = false
                            onGestureEnd()
                        }
                    }
                }
            }
    ) {
        GlPreviewSurface(
            project = project,
            analysis = analysis,
            trackTitle = trackTitle,
            trackArtist = trackArtist,
            trackAlbumArt = trackAlbumArt,
            timeSec = timeSec,
            modifier = Modifier.fillMaxSize()
        )

        if (selectedLayer != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = WaveLoomColors.CanvasBg.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                val hud = String.format(
                    Locale.US,
                    "%s · X %.2f  Y %.2f  %.2fx  %d°",
                    selectedLayer.name,
                    selectedLayer.x,
                    selectedLayer.y,
                    selectedLayer.scale,
                    selectedLayer.rotationDeg.roundToInt()
                )
                Text(
                    text = hud,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isGesturing) WaveLoomColors.CyanAccent else WaveLoomColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
