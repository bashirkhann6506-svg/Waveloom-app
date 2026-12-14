package com.waveloom.studio.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class AspectRatio(
    val label: String,
    val widthRatio: Int,
    val heightRatio: Int
) {
    LANDSCAPE_16_9("16:9", 16, 9),
    PORTRAIT_9_16("9:16", 9, 16),
    SQUARE_1_1("1:1", 1, 1);

    val ratio: Float get() = widthRatio.toFloat() / heightRatio.toFloat()
}

@Serializable
enum class ImageRole {
    BACKGROUND,
    COVER
}

@Serializable
data class BeatReaction(
    val zoomEnabled: Boolean = false,
    val zoomAmount: Float = 0.08f,
    val zoomSpeed: Float = 1.0f,
    val rotateEnabled: Boolean = false,
    val rotateAmount: Float = 0.15f,
    val rotateSpeed: Float = 1.0f,
    val shakeEnabled: Boolean = false,
    val shakeAmount: Float = 0.25f,
    val shakeSpeed: Float = 1.2f
)

@Serializable
enum class VisualizerStyle(val label: String) {
    FILLED_WAVE("Filled Wave"),
    BARS("Bars"),
    ROUNDED_BARS("Rounded Bars"),
    LINE("Line"),
    CIRCLE("Circle")
}

@Serializable
enum class TextSource(val label: String) {
    TRACK_TITLE("Track Title"),
    TRACK_ARTIST("Track Artist"),
    TITLE_AND_ARTIST("Title - Artist"),
    CUSTOM("Custom Text")
}

@Serializable
enum class TextFont(val label: String) {
    MODERN_SANS("Modern Sans"),
    CONDENSED_DISPLAY("Condensed Bold"),
    EDITORIAL_SERIF("Editorial Serif"),
    STUDIO_MONO("Studio Mono")
}

@Serializable
enum class EffectType(val label: String) {
    PARTICLES("Particles"),
    GLOW("Glow"),
    VIGNETTE("Vignette")
}

@Serializable
sealed class LayerNode {
    abstract val id: String
    abstract val name: String
    abstract val visible: Boolean
    abstract val x: Float
    abstract val y: Float
    abstract val scale: Float
    abstract val rotationDeg: Float

    @Serializable
    @SerialName("image")
    data class ImageLayer(
        override val id: String = UUID.randomUUID().toString(),
        override val name: String = "Image Layer",
        override val visible: Boolean = true,
        override val x: Float = 0f,
        override val y: Float = 0f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
        val role: ImageRole = ImageRole.COVER,
        val imagePath: String? = null,
        val useTrackArtwork: Boolean = true,
        val blur: Float = 0f,
        val brightness: Float = 1f,
        val cropToFill: Boolean = true,
        val beatReaction: BeatReaction = BeatReaction()
    ) : LayerNode()

    @Serializable
    @SerialName("visualizer")
    data class VisualizerLayer(
        override val id: String = UUID.randomUUID().toString(),
        override val name: String = "Visualizer",
        override val visible: Boolean = true,
        override val x: Float = 0f,
        override val y: Float = 0f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
        val style: VisualizerStyle = VisualizerStyle.FILLED_WAVE,
        val colorArgb: Int = 0xFFFFFFFF.toInt(),
        val height: Float = 0.28f,
        val width: Float = 0.8f,
        val thickness: Float = 0.5f,
        val softness: Float = 0.25f
    ) : LayerNode()

    @Serializable
    @SerialName("text")
    data class TextLayer(
        override val id: String = UUID.randomUUID().toString(),
        override val name: String = "Text",
        override val visible: Boolean = true,
        override val x: Float = 0f,
        override val y: Float = -0.58f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
        val textSource: TextSource = TextSource.TITLE_AND_ARTIST,
        val customText: String = "WaveLoom Studio",
        val font: TextFont = TextFont.MODERN_SANS,
        val colorArgb: Int = 0xFFFFFFFF.toInt(),
        val glowColorArgb: Int = 0xFF00E5FF.toInt(),
        val glowRadius: Float = 0.35f,
        val fontSizeSp: Float = 26f
    ) : LayerNode()

    @Serializable
    @SerialName("effect")
    data class EffectLayer(
        override val id: String = UUID.randomUUID().toString(),
        override val name: String = "Effect",
        override val visible: Boolean = true,
        override val x: Float = 0f,
        override val y: Float = 0f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
        val effectType: EffectType = EffectType.VIGNETTE,
        val intensity: Float = 0.55f,
        val colorArgb: Int = 0xFF00E5FF.toInt(),
        val speed: Float = 1.0f,
        val beatReactive: Boolean = true
    ) : LayerNode()
}

@Serializable
data class ProjectState(
    val templateName: String = "Default Obsidian Pulse",
    val aspectRatio: AspectRatio = AspectRatio.LANDSCAPE_16_9,
    val spectrumSettings: SpectrumSettings = SpectrumSettings(
        sampleCount = 64,
        minHz = 30f,
        maxHz = 16000f,
        smoothing = 0.72f,
        mirror = false,
        flip = false
    ),
    val beatSettings: BeatSettings = BeatSettings(
        enabled = true,
        minHz = 40f,
        maxHz = 160f,
        sensitivity = 0.55f
    ),
    val layers: List<LayerNode> = emptyList()
)
