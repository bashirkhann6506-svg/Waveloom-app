package com.waveloom.studio.core.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.opengl.GLES30
import com.waveloom.studio.core.model.AnalysisFrame
import com.waveloom.studio.core.model.LayerNode
import com.waveloom.studio.core.model.ProjectState
import kotlin.math.roundToInt

/**
 * Shared OpenGL ES 3.0 scene renderer used identically by both the live editor preview
 * and the offline MP4 video exporter to guarantee pixel-exact parity.
 */
class SceneRenderer(private val context: Context) {

    private val imageDrawer = ImageLayerDrawer()
    private val visualizerDrawer = VisualizerDrawer()
    private val textDrawer = TextLayerDrawer()
    private val effectDrawer = EffectLayerDrawer()

    private var surfaceWidth = 1
    private var surfaceHeight = 1

    private var fallbackTexture: GlTexture? = null
    private var trackArtTexture: GlTexture? = null
    private var lastTrackArtRef: Bitmap? = null

    private val customImageCache = mutableMapOf<String, GlTexture>()

    fun onSurfaceCreated() {
        imageDrawer.init()
        visualizerDrawer.init()
        effectDrawer.init()

        val fallbackBmp = GlUtils.createFallbackArtworkBitmap(512)
        fallbackTexture = GlUtils.uploadBitmap(fallbackBmp)
        fallbackBmp.recycle()

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
    }

    fun renderFrame(
        project: ProjectState,
        analysis: AnalysisFrame,
        trackTitle: String,
        trackArtist: String,
        trackAlbumArt: Bitmap?,
        timeSec: Float
    ) {
        syncTrackArtwork(trackAlbumArt)

        // Clear outer letterbox area in obsidian studio color
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES30.glClearColor(0.043f, 0.051f, 0.071f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        val canvasAspect = project.aspectRatio.ratio
        val surfaceAspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()

        val vpW: Int
        val vpH: Int
        if (surfaceAspect > canvasAspect) {
            vpH = surfaceHeight
            vpW = (vpH * canvasAspect).roundToInt().coerceAtLeast(1)
        } else {
            vpW = surfaceWidth
            vpH = (vpW / canvasAspect).roundToInt().coerceAtLeast(1)
        }
        val vpX = (surfaceWidth - vpW) / 2
        val vpY = (surfaceHeight - vpH) / 2

        // Clip everything strictly inside the aspect canvas
        GLES30.glViewport(vpX, vpY, vpW, vpH)
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        GLES30.glScissor(vpX, vpY, vpW, vpH)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        for (layer in project.layers) {
            if (!layer.visible) continue
            when (layer) {
                is LayerNode.ImageLayer -> {
                    val tex = resolveImageTexture(layer) ?: continue
                    imageDrawer.draw(
                        layer = layer,
                        texture = tex,
                        canvasAspect = canvasAspect,
                        viewportX = vpX,
                        viewportY = vpY,
                        viewportW = vpW,
                        viewportH = vpH,
                        beatEnvelope = analysis.beatEnvelope,
                        timeSec = timeSec
                    )
                }

                is LayerNode.VisualizerLayer -> {
                    visualizerDrawer.draw(
                        layer = layer,
                        spectrum = analysis.spectrum,
                        canvasAspect = canvasAspect
                    )
                }

                is LayerNode.TextLayer -> {
                    textDrawer.draw(
                        layer = layer,
                        trackTitle = trackTitle,
                        trackArtist = trackArtist,
                        canvasAspect = canvasAspect,
                        imageDrawer = imageDrawer
                    )
                }

                is LayerNode.EffectLayer -> {
                    effectDrawer.draw(
                        layer = layer,
                        canvasAspect = canvasAspect,
                        viewportHeight = vpH,
                        beatEnvelope = analysis.beatEnvelope,
                        timeSec = timeSec
                    )
                }
            }
        }

        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
    }

    private fun syncTrackArtwork(bitmap: Bitmap?) {
        if (bitmap === lastTrackArtRef) return
        trackArtTexture?.let { GlUtils.deleteTexture(it.id) }
        trackArtTexture = null
        lastTrackArtRef = bitmap
        if (bitmap != null && !bitmap.isRecycled) {
            trackArtTexture = GlUtils.uploadBitmap(bitmap)
        }
    }

    private fun resolveImageTexture(layer: LayerNode.ImageLayer): GlTexture? {
        val path = layer.imagePath
        if (!path.isNullOrBlank()) {
            customImageCache[path]?.let { return it }
            val loaded = decodeBitmapFromPathOrUri(path)
            if (loaded != null) {
                val tex = GlUtils.uploadBitmap(loaded)
                loaded.recycle()
                customImageCache[path] = tex
                return tex
            }
        }
        return if (layer.useTrackArtwork) {
            trackArtTexture ?: fallbackTexture
        } else {
            fallbackTexture
        }
    }

    private fun decodeBitmapFromPathOrUri(pathOrUri: String): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
                val uri = Uri.parse(pathOrUri)
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                opts.inSampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, 1440)
                opts.inJustDecodeBounds = false
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } else {
                BitmapFactory.decodeFile(pathOrUri, opts)
                opts.inSampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, 1440)
                opts.inJustDecodeBounds = false
                BitmapFactory.decodeFile(pathOrUri, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w > maxDim || h > maxDim) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    fun release() {
        imageDrawer.release()
        visualizerDrawer.release()
        textDrawer.release()
        effectDrawer.release()
        fallbackTexture?.let { GlUtils.deleteTexture(it.id) }
        fallbackTexture = null
        trackArtTexture?.let { GlUtils.deleteTexture(it.id) }
        trackArtTexture = null
        lastTrackArtRef = null
        customImageCache.values.forEach { GlUtils.deleteTexture(it.id) }
        customImageCache.clear()
    }
}
