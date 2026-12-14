package com.waveloom.studio.core.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.waveloom.studio.core.model.LayerNode
import com.waveloom.studio.core.model.TextFont
import com.waveloom.studio.core.model.TextSource
import kotlin.math.ceil
import kotlin.math.max

class TextLayerDrawer {

    private data class CacheKey(
        val text: String,
        val font: TextFont,
        val colorArgb: Int,
        val glowColorArgb: Int,
        val glowRadius: Float,
        val fontSizeSp: Float
    )

    private data class CacheEntry(
        val key: CacheKey,
        val texture: GlTexture
    )

    private val cache = mutableMapOf<String, CacheEntry>()

    fun draw(
        layer: LayerNode.TextLayer,
        trackTitle: String,
        trackArtist: String,
        canvasAspect: Float,
        imageDrawer: ImageLayerDrawer
    ) {
        val resolvedText = when (layer.textSource) {
            TextSource.TRACK_TITLE -> trackTitle
            TextSource.TRACK_ARTIST -> trackArtist
            TextSource.TITLE_AND_ARTIST -> "$trackTitle — $trackArtist"
            TextSource.CUSTOM -> layer.customText
        }.ifBlank { "WaveLoom" }

        val key = CacheKey(
            text = resolvedText,
            font = layer.font,
            colorArgb = layer.colorArgb,
            glowColorArgb = layer.glowColorArgb,
            glowRadius = layer.glowRadius,
            fontSizeSp = layer.fontSizeSp
        )

        val existing = cache[layer.id]
        val texture = if (existing != null && existing.key == key) {
            existing.texture
        } else {
            existing?.let { GlUtils.deleteTexture(it.texture.id) }
            val bmp = renderTextBitmap(key)
            val uploaded = GlUtils.uploadBitmap(bmp)
            bmp.recycle()
            cache[layer.id] = CacheEntry(key, uploaded)
            uploaded
        }

        // Normalize height proportional to fontSizeSp in virtual canvas space
        val halfH = (layer.fontSizeSp / 180f).coerceIn(0.05f, 0.45f)
        val halfW = halfH * texture.aspect

        imageDrawer.drawTexturedQuad(
            texture = texture,
            centerX = layer.x,
            centerY = layer.y,
            halfW = halfW,
            halfH = halfH,
            scale = layer.scale,
            rotationDeg = layer.rotationDeg,
            canvasAspect = canvasAspect
        )
    }

    private fun renderTextBitmap(key: CacheKey): Bitmap {
        val typeface = when (key.font) {
            TextFont.MODERN_SANS -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            TextFont.CONDENSED_DISPLAY -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
            TextFont.EDITORIAL_SERIF -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            TextFont.STUDIO_MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        val pxSize = (key.fontSizeSp * 3.2f).coerceIn(36f, 160f)
        val pad = (pxSize * 0.45f + key.glowRadius * 48f).toInt().coerceIn(24, 96)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = pxSize
            color = key.colorArgb
            textAlign = Paint.Align.CENTER
            if (key.glowRadius > 0.01f) {
                setShadowLayer(
                    (key.glowRadius * 34f).coerceIn(1f, 40f),
                    0f,
                    0f,
                    key.glowColorArgb
                )
            }
        }

        val textWidth = ceil(paint.measureText(key.text)).toInt().coerceAtLeast(16)
        val fm = paint.fontMetrics
        val textHeight = ceil(fm.descent - fm.ascent).toInt().coerceAtLeast(16)

        val width = (textWidth + pad * 2).coerceIn(64, 2048)
        val height = (textHeight + pad * 2).coerceIn(64, 512)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val baselineY = (height * 0.5f) - ((fm.ascent + fm.descent) * 0.5f)

        // Draw twice when glow is strong for richer bloom
        if (key.glowRadius > 0.15f) {
            canvas.drawText(key.text, width * 0.5f, max(baselineY, pxSize), paint)
        }
        canvas.drawText(key.text, width * 0.5f, baselineY, paint)
        return bitmap
    }

    fun release() {
        cache.values.forEach { GlUtils.deleteTexture(it.texture.id) }
        cache.clear()
    }
}
