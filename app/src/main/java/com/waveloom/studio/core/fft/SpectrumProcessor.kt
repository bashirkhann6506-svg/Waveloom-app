package com.waveloom.studio.core.fft

import com.waveloom.studio.core.model.SpectrumSettings
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Maps raw FFT linear magnitudes into normalized 0f..1f spectrum bars according to
 * sample count (8..512), min/max Hz, temporal smoothing, mirror, and flip settings.
 */
class SpectrumProcessor {

    private var smoothedBands = FloatArray(64)

    fun reset() {
        smoothedBands.fill(0f)
    }

    fun process(
        magnitudes: FloatArray,
        sampleRateHz: Int,
        fftSize: Int,
        settings: SpectrumSettings
    ): FloatArray {
        val safe = settings.clamped()
        val count = safe.sampleCount
        if (smoothedBands.size != count) {
            smoothedBands = FloatArray(count)
        }

        val nyquist = (sampleRateHz * 0.5f).coerceAtLeast(1000f)
        val minHz = safe.minHz.coerceIn(20f, nyquist - 100f)
        val maxHz = safe.maxHz.coerceIn(minHz + 50f, nyquist)
        val hzPerBin = sampleRateHz.toFloat() / fftSize.toFloat()
        val maxBin = magnitudes.size - 1

        val activeBands = if (safe.mirror) (count + 1) / 2 else count
        val rawBands = FloatArray(activeBands)
        val ratio = maxHz / minHz

        for (i in 0 until activeBands) {
            val t0 = i.toFloat() / activeBands.toFloat()
            val t1 = (i + 1).toFloat() / activeBands.toFloat()

            // Logarithmic perceptual frequency spacing
            val f0 = minHz * ratio.pow(t0)
            val f1 = minHz * ratio.pow(t1)

            val bin0 = (f0 / hzPerBin).coerceIn(0f, maxBin.toFloat())
            val bin1 = (f1 / hzPerBin).coerceIn(bin0, maxBin.toFloat())

            val rawMag = sampleBandMagnitude(magnitudes, bin0, bin1)

            // Convert magnitude to dB (-68 dB floor to -6 dB ceiling)
            val db = 20f * log10(max(rawMag, 1e-6f))
            val normalizedDb = ((db + 68f) / 62f).coerceIn(0f, 1f)
            // Mild perceptual curve so quiet highs remain expressive without clipping bass
            rawBands[i] = normalizedDb * (0.75f + 0.25f * normalizedDb)
        }

        val composed = FloatArray(count)
        if (safe.mirror) {
            for (i in 0 until activeBands) {
                val value = rawBands[i]
                composed[i] = value
                val mirroredIndex = count - 1 - i
                if (mirroredIndex in 0 until count) {
                    composed[mirroredIndex] = value
                }
            }
        } else {
            rawBands.copyInto(composed)
        }

        if (safe.flip) {
            var l = 0
            var r = count - 1
            while (l < r) {
                val tmp = composed[l]
                composed[l] = composed[r]
                composed[r] = tmp
                l++
                r--
            }
        }

        val alpha = safe.smoothing
        val invAlpha = 1f - alpha
        val output = FloatArray(count)
        for (i in 0 until count) {
            val smoothed = smoothedBands[i] * alpha + composed[i] * invAlpha
            smoothedBands[i] = smoothed
            output[i] = smoothed
        }
        return output
    }

    /**
     * Uses linear interpolation when the band spans less than 1 FFT bin (low bass with high bar count)
     * and RMS energy when spanning multiple bins (high frequencies).
     */
    private fun sampleBandMagnitude(magnitudes: FloatArray, bin0: Float, bin1: Float): Float {
        if (bin1 - bin0 < 1f) {
            val center = (bin0 + bin1) * 0.5f
            val lo = floor(center).toInt().coerceIn(0, magnitudes.lastIndex)
            val hi = ceil(center).toInt().coerceIn(0, magnitudes.lastIndex)
            val frac = center - lo
            return magnitudes[lo] * (1f - frac) + magnitudes[hi] * frac
        }

        val start = floor(bin0).toInt().coerceIn(0, magnitudes.lastIndex)
        val end = ceil(bin1).toInt().coerceIn(start, magnitudes.lastIndex)
        var sumSq = 0f
        var peak = 0f
        var n = 0
        for (b in start..end) {
            val v = magnitudes[b]
            sumSq += v * v
            if (v > peak) peak = v
            n++
        }
        val rms = if (n > 0) sqrt(sumSq / n) else 0f
        return rms * 0.65f + peak * 0.35f
    }

    fun decayTowardsZero(smoothing: Float): FloatArray {
        val factor = smoothing.coerceIn(0.6f, 0.92f)
        for (i in smoothedBands.indices) {
            smoothedBands[i] *= factor
            if (smoothedBands[i] < 0.001f) smoothedBands[i] = 0f
        }
        return smoothedBands.copyOf()
    }
}
