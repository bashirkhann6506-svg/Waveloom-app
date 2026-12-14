package com.waveloom.studio.core.render

import android.graphics.Color
import android.opengl.GLES30
import com.waveloom.studio.core.model.EffectType
import com.waveloom.studio.core.model.LayerNode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class EffectLayerDrawer {

    private var vignetteProgram = 0
    private var uVigIntensity = 0
    private var uVigColor = 0
    private var uVigAspect = 0

    private var glowProgram = 0
    private var uGlowIntensity = 0
    private var uGlowColor = 0
    private var uGlowCenter = 0
    private var uGlowScale = 0
    private var uGlowAspect = 0

    private var particleProgram = 0
    private var uPartColor = 0

    private val quadBuffer = GlUtils.createFloatBuffer(
        floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f
        )
    )

    private val particleCount = 96
    private val particleSeeds = FloatArray(particleCount * 4) { i ->
        // Deterministic pseudo-random seeds [0, 1]
        val h = kotlin.math.abs(sin((i + 1) * 12.9898f) * 43758.5453f)
        h - h.toInt()
    }
    private val particleData = FloatArray(particleCount * 4)
    private val particleBuffer: FloatBuffer = ByteBuffer.allocateDirect(particleData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    fun init() {
        vignetteProgram = GlUtils.createProgram(Shaders.EFFECT_VERTEX, Shaders.VIGNETTE_FRAGMENT)
        uVigIntensity = GLES30.glGetUniformLocation(vignetteProgram, "uIntensity")
        uVigColor = GLES30.glGetUniformLocation(vignetteProgram, "uColor")
        uVigAspect = GLES30.glGetUniformLocation(vignetteProgram, "uCanvasAspect")

        glowProgram = GlUtils.createProgram(Shaders.EFFECT_VERTEX, Shaders.GLOW_FRAGMENT)
        uGlowIntensity = GLES30.glGetUniformLocation(glowProgram, "uIntensity")
        uGlowColor = GLES30.glGetUniformLocation(glowProgram, "uColor")
        uGlowCenter = GLES30.glGetUniformLocation(glowProgram, "uCenter")
        uGlowScale = GLES30.glGetUniformLocation(glowProgram, "uScale")
        uGlowAspect = GLES30.glGetUniformLocation(glowProgram, "uCanvasAspect")

        particleProgram = GlUtils.createProgram(Shaders.PARTICLE_VERTEX, Shaders.PARTICLE_FRAGMENT)
        uPartColor = GLES30.glGetUniformLocation(particleProgram, "uColor")
    }

    fun draw(
        layer: LayerNode.EffectLayer,
        canvasAspect: Float,
        viewportHeight: Int,
        beatEnvelope: Float,
        timeSec: Float
    ) {
        val r = Color.red(layer.colorArgb) / 255f
        val g = Color.green(layer.colorArgb) / 255f
        val b = Color.blue(layer.colorArgb) / 255f

        when (layer.effectType) {
            EffectType.VIGNETTE -> {
                val boost = if (layer.beatReactive) 1f + beatEnvelope * 0.25f else 1f
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glUseProgram(vignetteProgram)
                GLES30.glUniform1f(uVigIntensity, (layer.intensity * boost).coerceIn(0f, 1f))
                GLES30.glUniform3f(uVigColor, r, g, b)
                GLES30.glUniform1f(uVigAspect, canvasAspect)
                drawQuad()
            }

            EffectType.GLOW -> {
                val pulse = if (layer.beatReactive) 0.65f + beatEnvelope * 0.85f else 1f
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                GLES30.glUseProgram(glowProgram)
                GLES30.glUniform1f(uGlowIntensity, layer.intensity * pulse)
                GLES30.glUniform3f(uGlowColor, r, g, b)
                GLES30.glUniform2f(uGlowCenter, layer.x, layer.y)
                GLES30.glUniform1f(uGlowScale, layer.scale)
                GLES30.glUniform1f(uGlowAspect, canvasAspect)
                drawQuad()
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }

            EffectType.PARTICLES -> {
                drawParticles(layer, r, g, b, viewportHeight, beatEnvelope, timeSec)
            }
        }
    }

    private fun drawParticles(
        layer: LayerNode.EffectLayer,
        r: Float,
        g: Float,
        b: Float,
        viewportHeight: Int,
        beatEnvelope: Float,
        timeSec: Float
    ) {
        val beatBoost = if (layer.beatReactive) beatEnvelope else 0f
        val baseSizePx = (viewportHeight * 0.012f).coerceIn(5f, 22f)

        for (i in 0 until particleCount) {
            val s0 = particleSeeds[i * 4]
            val s1 = particleSeeds[i * 4 + 1]
            val s2 = particleSeeds[i * 4 + 2]
            val s3 = particleSeeds[i * 4 + 3]

            val angle = s0 * (2.0 * PI).toFloat() + timeSec * 0.08f * layer.speed * (s2 - 0.5f)
            val cycle = (s1 + timeSec * 0.08f * layer.speed * (0.4f + s2)) % 1.0f
            val radial = cycle * (1.35f + beatBoost * 0.14f)

            val px = layer.x + cos(angle) * radial * layer.scale
            val py = layer.y + sin(angle) * radial * layer.scale
            val size = baseSizePx * (0.45f + s3 * 0.95f) * (1f + beatBoost * 0.55f)
            val lifeAlpha = sin(cycle * PI.toFloat()).coerceIn(0f, 1f)
            val alpha = lifeAlpha * layer.intensity * (0.45f + beatBoost * 0.55f)

            val out = i * 4
            particleData[out] = px
            particleData[out + 1] = py
            particleData[out + 2] = size
            particleData[out + 3] = alpha
        }

        particleBuffer.clear()
        particleBuffer.put(particleData)
        particleBuffer.position(0)

        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(particleProgram)
        GLES30.glUniform3f(uPartColor, r, g, b)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, particleBuffer)
        particleBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, 16, particleBuffer)
        particleBuffer.position(3)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 16, particleBuffer)

        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, particleCount)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun drawQuad() {
        quadBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)
        quadBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    fun release() {
        if (vignetteProgram != 0) GLES30.glDeleteProgram(vignetteProgram)
        if (glowProgram != 0) GLES30.glDeleteProgram(glowProgram)
        if (particleProgram != 0) GLES30.glDeleteProgram(particleProgram)
        vignetteProgram = 0
        glowProgram = 0
        particleProgram = 0
    }
}
