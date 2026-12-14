package com.waveloom.studio.core.render

import android.graphics.Color
import android.opengl.GLES30
import com.waveloom.studio.core.model.LayerNode
import com.waveloom.studio.core.model.VisualizerStyle
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class VisualizerDrawer {

    private var program = 0
    private var uCenter = 0
    private var uScale = 0
    private var uRotationRad = 0
    private var uCanvasAspect = 0
    private var uColor = 0
    private var uMode = 0
    private var uSoftness = 0

    // 5 floats per vertex: isoX, isoY, uvX, uvY, aspect
    private var vertexArray = FloatArray(5 * 4096)
    private var vertexBuffer: FloatBuffer = allocateBuffer(vertexArray.size)

    fun init() {
        program = GlUtils.createProgram(Shaders.VISUALIZER_VERTEX, Shaders.VISUALIZER_FRAGMENT)
        uCenter = GLES30.glGetUniformLocation(program, "uCenter")
        uScale = GLES30.glGetUniformLocation(program, "uScale")
        uRotationRad = GLES30.glGetUniformLocation(program, "uRotationRad")
        uCanvasAspect = GLES30.glGetUniformLocation(program, "uCanvasAspect")
        uColor = GLES30.glGetUniformLocation(program, "uColor")
        uMode = GLES30.glGetUniformLocation(program, "uMode")
        uSoftness = GLES30.glGetUniformLocation(program, "uSoftness")
    }

    fun draw(
        layer: LayerNode.VisualizerLayer,
        spectrum: FloatArray,
        canvasAspect: Float
    ) {
        if (spectrum.isEmpty()) return

        val r = Color.red(layer.colorArgb) / 255f
        val g = Color.green(layer.colorArgb) / 255f
        val b = Color.blue(layer.colorArgb) / 255f
        val a = Color.alpha(layer.colorArgb) / 255f

        GLES30.glUseProgram(program)
        GLES30.glUniform2f(uCenter, layer.x, layer.y)
        GLES30.glUniform1f(uScale, layer.scale)
        GLES30.glUniform1f(uRotationRad, Math.toRadians(layer.rotationDeg.toDouble()).toFloat())
        GLES30.glUniform1f(uCanvasAspect, canvasAspect)
        GLES30.glUniform4f(uColor, r, g, b, a)
        GLES30.glUniform1f(uSoftness, layer.softness)

        when (layer.style) {
            VisualizerStyle.BARS -> {
                GLES30.glUniform1i(uMode, 0)
                drawBars(layer, spectrum, canvasAspect)
            }
            VisualizerStyle.ROUNDED_BARS -> {
                GLES30.glUniform1i(uMode, 1)
                drawBars(layer, spectrum, canvasAspect)
            }
            VisualizerStyle.FILLED_WAVE -> {
                GLES30.glUniform1i(uMode, 2)
                drawFilledWave(layer, spectrum, canvasAspect)
            }
            VisualizerStyle.LINE -> {
                GLES30.glUniform1i(uMode, 2)
                drawLine(layer, spectrum, canvasAspect)
            }
            VisualizerStyle.CIRCLE -> {
                GLES30.glUniform1i(uMode, 2)
                drawCircle(layer, spectrum, canvasAspect)
            }
        }
    }

    private fun drawBars(
        layer: LayerNode.VisualizerLayer,
        spectrum: FloatArray,
        canvasAspect: Float
    ) {
        val count = spectrum.size
        val totalWidthIso = layer.width.coerceIn(0.1f, 2.0f) * canvasAspect * 2f
        val slotW = totalWidthIso / count
        val barHalfW = (slotW * 0.5f * layer.thickness.coerceIn(0.15f, 0.96f)).coerceAtLeast(0.002f)
        val maxH = layer.height.coerceIn(0.04f, 1.5f) * 2f
        val baseY = -maxH * 0.5f

        val vertexCount = count * 6
        ensureCapacity(vertexCount)

        var idx = 0
        val startX = -totalWidthIso * 0.5f
        for (i in 0 until count) {
            val amp = spectrum[i].coerceIn(0.015f, 1f)
            val barH = max(amp * maxH, barHalfW * 2f)
            val cx = startX + (i + 0.5f) * slotW
            val x0 = cx - barHalfW
            val x1 = cx + barHalfW
            val y0 = baseY
            val y1 = baseY + barH
            val aspect = (barHalfW * 2f) / max(barH, 0.001f)

            idx = writeVertex(idx, x0, y0, -1f, -1f, aspect)
            idx = writeVertex(idx, x1, y0,  1f, -1f, aspect)
            idx = writeVertex(idx, x0, y1, -1f,  1f, aspect)

            idx = writeVertex(idx, x1, y0,  1f, -1f, aspect)
            idx = writeVertex(idx, x1, y1,  1f,  1f, aspect)
            idx = writeVertex(idx, x0, y1, -1f,  1f, aspect)
        }

        submitAndDraw(GLES30.GL_TRIANGLES, vertexCount)
    }

    private fun drawFilledWave(
        layer: LayerNode.VisualizerLayer,
        spectrum: FloatArray,
        canvasAspect: Float
    ) {
        val subdivisions = max(spectrum.size * 3, 128)
        val totalWidthIso = layer.width.coerceIn(0.1f, 2.0f) * canvasAspect * 2f
        val maxH = layer.height.coerceIn(0.04f, 1.5f) * 2f
        val baseY = -maxH * 0.5f
        val startX = -totalWidthIso * 0.5f

        val vertexCount = (subdivisions + 1) * 2
        ensureCapacity(vertexCount)

        var idx = 0
        for (i in 0..subdivisions) {
            val t = i.toFloat() / subdivisions.toFloat()
            val amp = sampleSmooth(spectrum, t).coerceIn(0.01f, 1f)
            val x = startX + t * totalWidthIso
            val topY = baseY + amp * maxH

            idx = writeVertex(idx, x, baseY, t, 0f, 1f)
            idx = writeVertex(idx, x, topY, t, 1f, 1f)
        }

        submitAndDraw(GLES30.GL_TRIANGLE_STRIP, vertexCount)
    }

    private fun drawLine(
        layer: LayerNode.VisualizerLayer,
        spectrum: FloatArray,
        canvasAspect: Float
    ) {
        val subdivisions = max(spectrum.size * 3, 128)
        val totalWidthIso = layer.width.coerceIn(0.1f, 2.0f) * canvasAspect * 2f
        val maxH = layer.height.coerceIn(0.04f, 1.5f) * 2f
        val baseY = -maxH * 0.5f
        val startX = -totalWidthIso * 0.5f
        val halfStroke = 0.004f + layer.thickness.coerceIn(0f, 1f) * 0.032f

        val xs = FloatArray(subdivisions + 1)
        val ys = FloatArray(subdivisions + 1)
        for (i in 0..subdivisions) {
            val t = i.toFloat() / subdivisions.toFloat()
            xs[i] = startX + t * totalWidthIso
            ys[i] = baseY + sampleSmooth(spectrum, t) * maxH
        }

        val vertexCount = (subdivisions + 1) * 2
        ensureCapacity(vertexCount)

        var idx = 0
        for (i in 0..subdivisions) {
            val prev = max(0, i - 1)
            val next = min(subdivisions, i + 1)
            val dx = xs[next] - xs[prev]
            val dy = ys[next] - ys[prev]
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-5f)
            val nx = -dy / len
            val ny = dx / len

            idx = writeVertex(idx, xs[i] - nx * halfStroke, ys[i] - ny * halfStroke, 0f, -1f, 1f)
            idx = writeVertex(idx, xs[i] + nx * halfStroke, ys[i] + ny * halfStroke, 0f, 1f, 1f)
        }

        submitAndDraw(GLES30.GL_TRIANGLE_STRIP, vertexCount)
    }

    private fun drawCircle(
        layer: LayerNode.VisualizerLayer,
        spectrum: FloatArray,
        canvasAspect: Float
    ) {
        val subdivisions = max(spectrum.size * 3, 144)
        val baseRadius = layer.width.coerceIn(0.12f, 1.5f) * min(canvasAspect, 1f) * 0.55f
        val maxDisp = layer.height.coerceIn(0.04f, 1.2f) * 0.75f
        val ringThickness = 0.008f + layer.thickness.coerceIn(0f, 1f) * 0.04f

        val vertexCount = (subdivisions + 1) * 2
        ensureCapacity(vertexCount)

        var idx = 0
        for (i in 0..subdivisions) {
            val t = (i % subdivisions).toFloat() / subdivisions.toFloat()
            val angle = t * (2.0 * PI).toFloat()
            // Symmetrical wrap so start & end join seamlessly
            val symT = if (t <= 0.5f) t * 2f else (1f - t) * 2f
            val amp = sampleSmooth(spectrum, symT)

            val innerR = (baseRadius - ringThickness * 0.5f).coerceAtLeast(0.02f)
            val outerR = baseRadius + ringThickness * 0.5f + amp * maxDisp
            val cx = cos(angle)
            val sy = sin(angle)

            idx = writeVertex(idx, cx * innerR, sy * innerR, t, -1f, 1f)
            idx = writeVertex(idx, cx * outerR, sy * outerR, t, 1f, 1f)
        }

        submitAndDraw(GLES30.GL_TRIANGLE_STRIP, vertexCount)
    }

    private fun sampleSmooth(spectrum: FloatArray, t: Float): Float {
        if (spectrum.size == 1) return spectrum[0]
        val pos = t.coerceIn(0f, 1f) * (spectrum.size - 1)
        val i0 = pos.toInt().coerceIn(0, spectrum.lastIndex)
        val i1 = (i0 + 1).coerceIn(0, spectrum.lastIndex)
        val frac = pos - i0
        // Smoothstep cosine blend for silky wave interpolation
        val mu = (1f - cos(frac * PI.toFloat())) * 0.5f
        return spectrum[i0] * (1f - mu) + spectrum[i1] * mu
    }

    private fun writeVertex(
        offset: Int,
        x: Float,
        y: Float,
        u: Float,
        v: Float,
        aspect: Float
    ): Int {
        vertexArray[offset] = x
        vertexArray[offset + 1] = y
        vertexArray[offset + 2] = u
        vertexArray[offset + 3] = v
        vertexArray[offset + 4] = aspect
        return offset + 5
    }

    private fun ensureCapacity(vertexCount: Int) {
        val neededFloats = vertexCount * 5
        if (vertexArray.size < neededFloats) {
            vertexArray = FloatArray(neededFloats)
            vertexBuffer = allocateBuffer(neededFloats)
        }
    }

    private fun submitAndDraw(primitive: Int, vertexCount: Int) {
        vertexBuffer.clear()
        vertexBuffer.put(vertexArray, 0, vertexCount * 5)
        vertexBuffer.position(0)

        val stride = 20
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, stride, vertexBuffer)

        vertexBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, stride, vertexBuffer)

        vertexBuffer.position(4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, stride, vertexBuffer)

        GLES30.glDrawArrays(primitive, 0, vertexCount)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
    }

    private fun allocateBuffer(floatCount: Int): FloatBuffer =
        ByteBuffer.allocateDirect(floatCount * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    fun release() {
        if (program != 0) {
            GLES30.glDeleteProgram(program)
            program = 0
        }
    }
}
