package com.waveloom.studio.core.model

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.serialization.Serializable

@Serializable
data class SpectrumSettings(
    val sampleCount: Int = 64,
    val minHz: Float = 30f,
    val maxHz: Float = 16000f,
    val smoothing: Float = 0.72f,
    val mirror: Boolean = false,
    val flip: Boolean = false
) {
    fun clamped(): SpectrumSettings = copy(
        sampleCount = sampleCount.coerceIn(8, 512),
        minHz = minHz.coerceIn(20f, 18000f),
        maxHz = maxHz.coerceIn((minHz + 20f).coerceAtMost(20000f), 20000f),
        smoothing = smoothing.coerceIn(0f, 0.96f)
    )
}

@Serializable
data class BeatSettings(
    val enabled: Boolean = true,
    val minHz: Float = 40f,
    val maxHz: Float = 160f,
    val sensitivity: Float = 0.55f
) {
    fun clamped(): BeatSettings = copy(
        minHz = minHz.coerceIn(20f, 10000f),
        maxHz = maxHz.coerceIn((minHz + 20f).coerceAtMost(12000f), 12000f),
        sensitivity = sensitivity.coerceIn(0.05f, 1.0f)
    )
}

data class TrackMetadata(
    val uri: Uri? = null,
    val title: String = "No Song Selected",
    val artist: String = "Pick an offline audio file to start",
    val durationMs: Long = 0L,
    val albumArt: Bitmap? = null
)

data class AudioPlaybackState(
    val track: TrackMetadata = TrackMetadata(),
    val isPlaying: Boolean = false,
    val isReady: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val sampleRateHz: Int = 44100
)

data class AnalysisFrame(
    val spectrum: FloatArray = FloatArray(64),
    val beatEnvelope: Float = 0f,
    val isBeatTriggered: Boolean = false,
    val beatBandEnergy: Float = 0f,
    val beatThreshold: Float = 0f
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AnalysisFrame) return false
        return spectrum.contentEquals(other.spectrum) &&
            beatEnvelope == other.beatEnvelope &&
            isBeatTriggered == other.isBeatTriggered &&
            beatBandEnergy == other.beatBandEnergy &&
            beatThreshold == other.beatThreshold
    }

    override fun hashCode(): Int {
        var result = spectrum.contentHashCode()
        result = 31 * result + beatEnvelope.hashCode()
        result = 31 * result + isBeatTriggered.hashCode()
        result = 31 * result + beatBandEnergy.hashCode()
        result = 31 * result + beatThreshold.hashCode()
        return result
    }
}
