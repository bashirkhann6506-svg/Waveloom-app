package com.waveloom.studio.core.fft

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin Radix-2 Cooley-Tukey FFT with Hann windowing and precomputed lookup tables.
 * Zero per-frame heap allocations for smooth 60fps audio analysis and deterministic export.
 */
class FftEngine(val fftSize: Int = 4096) {

    init {
        require(fftSize > 0 && (fftSize and (fftSize - 1)) == 0) {
            "fftSize must be a power of 2"
        }
    }

    private val halfSize = fftSize / 2
    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)

    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }

    private val bitReversedIndices = IntArray(fftSize).apply {
        val bits = Integer.numberOfTrailingZeros(fftSize)
        for (i in 0 until fftSize) {
            this[i] = Integer.reverse(i) ushr (32 - bits)
        }
    }

    private val cosTable = FloatArray(halfSize) { i ->
        cos(-2.0 * PI * i / fftSize).toFloat()
    }

    private val sinTable = FloatArray(halfSize) { i ->
        sin(-2.0 * PI * i / fftSize).toFloat()
    }

    /**
     * Computes positive-frequency linear magnitudes into [outMagnitudes] (length >= fftSize / 2).
     */
    fun computeMagnitudes(pcmWindow: FloatArray, outMagnitudes: FloatArray) {
        val count = minOf(pcmWindow.size, fftSize)
        for (i in 0 until fftSize) {
            val sample = if (i < count) pcmWindow[i] else 0f
            val rev = bitReversedIndices[i]
            real[rev] = sample * hannWindow[i]
            imag[rev] = 0f
        }

        // Radix-2 iterative butterfly passes
        var size = 2
        while (size <= fftSize) {
            val halfStep = size ushr 1
            val tableStep = fftSize / size
            var start = 0
            while (start < fftSize) {
                var k = 0
                for (j in start until start + halfStep) {
                    val twiddleIdx = k
                    val tCos = cosTable[twiddleIdx]
                    val tSin = sinTable[twiddleIdx]

                    val match = j + halfStep
                    val mReal = real[match]
                    val mImag = imag[match]

                    val tReal = mReal * tCos - mImag * tSin
                    val tImag = mReal * tSin + mImag * tCos

                    real[match] = real[j] - tReal
                    imag[match] = imag[j] - tImag
                    real[j] = real[j] + tReal
                    imag[j] = imag[j] + tImag

                    k += tableStep
                }
                start += size
            }
            size = size shl 1
        }

        // Hann coherent gain compensation (~2.0 / fftSize)
        val scale = 2.0f / fftSize
        val outLen = minOf(outMagnitudes.size, halfSize)
        for (i in 0 until outLen) {
            val re = real[i]
            val im = imag[i]
            outMagnitudes[i] = sqrt(re * re + im * im) * scale
        }
    }
}
