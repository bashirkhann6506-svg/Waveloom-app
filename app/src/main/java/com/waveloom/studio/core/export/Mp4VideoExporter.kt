package com.waveloom.studio.core.export

import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.core.content.FileProvider
import com.waveloom.studio.core.fft.BeatDetector
import com.waveloom.studio.core.fft.FftEngine
import com.waveloom.studio.core.fft.SpectrumProcessor
import com.waveloom.studio.core.model.AnalysisFrame
import com.waveloom.studio.core.model.ProjectState
import com.waveloom.studio.core.model.TrackMetadata
import com.waveloom.studio.core.render.SceneRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Frame-accurate offline MP4 exporter combining:
 * - Streaming PCM audio decoding -> deterministic FFT & BeatDetector per video frame
 * - Shared OpenGL ES 3.0 SceneRenderer rendering into MediaCodec's H.264 input Surface via EGL14
 * - MediaMuxer interleaving H.264 video + AAC audio
 */
class Mp4VideoExporter(private val context: Context) {

    private val exportsDir: File
        get() = File(context.cacheDir, "exported_videos").apply { mkdirs() }

    suspend fun export(
        project: ProjectState,
        track: TrackMetadata,
        config: ExportConfig,
        isCancelled: () -> Boolean,
        onProgress: (ExportState.Running) -> Unit
    ): File {
        val audioUri = track.uri ?: throw IllegalStateException("Please pick a song before exporting.")

        // Dedicated single-thread dispatcher preserves EGL14 OpenGL context affinity
        val glDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        return try {
            withContext(glDispatcher) {
                runExport(project, track, audioUri, config, isCancelled, onProgress)
            }
        } finally {
            glDispatcher.close()
        }
    }

    fun copyToUri(sourceFile: File, destUri: Uri) {
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            sourceFile.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: throw IllegalStateException("Unable to write MP4 to selected location.")
    }

    fun createShareVideoIntent(file: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun runExport(
        project: ProjectState,
        track: TrackMetadata,
        audioUri: Uri,
        config: ExportConfig,
        isCancelled: () -> Boolean,
        onProgress: (ExportState.Running) -> Unit
    ): File {
        val safeTitle = track.title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "WaveLoom_Video" }
        val outputFile = File(exportsDir, "${safeTitle}_${System.currentTimeMillis()}.mp4")

        var preparedAudio: PreparedAudioTrack? = null
        var pcmStream: OfflinePcmStream? = null
        var videoEncoder: MediaCodec? = null
        var eglSurface: EglOffscreenSurface? = null
        var sceneRenderer: SceneRenderer? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            onProgress(ExportState.Running(0.02f, "Preparing audio track...", 0, 1))
            preparedAudio = AudioAacPreparer.prepareAacTrack(
                context = context,
                audioUri = audioUri,
                tempDir = exportsDir,
                isCancelled = isCancelled
            )
            if (isCancelled()) throw CancellationException()

            val durationUs = maxOf(preparedAudio.durationUs, track.durationMs * 1000L)
                .coerceAtLeast(1_000_000L)
            val fps = config.fps.fps
            val totalFrames = ((durationUs / 1_000_000.0) * fps).roundToInt().coerceAtLeast(1)

            val (width, height) = config.resolution.dimensionsFor(project.aspectRatio)
            val videoFormat = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                width,
                height
            ).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, config.bitrateFor())
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            val inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            eglSurface = EglOffscreenSurface(inputSurface).apply { makeCurrent() }
            sceneRenderer = SceneRenderer(context).apply {
                onSurfaceCreated()
                onSurfaceChanged(width, height)
            }

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainVideo(endOfStream: Boolean) {
                if (endOfStream) {
                    videoEncoder.signalEndOfInputStream()
                }
                while (true) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }

                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) {
                                throw IllegalStateException("Video encoder format changed after muxer started")
                            }
                            videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                            audioTrackIndex = muxer.addTrack(preparedAudio.format)
                            muxer.start()
                            muxerStarted = true
                        }

                        outIdx >= 0 -> {
                            val encodedData = videoEncoder.getOutputBuffer(outIdx)
                            if (encodedData != null && bufferInfo.size > 0 &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted
                            ) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            pcmStream = OfflinePcmStream(context, audioUri)
            val fftEngine = FftEngine(fftSize = 4096)
            val spectrumProcessor = SpectrumProcessor()
            val beatDetector = BeatDetector()
            val pcmWindow = FloatArray(fftEngine.fftSize)
            val magnitudes = FloatArray(fftEngine.fftSize / 2)

            var samplesConsumed = 0L
            val frameDeltaMs = 1000f / fps.toFloat()

            for (frameIdx in 0 until totalFrames) {
                if (isCancelled()) throw CancellationException()

                val timeSec = frameIdx.toFloat() / fps.toFloat()
                val targetSample = ((frameIdx.toDouble() / fps.toDouble()) * pcmStream.sampleRateHz).toLong()
                val advanceSamples = (targetSample - samplesConsumed).toInt().coerceAtLeast(0)
                if (advanceSamples > 0) {
                    pcmStream.readIntoWindow(pcmWindow, advanceSamples)
                    samplesConsumed += advanceSamples
                }

                fftEngine.computeMagnitudes(pcmWindow, magnitudes)
                val bands = spectrumProcessor.process(
                    magnitudes = magnitudes,
                    sampleRateHz = pcmStream.sampleRateHz,
                    fftSize = fftEngine.fftSize,
                    settings = project.spectrumSettings
                )
                val beat = beatDetector.process(
                    magnitudes = magnitudes,
                    sampleRateHz = pcmStream.sampleRateHz,
                    fftSize = fftEngine.fftSize,
                    deltaMs = frameDeltaMs,
                    settings = project.beatSettings
                )

                val analysis = AnalysisFrame(
                    spectrum = bands,
                    beatEnvelope = beat.envelope,
                    isBeatTriggered = beat.isBeatTriggered,
                    beatBandEnergy = beat.bandEnergy,
                    beatThreshold = beat.threshold
                )

                sceneRenderer.renderFrame(
                    project = project,
                    analysis = analysis,
                    trackTitle = track.title,
                    trackArtist = track.artist,
                    trackAlbumArt = track.albumArt,
                    timeSec = timeSec
                )

                val ptsNs = (frameIdx.toLong() * 1_000_000_000L) / fps.toLong()
                eglSurface.setPresentationTimeNs(ptsNs)
                eglSurface.swapBuffers()

                drainVideo(endOfStream = false)

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    val frac = 0.10f + 0.80f * ((frameIdx + 1).toFloat() / totalFrames.toFloat())
                    onProgress(
                        ExportState.Running(
                            progress = frac,
                            stageLabel = "Rendering ${config.resolution.label} @ ${fps}fps",
                            currentFrame = frameIdx + 1,
                            totalFrames = totalFrames
                        )
                    )
                }
            }

            if (isCancelled()) throw CancellationException()
            drainVideo(endOfStream = true)

            if (muxerStarted && audioTrackIndex >= 0) {
                onProgress(ExportState.Running(0.92f, "Muxing audio track...", totalFrames, totalFrames))
                writeAudioSamples(
                    muxer = muxer,
                    audioTrackIndex = audioTrackIndex,
                    prepared = preparedAudio,
                    maxDurationUs = durationUs,
                    isCancelled = isCancelled
                )
            }

            onProgress(ExportState.Running(1.0f, "Finalizing MP4...", totalFrames, totalFrames))
            return outputFile
        } catch (t: Throwable) {
            if (outputFile.exists()) {
                outputFile.delete()
            }
            throw t
        } finally {
            try { pcmStream?.release() } catch (_: Exception) {}
            try { sceneRenderer?.release() } catch (_: Exception) {}
            try { eglSurface?.release() } catch (_: Exception) {}
            try { videoEncoder?.stop() } catch (_: Exception) {}
            try { videoEncoder?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            if (preparedAudio?.isTemporary == true) {
                preparedAudio.sourceFile?.delete()
            }
        }
    }

    private fun writeAudioSamples(
        muxer: MediaMuxer,
        audioTrackIndex: Int,
        prepared: PreparedAudioTrack,
        maxDurationUs: Long,
        isCancelled: () -> Boolean
    ) {
        val extractor = MediaExtractor()
        try {
            if (prepared.sourceFile != null) {
                extractor.setDataSource(prepared.sourceFile.absolutePath)
            } else if (prepared.sourceUri != null) {
                extractor.setDataSource(context, prepared.sourceUri, null)
            }
            extractor.selectTrack(prepared.trackIndex)

            val buffer = ByteBuffer.allocateDirect(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (!isCancelled()) {
                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTime = extractor.sampleTime
                if (sampleTime > maxDurationUs) break

                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = sampleTime.coerceAtLeast(0L)
                info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0

                muxer.writeSampleData(audioTrackIndex, buffer, info)
                extractor.advance()
            }
        } finally {
            extractor.release()
        }
    }
}
