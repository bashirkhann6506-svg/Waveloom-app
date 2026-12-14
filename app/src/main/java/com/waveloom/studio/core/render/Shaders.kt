package com.waveloom.studio.core.render

object Shaders {

    const val IMAGE_VERTEX = """#version 300 es
        layout(location = 0) in vec2 aPos;
        layout(location = 1) in vec2 aTexCoord;

        uniform vec2 uCenter;
        uniform vec2 uHalfSize;
        uniform float uScale;
        uniform float uRotationRad;
        uniform float uCanvasAspect;

        out vec2 vTexCoord;

        void main() {
            vec2 local = aPos * uHalfSize * uScale;
            float c = cos(uRotationRad);
            float s = sin(uRotationRad);
            vec2 rotated = vec2(
                local.x * c - local.y * s,
                local.x * s + local.y * c
            );
            vec2 ndc = vec2(rotated.x / uCanvasAspect, rotated.y) + uCenter;
            gl_Position = vec4(ndc, 0.0, 1.0);
            vTexCoord = aTexCoord;
        }
    """

    const val IMAGE_FRAGMENT = """#version 300 es
        precision highp float;

        in vec2 vTexCoord;

        uniform sampler2D uTexture;
        uniform float uTexAspect;
        uniform float uQuadAspect;
        uniform int uCropToFill;
        uniform float uBrightness;
        uniform int uFlipY;

        out vec4 fragColor;

        void main() {
            vec2 uv = vTexCoord;
            if (uFlipY == 1) {
                uv.y = 1.0 - uv.y;
            }

            if (uCropToFill == 1) {
                if (uTexAspect > uQuadAspect) {
                    float scale = uQuadAspect / uTexAspect;
                    uv.x = (uv.x - 0.5) * scale + 0.5;
                } else {
                    float scale = uTexAspect / uQuadAspect;
                    uv.y = (uv.y - 0.5) * scale + 0.5;
                }
            } else {
                if (uTexAspect > uQuadAspect) {
                    float scale = uTexAspect / uQuadAspect;
                    uv.y = (uv.y - 0.5) * scale + 0.5;
                } else {
                    float scale = uQuadAspect / uTexAspect;
                    uv.x = (uv.x - 0.5) * scale + 0.5;
                }
                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                    discard;
                }
            }

            vec4 tex = texture(uTexture, clamp(uv, 0.0, 1.0));
            fragColor = vec4(clamp(tex.rgb * uBrightness, 0.0, 1.0), tex.a);
        }
    """

    const val BLUR_VERTEX = """#version 300 es
        layout(location = 0) in vec2 aPos;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vTexCoord;
        void main() {
            gl_Position = vec4(aPos, 0.0, 1.0);
            vTexCoord = aTexCoord;
        }
    """

    const val BLUR_FRAGMENT = """#version 300 es
        precision highp float;

        in vec2 vTexCoord;
        uniform sampler2D uTexture;
        uniform vec2 uTexelOffset;
        uniform int uFlipY;

        out vec4 fragColor;

        void main() {
            vec2 uv = vTexCoord;
            if (uFlipY == 1) {
                uv.y = 1.0 - uv.y;
            }

            vec4 sum = texture(uTexture, uv) * 0.22702703;
            sum += texture(uTexture, clamp(uv + uTexelOffset * 1.38461538, 0.0, 1.0)) * 0.31621622;
            sum += texture(uTexture, clamp(uv - uTexelOffset * 1.38461538, 0.0, 1.0)) * 0.31621622;
            sum += texture(uTexture, clamp(uv + uTexelOffset * 3.23076923, 0.0, 1.0)) * 0.07027027;
            sum += texture(uTexture, clamp(uv - uTexelOffset * 3.23076923, 0.0, 1.0)) * 0.07027027;
            fragColor = sum;
        }
    """

    const val VISUALIZER_VERTEX = """#version 300 es
        layout(location = 0) in vec2 aLocalIso;
        layout(location = 1) in vec2 aUv;
        layout(location = 2) in float aAspect;

        uniform vec2 uCenter;
        uniform float uScale;
        uniform float uRotationRad;
        uniform float uCanvasAspect;

        out vec2 vUv;
        out float vAspect;

        void main() {
            vec2 scaled = aLocalIso * uScale;
            float c = cos(uRotationRad);
            float s = sin(uRotationRad);
            vec2 rotated = vec2(
                scaled.x * c - scaled.y * s,
                scaled.x * s + scaled.y * c
            );
            vec2 ndc = vec2(rotated.x / uCanvasAspect, rotated.y) + uCenter;
            gl_Position = vec4(ndc, 0.0, 1.0);
            vUv = aUv;
            vAspect = aAspect;
        }
    """

    const val VISUALIZER_FRAGMENT = """#version 300 es
        precision highp float;

        in vec2 vUv;
        in float vAspect;

        uniform vec4 uColor;
        uniform int uMode;      // 0 = rect/bar, 1 = rounded bar, 2 = ribbon/wave/circle edge
        uniform float uSoftness;

        out vec4 fragColor;

        void main() {
            float alpha = 1.0;
            float feather = mix(0.015, 0.42, clamp(uSoftness, 0.0, 1.0));

            if (uMode == 0) {
                vec2 d = abs(vUv);
                float edge = max(d.x, d.y);
                alpha = 1.0 - smoothstep(1.0 - feather, 1.0, edge);
            } else if (uMode == 1) {
                // Rounded box SDF in local aspect-aware space
                vec2 halfExt = vec2(max(vAspect, 0.05), 1.0);
                float radius = min(halfExt.x, halfExt.y) * 0.85;
                vec2 p = vUv * halfExt;
                vec2 q = abs(p) - (halfExt - vec2(radius));
                float dist = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
                alpha = 1.0 - smoothstep(-feather * min(halfExt.x, 1.0), 0.02, dist);
            } else {
                // Edge distance stored in abs(vUv.y) in [0, 1]
                float dist = abs(vUv.y);
                alpha = 1.0 - smoothstep(1.0 - feather, 1.0, dist);
            }

            if (alpha <= 0.002) discard;
            fragColor = vec4(uColor.rgb, uColor.a * alpha);
        }
    """

    const val EFFECT_VERTEX = """#version 300 es
        layout(location = 0) in vec2 aPos;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vUv;
        void main() {
            gl_Position = vec4(aPos, 0.0, 1.0);
            vUv = aTexCoord;
        }
    """

    const val VIGNETTE_FRAGMENT = """#version 300 es
        precision highp float;
        in vec2 vUv;
        uniform float uIntensity;
        uniform vec3 uColor;
        uniform float uCanvasAspect;
        out vec4 fragColor;

        void main() {
            vec2 centered = (vUv - 0.5) * 2.0;
            centered.x *= min(uCanvasAspect, 1.35);
            float dist = length(centered);
            float vignette = smoothstep(0.45, 1.45, dist) * clamp(uIntensity, 0.0, 1.0);
            fragColor = vec4(uColor, vignette * 0.92);
        }
    """

    const val GLOW_FRAGMENT = """#version 300 es
        precision highp float;
        in vec2 vUv;
        uniform float uIntensity;
        uniform vec3 uColor;
        uniform vec2 uCenter;
        uniform float uScale;
        uniform float uCanvasAspect;
        out vec4 fragColor;

        void main() {
            vec2 ndc = vUv * 2.0 - 1.0;
            vec2 diff = ndc - uCenter;
            diff.x *= uCanvasAspect;
            float dist = length(diff) / max(uScale, 0.15);
            float halo = exp(-dist * dist * 2.4) * clamp(uIntensity, 0.0, 1.5);
            fragColor = vec4(uColor * halo, halo * 0.65);
        }
    """

    const val PARTICLE_VERTEX = """#version 300 es
        layout(location = 0) in vec2 aNdcPos;
        layout(location = 1) in float aSizePx;
        layout(location = 2) in float aAlpha;

        out float vAlpha;

        void main() {
            gl_Position = vec4(aNdcPos, 0.0, 1.0);
            gl_PointSize = aSizePx;
            vAlpha = aAlpha;
        }
    """

    const val PARTICLE_FRAGMENT = """#version 300 es
        precision highp float;
        in float vAlpha;
        uniform vec3 uColor;
        out vec4 fragColor;

        void main() {
            vec2 c = gl_PointCoord * 2.0 - 1.0;
            float d = length(c);
            if (d > 1.0) discard;
            float soft = pow(1.0 - d, 1.8) * vAlpha;
            fragColor = vec4(uColor, soft);
        }
    """
}
