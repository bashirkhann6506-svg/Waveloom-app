package com.waveloom.studio.core.render

import android.opengl.GLES30
import com.waveloom.studio.core.model.ImageRole
import com.waveloom.studio.core.model.LayerNode
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

class ImageLayerDrawer {

    private var imageProgram = 0
    private var blurProgram = 0

    private val quadBuffer = GlUtils.createFloatBuffer(
        floatArrayOf(
            // x,   y,   u,   v
            -1f, -1f, 0f, 1f,
             1f, -1f, 1f, 1f,
            -1f,  1f, 0f, 0f,
             1f,  1f, 1f, 0f
        )
    )

    private val blurFboA = FboTarget()
    private val blurFboB = FboTarget()

    // Image shader uniforms
    private var uCenter = 0
    private var uHalfSize = 0
    private var uScale = 0
    private var uRotationRad = 0
    private var uCanvasAspect = 0
    private var uTexture = 0
    private var uTexAspect = 0
    private var uQuadAspect = 0
    private var uCropToFill = 0
    private var uBrightness = 0
    private var uFlipY = 0

    // Blur shader uniforms
    private var uBlurTexture = 0
    private var uBlurTexelOffset = 0
    private var uBlurFlipY = 0

    fun init() {
        imageProgram = GlUtils.createProgram(Shaders.IMAGE_VERTEX, Shaders.IMAGE_FRAGMENT)
        uCenter = GLES30.glGetUniformLocation(imageProgram, "uCenter")
        uHalfSize = GLES30.glGetUniformLocation(imageProgram, "uHalfSize")
        uScale = GLES30.glGetUniformLocation(imageProgram, "uScale")
        uRotationRad = GLES30.glGetUniformLocation(imageProgram, "uRotationRad")
        uCanvasAspect = GLES30.glGetUniformLocation(imageProgram, "uCanvasAspect")
        uTexture = GLES30.glGetUniformLocation(imageProgram, "uTexture")
        uTexAspect = GLES30.glGetUniformLocation(imageProgram, "uTexAspect")
        uQuadAspect = GLES30.glGetUniformLocation(imageProgram, "uQuadAspect")
        uCropToFill = GLES30.glGetUniformLocation(imageProgram, "uCropToFill")
        uBrightness = GLES30.glGetUniformLocation(imageProgram, "uBrightness")
        uFlipY = GLES30.glGetUniformLocation(imageProgram, "uFlipY")

        blurProgram = GlUtils.createProgram(Shaders.BLUR_VERTEX, Shaders.BLUR_FRAGMENT)
        uBlurTexture = GLES30.glGetUniformLocation(blurProgram, "uTexture")
        uBlurTexelOffset = GLES30.glGetUniformLocation(blurProgram, "uTexelOffset")
        uBlurFlipY = GLES30.glGetUniformLocation(blurProgram, "uFlipY")
    }

    fun draw(
        layer: LayerNode.ImageLayer,
        texture: GlTexture,
        canvasAspect: Float,
        viewportX: Int,
        viewportY: Int,
        viewportW: Int,
        viewportH: Int,
        beatEnvelope: Float,
        timeSec: Float
    ) {
        val reaction = layer.beatReaction

        val zoomMul = if (reaction.zoomEnabled) {
            val shaped = beatEnvelope.pow(1f / reaction.zoomSpeed.coerceIn(0.35f, 2.5f))
            1f + shaped * reaction.zoomAmount
        } else 1f

        val beatRotDeg = if (reaction.rotateEnabled) {
            sin(timeSec * reaction.rotateSpeed * 6.0f) * beatEnvelope * reaction.rotateAmount * 18f
        } else 0f

        val shakeAmp = if (reaction.shakeEnabled) beatEnvelope * reaction.shakeAmount * 0.06f else 0f
        val shakeX = sin(timeSec * reaction.shakeSpeed * 37.0f) * shakeAmp
        val shakeY = cos(timeSec * reaction.shakeSpeed * 43.0f) * shakeAmp

        val halfW: Float
        val halfH: Float
        val quadAspect: Float
        if (layer.role == ImageRole.BACKGROUND) {
            halfW = canvasAspect
            halfH = 1f
            quadAspect = canvasAspect
        } else {
            halfW = 1f
            halfH = 1f
            quadAspect = 1f
        }

        val blurAmount = layer.blur.coerceIn(0f, 1f)
        var drawTexId = texture.id
        var flipY = 0

        if (blurAmount > 0.02f) {
            drawTexId = applyBlur(texture, blurAmount)
            flipY = 1
            // Restore canvas framebuffer and viewport
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(viewportX, viewportY, viewportW, viewportH)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        drawQuad(
            textureId = drawTexId,
            texAspect = texture.aspect,
            quadAspect = quadAspect,
            centerX = layer.x + shakeX,
            centerY = layer.y + shakeY,
            halfW = halfW,
            halfH = halfH,
            scale = layer.scale * zoomMul,
            rotationRad = Math.toRadians((layer.rotationDeg + beatRotDeg).toDouble()).toFloat(),
            canvasAspect = canvasAspect,
            cropToFill = layer.cropToFill,
            brightness = layer.brightness,
            flipY = flipY
        )
    }

    fun drawTexturedQuad(
        texture: GlTexture,
        centerX: Float,
        centerY: Float,
        halfW: Float,
        halfH: Float,
        scale: Float,
        rotationDeg: Float,
        canvasAspect: Float
    ) {
        drawQuad(
            textureId = texture.id,
            texAspect = texture.aspect,
            quadAspect = if (halfH > 0f) halfW / halfH else 1f,
            centerX = centerX,
            centerY = centerY,
            halfW = halfW,
            halfH = halfH,
            scale = scale,
            rotationRad = Math.toRadians(rotationDeg.toDouble()).toFloat(),
            canvasAspect = canvasAspect,
            cropToFill = true,
            brightness = 1f,
            flipY = 0
        )
    }

    private fun drawQuad(
        textureId: Int,
        texAspect: Float,
        quadAspect: Float,
        centerX: Float,
        centerY: Float,
        halfW: Float,
        halfH: Float,
        scale: Float,
        rotationRad: Float,
        canvasAspect: Float,
        cropToFill: Boolean,
        brightness: Float,
        flipY: Int
    ) {
        GLES30.glUseProgram(imageProgram)
        GLES30.glUniform2f(uCenter, centerX, centerY)
        GLES30.glUniform2f(uHalfSize, halfW, halfH)
        GLES30.glUniform1f(uScale, scale)
        GLES30.glUniform1f(uRotationRad, rotationRad)
        GLES30.glUniform1f(uCanvasAspect, canvasAspect)
        GLES30.glUniform1f(uTexAspect, texAspect)
        GLES30.glUniform1f(uQuadAspect, quadAspect)
        GLES30.glUniform1i(uCropToFill, if (cropToFill) 1 else 0)
        GLES30.glUniform1f(uBrightness, brightness)
        GLES30.glUniform1i(uFlipY, flipY)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glUniform1i(uTexture, 0)

        bindQuadAttributes()
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        disableQuadAttributes()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun applyBlur(texture: GlTexture, blurAmount: Float): Int {
        val fboW = 240
        val fboH = (fboW / texture.aspect).toInt().coerceIn(96, 360)
        blurFboA.ensureSize(fboW, fboH)
        blurFboB.ensureSize(fboW, fboH)

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(blurProgram)
        GLES30.glViewport(0, 0, fboW, fboH)
        bindQuadAttributes()

        val passes = if (blurAmount > 0.5f) 3 else 2
        val radius = 1.0f + blurAmount * 3.8f
        var inputTex = texture.id
        var flipInput = 1

        for (p in 0 until passes) {
            val stepScale = radius * (1f + p * 0.45f)

            // Horizontal pass -> blurFboA
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboA.fboId)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, inputTex)
            GLES30.glUniform1i(uBlurTexture, 0)
            GLES30.glUniform2f(uBlurTexelOffset, stepScale / fboW.toFloat(), 0f)
            GLES30.glUniform1i(uBlurFlipY, flipInput)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

            // Vertical pass -> blurFboB
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blurFboB.fboId)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, blurFboA.textureId)
            GLES30.glUniform2f(uBlurTexelOffset, 0f, stepScale / fboH.toFloat())
            GLES30.glUniform1i(uBlurFlipY, 0)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

            inputTex = blurFboB.textureId
            flipInput = 0
        }

        disableQuadAttributes()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return blurFboB.textureId
    }

    private fun bindQuadAttributes() {
        quadBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)

        quadBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)
    }

    private fun disableQuadAttributes() {
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    fun release() {
        blurFboA.release()
        blurFboB.release()
        if (imageProgram != 0) GLES30.glDeleteProgram(imageProgram)
        if (blurProgram != 0) GLES30.glDeleteProgram(blurProgram)
        imageProgram = 0
        blurProgram = 0
    }
}
