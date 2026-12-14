package com.waveloom.studio.core.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pass-through Media3 AudioProcessor that taps decoded PCM samples into a thread-safe
 * mono circular buffer for real-time FFT analysis without requiring RECORD_AUDIO permission.
 */
@OptIn(UnstableApi::class)
class SpectrumTapProcessor(
    private val ringBufferSize: Int = 16384
) : BaseAudioProcessor() {

    private val lock = Any()
    private val ringBuffer = FloatArray(ringBufferSize)
    private var writePos = 0

    @Volatile
    var sampleRateHz: Int = 44100
        private set

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            return AudioFormat.NOT_SET
        }
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        tapSamples(inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN), inputAudioFormat)

        val outBuffer = replaceOutputBuffer(remaining)
        outBuffer.put(inputBuffer)
        outBuffer.flip()
    }

    override fun onFlush() {
        clearBuffer()
    }

    override fun onReset() {
        clearBuffer()
    }

    fun clearBuffer() {
        synchronized(lock) {
            ringBuffer.fill(0f)
            writePos = 0
        }
    }

    fun copyLatestSamples(destination: FloatArray): Int {
        val count = minOf(destination.size, ringBufferSize)
        synchronized(lock) {
            var readPos = (writePos - count + ringBufferSize) % ringBufferSize
            for (i in 0 until count) {
                destination[i] = ringBuffer[readPos]
                readPos = (readPos + 1) % ringBufferSize
            }
        }
        return sampleRateHz
    }

    private fun tapSamples(buffer: ByteBuffer, format: AudioFormat) {
        val channels = format.channelCount.coerceAtLeast(1)
        when (format.encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameBytes = channels * 2
                val frameCount = buffer.remaining() / frameBytes
                if (frameCount <= 0) return

                synchronized(lock) {
                    for (f in 0 until frameCount) {
                        var sum = 0f
                        for (c in 0 until channels) {
                            sum += buffer.getShort().toFloat() / 32768f
                        }
                        ringBuffer[writePos] = sum / channels
                        writePos = (writePos + 1) % ringBufferSize
                    }
                }
            }

            C.ENCODING_PCM_FLOAT -> {
                val frameBytes = channels * 4
                val frameCount = buffer.remaining() / frameBytes
                if (frameCount <= 0) return

                synchronized(lock) {
                    for (f in 0 until frameCount) {
                        var sum = 0f
                        for (c in 0 until channels) {
                            sum += buffer.getFloat().coerceIn(-1f, 1f)
                        }
                        ringBuffer[writePos] = sum / channels
                        writePos = (writePos + 1) % ringBufferSize
                    }
                }
            }
        }
    }
}
