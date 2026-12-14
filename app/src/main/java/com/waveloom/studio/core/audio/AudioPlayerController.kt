package com.waveloom.studio.core.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.waveloom.studio.core.fft.BeatDetector
import com.waveloom.studio.core.fft.FftEngine
import com.waveloom.studio.core.fft.SpectrumProcessor
import com.waveloom.studio.core.model.AnalysisFrame
import com.waveloom.studio.core.model.AudioPlaybackState
import com.waveloom.studio.core.model.BeatSettings
import com.waveloom.studio.core.model.SpectrumSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates Media3 ExoPlayer playback, offline SAF audio selection, real-time FFT spectrum
 * extraction, and independent beat detection at 60fps.
 */
@OptIn(UnstableApi::class)
class AudioPlayerController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val spectrumTap = SpectrumTapProcessor()
    private val fftEngine = FftEngine(fftSize = 4096)
    private val spectrumProcessor = SpectrumProcessor()
    private val beatDetector = BeatDetector()

    private val pcmScratch = FloatArray(fftEngine.fftSize)
    private val magnitudesScratch = FloatArray(fftEngine.fftSize / 2)

    private val _playbackState = MutableStateFlow(AudioPlaybackState())
    val playbackState: StateFlow<AudioPlaybackState> = _playbackState.asStateFlow()

    private val _spectrumSettings = MutableStateFlow(SpectrumSettings())
    val spectrumSettings: StateFlow<SpectrumSettings> = _spectrumSettings.asStateFlow()

    private val _beatSettings = MutableStateFlow(BeatSettings())
    val beatSettings: StateFlow<BeatSettings> = _beatSettings.asStateFlow()

    private val _analysisFrame = MutableStateFlow(AnalysisFrame())
    val analysisFrame: StateFlow<AnalysisFrame> = _analysisFrame.asStateFlow()

    private val exoPlayer: ExoPlayer
    private var tickerJob: Job? = null

    init {
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(spectrumTap))
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        exoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playbackState.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(state: Int) {
                val duration = exoPlayer.duration.takeIf { it > 0L }
                    ?: _playbackState.value.track.durationMs
                _playbackState.update {
                    it.copy(
                        isReady = state == Player.STATE_READY || state == Player.STATE_ENDED,
                        durationMs = duration
                    )
                }
            }
        })

        startAnalysisLoop()
    }

    fun loadSong(uri: Uri) {
        try {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some document providers only grant transient read access
        }

        scope.launch {
            val metadata = AudioMetadataReader.read(appContext, uri)
            spectrumTap.clearBuffer()
            spectrumProcessor.reset()
            beatDetector.reset()

            _playbackState.update {
                it.copy(
                    track = metadata,
                    positionMs = 0L,
                    durationMs = metadata.durationMs,
                    isReady = false
                )
            }

            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.play()
        }
    }

    fun togglePlayPause() {
        if (!_playbackState.value.isReady && _playbackState.value.track.uri == null) return
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0L)
            exoPlayer.play()
        } else if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val duration = _playbackState.value.durationMs.coerceAtLeast(0L)
        val target = positionMs.coerceIn(0L, duration)
        spectrumTap.clearBuffer()
        exoPlayer.seekTo(target)
        _playbackState.update { it.copy(positionMs = target) }
    }

    fun updateSpectrumSettings(transform: (SpectrumSettings) -> SpectrumSettings) {
        _spectrumSettings.update { transform(it).clamped() }
    }

    fun updateBeatSettings(transform: (BeatSettings) -> BeatSettings) {
        _beatSettings.update { transform(it).clamped() }
    }

    private fun startAnalysisLoop() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var lastTickNs = System.nanoTime()
            while (isActive) {
                val nowNs = System.nanoTime()
                val deltaMs = ((nowNs - lastTickNs) / 1_000_000f).coerceIn(1f, 50f)
                lastTickNs = nowNs

                val playing = exoPlayer.isPlaying
                val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val playerDuration = exoPlayer.duration.takeIf { it > 0L }
                    ?: _playbackState.value.durationMs
                val sampleRate = spectrumTap.sampleRateHz

                _playbackState.update { state ->
                    if (state.positionMs != currentPos ||
                        state.durationMs != playerDuration ||
                        state.sampleRateHz != sampleRate
                    ) {
                        state.copy(
                            positionMs = currentPos,
                            durationMs = playerDuration,
                            sampleRateHz = sampleRate
                        )
                    } else state
                }

                val specSettings = _spectrumSettings.value
                val beatCfg = _beatSettings.value

                if (playing) {
                    val sr = spectrumTap.copyLatestSamples(pcmScratch)
                    fftEngine.computeMagnitudes(pcmScratch, magnitudesScratch)

                    val bands = spectrumProcessor.process(
                        magnitudes = magnitudesScratch,
                        sampleRateHz = sr,
                        fftSize = fftEngine.fftSize,
                        settings = specSettings
                    )
                    val beat = beatDetector.process(
                        magnitudes = magnitudesScratch,
                        sampleRateHz = sr,
                        fftSize = fftEngine.fftSize,
                        deltaMs = deltaMs,
                        settings = beatCfg
                    )

                    _analysisFrame.value = AnalysisFrame(
                        spectrum = bands,
                        beatEnvelope = beat.envelope,
                        isBeatTriggered = beat.isBeatTriggered,
                        beatBandEnergy = beat.bandEnergy,
                        beatThreshold = beat.threshold
                    )
                } else {
                    val decayedBands = spectrumProcessor.decayTowardsZero(specSettings.smoothing)
                    val decayedBeat = beatDetector.decayWhenPaused(deltaMs)
                    _analysisFrame.value = AnalysisFrame(
                        spectrum = decayedBands,
                        beatEnvelope = decayedBeat.envelope,
                        isBeatTriggered = false,
                        beatBandEnergy = 0f,
                        beatThreshold = 0f
                    )
                }

                delay(16L)
            }
        }
    }

    fun release() {
        tickerJob?.cancel()
        exoPlayer.release()
        scope.cancel()
    }
}
