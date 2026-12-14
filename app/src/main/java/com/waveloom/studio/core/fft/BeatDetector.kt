package com.waveloom.studio.core.fft

import com.waveloom.studio.core.model.BeatSettings
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

data class BeatAnalysisResult(
    val isBeatTriggered: Boolean,
    val envelope: Float,
    val bandEnergy: Float,
    val threshold: Float
)

/**
 * Independent beat detector operating directly on raw FFT magnitudes within its own
 * configurable frequency range and sensitivity—completely decoupled from SpectrumSettings.
 */
class BeatDetector {

    private val historySize = 44 // ~0.73s at 60fps
    private val energyHistory = FloatArray(historySize)
    private var historyIndex = 0
    private var historyCount = 0

    private var prevBandEnergy = 0f
    private var envelope = 0f
    private var cooldownMsRemaining = 0f

    fun reset() {
        energyHistory.fill(0f)
        historyIndex = 0
        historyCount = 0
        prevBandEnergy = 0f
        envelope = 0f
        cooldownMsRemaining = 0f
    }

    fun process(
        magnitudes: FloatArray,
        sampleRateHz: Int,
        fftSize: Int,
        deltaMs: Float,
        settings: BeatSettings
    ): BeatAnalysisResult {
        val safe = settings.clamped()
        if (!safe.enabled) {
            envelope = (envelope * 0.85f).let { if (it < 0.005f) 0f else it }
            return BeatAnalysisResult(
                isBeatTriggered = false,
                envelope = envelope,
                bandEnergy = 0f,
                threshold = 0f
            )
        }

        val nyquist = (sampleRateHz * 0.5f).coerceAtLeast(1000f)
        val minHz = safe.minHz.coerceIn(20f, nyquist - 50f)
        val maxHz = safe.maxHz.coerceIn(minHz + 20f, nyquist)
        val hzPerBin = sampleRateHz.toFloat() / fftSize.toFloat()

        val startBin = floor(minHz / hzPerBin).toInt().coerceIn(0, magnitudes.lastIndex)
        val endBin = ceil(maxHz / hzPerBin).toInt().coerceIn(startBin, magnitudes.lastIndex)

        var sumSq = 0f
        var count = 0
        for (b in startBin..endBin) {
            val m = magnitudes[b]
            sumSq += m * m
            count++
        }
        val rmsEnergy = if (count > 0) sqrt(sumSq / count) else 0f

        // Spectral flux emphasizes sharp transients (kicks / snares)
        val positiveFlux = max(0f, rmsEnergy - prevBandEnergy)
        prevBandEnergy = rmsEnergy
        val combinedSignal = rmsEnergy * 0.72f + positiveFlux * 0.95f

        var historySum = 0f
        for (i in 0 until historyCount) {
            historySum += energyHistory[i]
        }
        val avgEnergy = if (historyCount > 0) historySum / historyCount else combinedSignal

        // Higher sensitivity lowers the trigger multiplier & noise floor
        val multiplier = 2.05f - safe.sensitivity * 0.85f // 2.00 down to 1.20
        val noiseFloor = 0.012f * (1.25f - safe.sensitivity * 0.7f)
        val threshold = max(avgEnergy * multiplier, noiseFloor)

        energyHistory[historyIndex] = combinedSignal
        historyIndex = (historyIndex + 1) % historySize
        if (historyCount < historySize) historyCount++

        cooldownMsRemaining = max(0f, cooldownMsRemaining - deltaMs)

        val triggered = historyCount >= 6 &&
            combinedSignal > threshold &&
            cooldownMsRemaining <= 0f

        if (triggered) {
            cooldownMsRemaining = 105f
            envelope = 1.0f
        } else {
            // Smooth frame-rate independent decay
            val decayRate = kotlin.math.exp(-deltaMs / 135f)
            envelope *= decayRate
            if (envelope < 0.005f) envelope = 0f
        }

        return BeatAnalysisResult(
            isBeatTriggered = triggered,
            envelope = envelope,
            bandEnergy = combinedSignal,
            threshold = threshold
        )
    }

    fun decayWhenPaused(deltaMs: Float): BeatAnalysisResult {
        val decayRate = kotlin.math.exp(-deltaMs / 120f)
        envelope *= decayRate
        if (envelope < 0.005f) envelope = 0f
        return BeatAnalysisResult(
            isBeatTriggered = false,
            envelope = envelope,
            bandEnergy = 0f,
            threshold = 0f
        )
    }
}
