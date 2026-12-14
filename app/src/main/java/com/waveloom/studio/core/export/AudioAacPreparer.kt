package com.waveloom.studio.core.export

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class PreparedAudioTrack(
    val sourceFile: File?,
    val sourceUri: Uri?,
    val trackIndex: Int,
    val format: MediaFormat,
    val durationUs: Long,
    val isTemporary: Boolean
)

/**
 * Ensures an MPEG-4 compatible AAC audio track is available for MediaMuxer,
 * passing through existing AAC tracks directly or transcoding MP3/WAV/FLAC/OGG to AAC.
 */
object AudioAacPreparer {

    fun prepareAacTrack(
        context: Context,
        audioUri: Uri,
        tempDir: File,
        isCancelled: () -> Boolean
    ): PreparedAudioTrack {
        val probeExtractor = MediaExtractor()
        var trackIndex = -1
        var format: MediaFormat? = null

        try {
            probeExtractor.setDataSource(context, audioUri, null)
            for (i in 0 until probeExtractor.trackCount) {
                val fmt = probeExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = fmt
                    break
                }
            }
        } finally {
            probeExtractor.release()
        }

        if (trackIndex < 0 || format == null) {
            throw IllegalArgumentException("No audio track found in selected file.")
        }

        val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
            format.getLong(MediaFormat.KEY_DURATION)
        } else 0L

        if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
            return PreparedAudioTrack(
                sourceFile = null,
                sourceUri = audioUri,
                trackIndex = trackIndex,
                format = format,
                durationUs = durationUs,
                isTemporary = false
            )
        }

        val tempAacMp4 = File(tempDir, "temp_aac_${System.currentTimeMillis()}.m4a")
        transcodeToAacMp4(context, audioUri, trackIndex, format, tempAacMp4, isCancelled)

        val aacExtractor = MediaExtractor()
        try {
            aacExtractor.setDataSource(tempAacMp4.absolutePath)
            val aacFormat = aacExtractor.getTrackFormat(0)
            val finalDur = if (aacFormat.containsKey(MediaFormat.KEY_DURATION)) {
                aacFormat.getLong(MediaFormat.KEY_DURATION)
            } else durationUs
            return PreparedAudioTrack(
                sourceFile = tempAacMp4,
                sourceUri = null,
                trackIndex = 0,
                format = aacFormat,
                durationUs = finalDur,
                isTemporary = true
            )
        } finally {
            aacExtractor.release()
        }
    }

    private fun transcodeToAacMp4(
        context: Context,
        audioUri: Uri,
        trackIndex: Int,
        inputFormat: MediaFormat,
        outFile: File,
        isCancelled: () -> Boolean
    ) {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, audioUri, null)
        extractor.selectTrack(trackIndex)

        val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)!!
        val decoder = MediaCodec.createDecoderByType(inputMime)
        decoder.configure(inputFormat, null, null, 0)
        decoder.start()

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerTrack = -1
        var muxerStarted = false

        var decInputDone = false
        var decOutputDone = false
        var encInputDone = false
        var encOutputDone = false

        var sourceChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else 2
        var targetChannels = sourceChannels.coerceIn(1, 2)
        var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else 44100
        var isFloatPcm = false

        val decInfo = MediaCodec.BufferInfo()
        val encInfo = MediaCodec.BufferInfo()
        var totalSamplesFed = 0L

        try {
            while (!encOutputDone && !isCancelled()) {
                // Feed decoder
                if (!decInputDone) {
                    val idx = decoder.dequeueInputBuffer(3000L)
                    if (idx >= 0) {
                        val buf = decoder.getInputBuffer(idx)!!
                        val read = extractor.readSampleData(buf, 0)
                        if (read < 0) {
                            decoder.queueInputBuffer(idx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decInputDone = true
                        } else {
                            decoder.queueInputBuffer(idx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                // Drain decoder -> Feed encoder
                if (!decOutputDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, 3000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = decoder.outputFormat
                            sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            } else sampleRate
                            sourceChannels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            } else sourceChannels
                            targetChannels = sourceChannels.coerceIn(1, 2)
                            val enc = if (fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } else AudioFormat.ENCODING_PCM_16BIT
                            isFloatPcm = (enc == AudioFormat.ENCODING_PCM_FLOAT)
                        }

                        outIdx >= 0 -> {
                            if (encoder == null) {
                                val aacFmt = MediaFormat.createAudioFormat(
                                    MediaFormat.MIMETYPE_AUDIO_AAC,
                                    sampleRate,
                                    targetChannels
                                ).apply {
                                    setInteger(
                                        MediaFormat.KEY_AAC_PROFILE,
                                        MediaCodecInfo.CodecProfileLevel.AACObjectLC
                                    )
                                    setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536)
                                }
                                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                                    configure(aacFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                                    start()
                                }
                                muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                            }

                            val decBuf = decoder.getOutputBuffer(outIdx)
                            if (decBuf != null && decInfo.size > 0) {
                                decBuf.position(decInfo.offset)
                                decBuf.limit(decInfo.offset + decInfo.size)
                                val pcmBytes = convertToTargetChannels16Bit(
                                    decBuf, sourceChannels, targetChannels, isFloatPcm
                                )
                                feedEncoderPcm(encoder!!, pcmBytes, sampleRate, targetChannels, totalSamplesFed) { fedSamples ->
                                    totalSamplesFed += fedSamples
                                }
                            }
                            decoder.releaseOutputBuffer(outIdx, false)

                            if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                decOutputDone = true
                                if (!encInputDone && encoder != null) {
                                    val eosIdx = encoder!!.dequeueInputBuffer(10_000L)
                                    if (eosIdx >= 0) {
                                        val ptsUs = (totalSamplesFed * 1_000_000L) / sampleRate
                                        encoder!!.queueInputBuffer(
                                            eosIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                        encInputDone = true
                                    }
                                }
                            }
                        }
                    }
                }

                // Drain encoder -> Write muxer
                val activeEncoder = encoder
                val activeMuxer = muxer
                if (activeEncoder != null && activeMuxer != null) {
                    val encOutIdx = activeEncoder.dequeueOutputBuffer(encInfo, 3000L)
                    when {
                        encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            muxerTrack = activeMuxer.addTrack(activeEncoder.outputFormat)
                            activeMuxer.start()
                            muxerStarted = true
                        }

                        encOutIdx >= 0 -> {
                            val outBuf = activeEncoder.getOutputBuffer(encOutIdx)
                            if (outBuf != null && encInfo.size > 0 &&
                                (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted
                            ) {
                                outBuf.position(encInfo.offset)
                                outBuf.limit(encInfo.offset + encInfo.size)
                                activeMuxer.writeSampleData(muxerTrack, outBuf, encInfo)
                            }
                            activeEncoder.releaseOutputBuffer(encOutIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encOutputDone = true
                            }
                        }
                    }
                }
            }
        } finally {
            try { decoder.stop() } catch (_: Exception) {}
            try { decoder.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }

        if (isCancelled() && outFile.exists()) {
            outFile.delete()
        }
    }

    private fun convertToTargetChannels16Bit(
        src: ByteBuffer,
        srcChannels: Int,
        dstChannels: Int,
        isFloatPcm: Boolean
    ): ByteArray {
        src.order(ByteOrder.LITTLE_ENDIAN)
        if (!isFloatPcm && srcChannels == dstChannels) {
            val out = ByteArray(src.remaining())
            src.get(out)
            return out
        }
        val bytesPerSample = if (isFloatPcm) 4 else 2
        val frames = src.remaining() / (bytesPerSample * srcChannels)
        val outBuf = ByteBuffer.allocate(frames * 2 * dstChannels).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until frames) {
            var left = 0
            var right = 0
            for (c in 0 until srcChannels) {
                val s = if (isFloatPcm) {
                    (src.getFloat().coerceIn(-1f, 1f) * 32767f).toInt()
                } else {
                    src.getShort().toInt()
                }
                if (c == 0) left = s
                if (c == 1) right = s
            }
            if (dstChannels == 1) {
                outBuf.putShort(left.toShort())
            } else {
                outBuf.putShort(left.toShort())
                outBuf.putShort((if (srcChannels > 1) right else left).toShort())
            }
        }
        return outBuf.array()
    }

    private fun feedEncoderPcm(
        encoder: MediaCodec,
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int,
        startSampleIndex: Long,
        onSamplesFed: (Long) -> Unit
    ) {
        var offset = 0
        val bytesPerFrame = 2 * channels
        var fedSamples = 0L
        while (offset < pcmBytes.size) {
            val inIdx = encoder.dequeueInputBuffer(10_000L)
            if (inIdx < 0) continue
            val inBuf = encoder.getInputBuffer(inIdx)!!
            inBuf.clear()
            val chunkSize = minOf(inBuf.remaining(), pcmBytes.size - offset)
            val alignedChunk = (chunkSize / bytesPerFrame) * bytesPerFrame
            if (alignedChunk <= 0) break
            inBuf.put(pcmBytes, offset, alignedChunk)
            val chunkSamples = (alignedChunk / bytesPerFrame).toLong()
            val ptsUs = ((startSampleIndex + fedSamples) * 1_000_000L) / sampleRate
            encoder.queueInputBuffer(inIdx, 0, alignedChunk, ptsUs, 0)
            offset += alignedChunk
            fedSamples += chunkSamples
        }
        onSamplesFed(fedSamples)
    }
}
