package com.waveloom.studio.core.export

import com.waveloom.studio.core.model.AspectRatio
import java.io.File

enum class ExportResolution(val label: String, val shortEdgePx: Int) {
    HD_720P("720p", 720),
    FHD_1080P("1080p", 1080);

    fun dimensionsFor(aspectRatio: AspectRatio): Pair<Int, Int> = when (aspectRatio) {
        AspectRatio.LANDSCAPE_16_9 -> if (this == HD_720P) 1280 to 720 else 1920 to 1080
        AspectRatio.PORTRAIT_9_16 -> if (this == HD_720P) 720 to 1280 else 1080 to 1920
        AspectRatio.SQUARE_1_1 -> shortEdgePx to shortEdgePx
    }
}

enum class ExportFps(val label: String, val fps: Int) {
    FPS_30("30 fps", 30),
    FPS_60("60 fps", 60)
}

data class ExportConfig(
    val resolution: ExportResolution = ExportResolution.FHD_1080P,
    val fps: ExportFps = ExportFps.FPS_30
) {
    fun bitrateFor(): Int = when (resolution) {
        ExportResolution.HD_720P -> if (fps == ExportFps.FPS_60) 9_000_000 else 6_000_000
        ExportResolution.FHD_1080P -> if (fps == ExportFps.FPS_60) 15_000_000 else 10_000_000
    }
}

sealed class ExportState {
    data object Idle : ExportState()
    data class Running(
        val progress: Float,
        val stageLabel: String,
        val currentFrame: Int,
        val totalFrames: Int
    ) : ExportState()

    data class Completed(val outputFile: File) : ExportState()
    data object Cancelled : ExportState()
    data class Failed(val message: String) : ExportState()
}
