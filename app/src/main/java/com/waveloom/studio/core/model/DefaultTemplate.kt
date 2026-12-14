package com.waveloom.studio.core.model

object DefaultTemplate {

    fun create(): ProjectState = ProjectState(
        templateName = "Default",
        aspectRatio = AspectRatio.LANDSCAPE_16_9,
        spectrumSettings = SpectrumSettings(
            sampleCount = 64,
            minHz = 30f,
            maxHz = 16000f,
            smoothing = 0.74f,
            mirror = true,
            flip = false
        ),
        beatSettings = BeatSettings(
            enabled = true,
            minHz = 40f,
            maxHz = 160f,
            sensitivity = 0.58f
        ),
        layers = listOf(
            // 1. Blurred background with zoom-on-beat reaction
            LayerNode.ImageLayer(
                id = "default_bg",
                name = "Blurred Background",
                visible = true,
                x = 0f,
                y = 0f,
                scale = 1.08f,
                rotationDeg = 0f,
                role = ImageRole.BACKGROUND,
                useTrackArtwork = true,
                blur = 0.78f,
                brightness = 0.48f,
                cropToFill = true,
                beatReaction = BeatReaction(
                    zoomEnabled = true,
                    zoomAmount = 0.10f,
                    zoomSpeed = 1.0f
                )
            ),
            // 2. Subtle vignette for contrast
            LayerNode.EffectLayer(
                id = "default_vignette",
                name = "Vignette",
                visible = true,
                effectType = EffectType.VIGNETTE,
                intensity = 0.55f,
                colorArgb = 0xFF000000.toInt(),
                speed = 1.0f,
                beatReactive = false
            ),
            // 3. White audio wave on the left
            LayerNode.VisualizerLayer(
                id = "default_wave_left",
                name = "Left White Wave",
                visible = true,
                x = -0.62f,
                y = 0f,
                scale = 1f,
                rotationDeg = 0f,
                style = VisualizerStyle.FILLED_WAVE,
                colorArgb = 0xFFFFFFFF.toInt(),
                height = 0.30f,
                width = 0.52f,
                thickness = 0.55f,
                softness = 0.25f
            ),
            // 4. White audio wave on the right
            LayerNode.VisualizerLayer(
                id = "default_wave_right",
                name = "Right White Wave",
                visible = true,
                x = 0.62f,
                y = 0f,
                scale = 1f,
                rotationDeg = 0f,
                style = VisualizerStyle.FILLED_WAVE,
                colorArgb = 0xFFFFFFFF.toInt(),
                height = 0.30f,
                width = 0.52f,
                thickness = 0.55f,
                softness = 0.25f
            ),
            // 5. Square cover in center
            LayerNode.ImageLayer(
                id = "default_cover",
                name = "Center Cover",
                visible = true,
                x = 0f,
                y = 0f,
                scale = 0.52f,
                rotationDeg = 0f,
                role = ImageRole.COVER,
                useTrackArtwork = true,
                blur = 0f,
                brightness = 1.0f,
                cropToFill = true,
                beatReaction = BeatReaction(
                    zoomEnabled = false,
                    zoomAmount = 0.04f,
                    zoomSpeed = 1.0f
                )
            ),
            // 6. Track Title & Artist caption below center cover
            LayerNode.TextLayer(
                id = "default_title_text",
                name = "Title & Artist",
                visible = true,
                x = 0f,
                y = -0.68f,
                scale = 1f,
                rotationDeg = 0f,
                textSource = TextSource.TITLE_AND_ARTIST,
                customText = "WaveLoom",
                font = TextFont.MODERN_SANS,
                colorArgb = 0xFFFFFFFF.toInt(),
                glowColorArgb = 0xFF00E5FF.toInt(),
                glowRadius = 0.30f,
                fontSizeSp = 24f
            )
        )
    )
}
