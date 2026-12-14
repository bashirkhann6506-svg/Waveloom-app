package com.waveloom.studio.core.export

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/**
 * Streams decoded mono float PCM samples from any Android-supported audio URI sequentially
 * so offline export steps FFT & BeatDetector deterministically with minimal RAM usage.
 */
class OfflinePcmStream(
    context: Context,
    audioUri: Uri
) {
    private val extractor = MediaExtractor()
    private val decoder: MediaCodec

    var sampleRateHz: Int = 44100
        private set
    private var channelCount: Int = 2
    private var isFloatEncoding: Boolean = false

    private var inputDone = false
    private var outputDone = false
    private val bufferInfo = MediaCodec.BufferInfo()

    private var fifo = FloatArray(32768)
    private var fifoStart = 0
    private var fifoSize = 0

    init {
        extractor.setDataSource(context, audioUri, null)
        var audioTrackIdx = -1
        var trackFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                audioTrackIdx = i
                trackFormat = fmt
                break
            }
        }
        if (audioTrackIdx < 0 || trackFormat == null) {
            extractor.release()
            throw IllegalArgumentException("Selected file does not contain an audio track.")
        }

        extractor.selectTrack(audioTrackIdx)
        val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
        sampleRateHz = trackFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
        channelCount = trackFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceAtLeast(1)

        decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(trackFormat, null, null, 0)
        decoder.start()
    }

    fun readIntoWindow(window: FloatArray, advanceSamples: Int) {
        if (advanceSamples <= 0) return

        while (fifoSize < advanceSamples && !outputDone) {
            pumpDecoder()
        }

        val shift = minOf(advanceSamples, window.size)
        if (shift < window.size) {
            System.arraycopy(window, shift, window, 0, window.size - shift)
        }

        val writeOffset = window.size - shift
        for (i in 0 until shift) {
            window[writeOffset + i] = if (fifoSize > 0) popSample() else 0f
        }

        // Discard excess advanceSamples if advanceSamples > window.size
        var remainingDiscard = advanceSamples - shift
        while (remainingDiscard > 0 && fifoSize > 0) {
            popSample()
            remainingDiscard--
        }
    }

    private fun pumpDecoder() {
        if (!inputDone) {
            val inIdx = decoder.dequeueInputBuffer(5000L)
            if (inIdx >= 0) {
                val inputBuf = decoder.getInputBuffer(inIdx)!!
                val read = extractor.readSampleData(inputBuf, 0)
                if (read < 0) {
                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    decoder.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                    extractor.advance()
                }
            }
        }

        val outIdx = decoder.dequeueOutputBuffer(bufferInfo, 5000L)
        when {
            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                val outFmt = decoder.outputFormat
                sampleRateHz = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRateHz)
                channelCount = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount).coerceAtLeast(1)
                val enc = outFmt.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                isFloatEncoding = (enc == AudioFormat.ENCODING_PCM_FLOAT)
            }

            outIdx >= 0 -> {
                val outBuf = decoder.getOutputBuffer(outIdx)
                if (outBuf != null && bufferInfo.size > 0) {
                    outBuf.position(bufferInfo.offset)
                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                    outBuf.order(ByteOrder.LITTLE_ENDIAN)

                    if (isFloatEncoding) {
                        val frames = bufferInfo.size / (4 * channelCount)
                        for (f in 0 until frames) {
                            var sum = 0f
                            for (c in 0 until channelCount) {
                                sum += outBuf.getFloat().coerceIn(-1f, 1f)
                            }
                            pushSample(sum / channelCount)
                        }
                    } else {
                        val frames = bufferInfo.size / (2 * channelCount)
                        for (f in 0 until frames) {
                            var sum = 0f
                            for (c in 0 until channelCount) {
                                sum += outBuf.getShort().toFloat() / 32768f
                            }
                            pushSample(sum / channelCount)
                        }
                    }
                }
                decoder.releaseOutputBuffer(outIdx, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    outputDone = true
                }
            }
        }
    }

    private fun pushSample(sample: Float) {
        if (fifoSize == fifo.size) {
            val grown = FloatArray(fifo.size * 2)
            for (i in 0 until fifoSize) {
                grown[i] = fifo[(fifoStart + i) % fifo.size]
            }
            fifo = grown
            fifoStart = 0
        }
        fifo[(fifoStart + fifoSize) % fifo.size] = sample
        fifoSize++
    }

    private fun popSample(): Float {
        val v = fifo[fifoStart]
        fifoStart = (fifoStart + 1) % fifo.size
        fifoSize--
        return v
    }

    fun release() {
        try {
            decoder.stop()
        } catch (_: Exception) {
        }
        try {
            decoder.release()
        } catch (_: Exception) {
        }
        try {
            extractor.release()
        } catch (_: Exception) {
        }
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultVal: Int): Int =
        if (containsKey(key)) getInteger(key) else defaultVal
}
