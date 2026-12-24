package com.eggfine.hypergo.ui.light

import android.graphics.RuntimeShader
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.data.LightShape
import com.eggfine.hypergo.hook.core.DeviceScene
import com.eggfine.hypergo.ui.ModuleStatus

/**
 * The moving background of the "My device" page, for the page itself and for its preview.
 *
 * [DeviceScene.REFRACTION] and [DeviceScene.FLOW] are the lights of HyperGO; the others are only made for that page.
 */
internal class DeviceSceneRenderer(
    scene: DeviceScene,
    colors: List<Int>,
    shape: LightShape,
    isDark: Boolean
) {
    val shader: RuntimeShader
    private val sizeName: String
    private val timeName: String
    private val startTime: Float

    init {
        val effect = when (scene) {
            DeviceScene.REFRACTION -> LightEffect.REFRACTION
            DeviceScene.FLOW -> LightEffect.FLOW
            else -> null
        }
        if (effect != null) {
            shader = RuntimeShader(if (effect == LightEffect.REFRACTION) LightShaders.REFRACT_STATE else LightShaders.FLOW_STATE)
            sizeName = "uRes"
            timeName = "uTime"
            val light = CustomLight(id = "", name = "", base = effect, colors = colors, shape = shape)
            val look = LightLook.of(effect, LightPlace.PAGE, LightScene.PLAIN, ModuleStatus.ACTIVE, isDark, light)
            startTime = look.startTime
            // It reaches further down than on HyperGO's own pages, whose text starts at the top.
            val own = mapOf(
                "uFade" to floatArrayOf(1.25f, 2.05f),
                "uQuiet" to if (isDark) floatArrayOf(-2f, -1f, 1f, 1.7f) else floatArrayOf(-2f, -1f, 9f, 10f),
                "uTip" to look.value("uTip")?.copyOf()?.also { it[1] = 0.55f * shape.height / LightShape().height }
            )
            look.names.forEachIndexed { i, name -> shader.setFloatUniform(name, own[name] ?: look.values[i]) }
            shader.setFloatUniform("uShift", 0f, 0f)
            shader.setFloatUniform("uForm", 0f, 0f)
            shader.setFloatUniform("uMix", 0f)
        } else {
            shader = RuntimeShader(
                HEAD + when (scene) {
                    DeviceScene.DUST -> DUST
                    DeviceScene.LINES -> LINES
                    DeviceScene.WAVE -> WAVE
                    else -> AURORA
                } + TAIL
            )
            sizeName = "uSize"
            timeName = "uT"
            startTime = 9f
            shader.setFloatUniform("uDark", if (isDark) 1f else 0f)
            colors.zip(listOf("uA", "uB", "uC", "uD")).forEach { (rgb, name) -> shader.setFloatUniform(name, color(rgb)) }
        }
    }

    fun prepare(width: Float, height: Float, seconds: Float) {
        shader.setFloatUniform(sizeName, width, height)
        shader.setFloatUniform(timeName, startTime + seconds)
    }

    private companion object {
        const val HEAD = """
uniform float2 uSize;
uniform float uT;
uniform float uDark;
uniform float3 uA;
uniform float3 uB;
uniform float3 uC;
uniform float3 uD;
"""

        /** Curtains of light that hang from their upper edge. */
        const val AURORA = """
float3 veil(float3 c, float2 p, float t, float i, float3 k) {
    float y = 0.34 + i * 0.16 + 0.13 * sin((p.x * 1.6 + i * 0.7) * 1.9 + t * (1.0 + i * 0.23) + i * 2.0)
        + 0.06 * sin((p.x * 1.6 + i * 0.7) * 4.3 - t * 1.7 + i);
    float d = p.y - y;
    float v = exp(-max(d, 0.0) * (5.5 - i * 0.6)) * smoothstep(-0.10, 0.02, d)
        * (0.65 + 0.35 * sin(p.x * 16.0 + i * 3.0 + sin(t * 2.0 + p.x * 5.0) * 1.6));
    return uDark > 0.5 ? c + k * v * 0.62 : mix(c, k, v * 0.46);
}
float3 paint(float2 p) {
    float t = uT * 0.18;
    float3 c = uDark > 0.5 ? float3(0.015, 0.02, 0.04) : mix(float3(1.0), uA, 0.10);
    c = veil(c, p, t, 0.0, uA);
    c = veil(c, p, t, 1.0, uB);
    c = veil(c, p, t, 2.0, uC);
    return veil(c, p, t, 3.0, uD);
}
"""

        /** Three layers of drifting specks. They stay faint behind text. */
        const val DUST = """
float h(float2 p) { return fract(sin(dot(p, float2(41.37, 289.11))) * 7919.13); }
float3 layer(float3 c, float2 p, float t, float i, float calm) {
    float2 q = p * (9.0 + i * 7.0) + float2(t * (1.0 + i), -t * (2.0 + i));
    float2 g = floor(q);
    float2 f = fract(q) - 0.5;
    float n = h(g + i * 17.0);
    float d = length(f - (float2(n, h(g + 3.1)) - 0.5) * 0.7);
    float s = smoothstep(0.10 * (0.4 + n), 0.0, d) * step(0.62, n) * (0.55 + 0.45 * sin(uT * (0.6 + n * 1.8) + n * 40.0)) * calm;
    float3 k = mix(uC, uD, n);
    return uDark > 0.5 ? c + k * s * 1.3 : mix(c, k * 0.85, s * 0.8);
}
float3 paint(float2 p) {
    float t = uT * 0.05;
    float3 a = uDark > 0.5 ? uA * 0.10 : mix(float3(1.0), uA, 0.26);
    float3 b = uDark > 0.5 ? uB * 0.26 : mix(float3(1.0), uB, 0.42);
    float3 c = mix(a, b, smoothstep(0.0, 2.1, p.y + 0.25 * sin(p.x * 2.0 + t * 4.0)));
    float2 m = float2((p.y - 0.62) * 6.0, 0.0);
    float calm = 1.0 - 0.8 * smoothstep(1.15, 1.4, p.y) - 0.6 * exp(-m.x * m.x);
    c = layer(c, p, t, 0.0, calm);
    c = layer(c, p, t, 1.0, calm);
    return layer(c, p, t, 2.0, calm);
}
"""

        /** Contour lines of a landscape that slowly changes. */
        const val LINES = """
float land(float2 q, float t) {
    return sin(q.x * 2.1 + t * 2.0) + sin(q.y * 1.7 - t * 1.4) + sin((q.x + q.y) * 1.6 + t)
        + 0.6 * sin(length(q - float2(0.9, 1.1)) * 4.0 - t * 2.0);
}
float3 paint(float2 p) {
    float t = uT * 0.07;
    float2 q = p * 1.25;
    float e = 1.25 / uSize.x;
    float f = land(q, t);
    float2 slope = float2(land(q + float2(e, 0.0), t) - f, land(q + float2(0.0, e), t) - f) * 2.6;
    float w = (0.5 - abs(fract(f * 2.6) - 0.5)) / max(length(slope), 0.0001);
    float line = 1.0 - smoothstep(0.7, 1.9, w);
    float3 a = mix(uA, uB, 0.5 + 0.5 * sin(f * 1.3));
    float3 b = mix(uC, uD, 0.5 + 0.5 * sin(f + 1.0));
    float3 g = mix(a, b, smoothstep(0.0, 2.0, p.y));
    return uDark > 0.5 ? g * 0.13 + g * line * 0.62 : mix(mix(float3(1.0), g, 0.20), g, line * 0.55);
}
"""

        /** Sheets of water, one in front of the other. */
        const val WAVE = """
float3 sheet(float3 c, float2 p, float t, float i) {
    float y = 0.52 + i * 0.30 + 0.055 * sin(p.x * (3.1 + i * 0.4) + t * (1.0 - i * 0.12) + i * 1.7) + 0.03 * sin(p.x * 6.7 - t * 1.3 + i);
    float s = exp(-max(p.y - y, 0.0) * 7.0);
    float3 k = mix(mix(uA, uB, i / 4.0), mix(uC, uD, i / 4.0), 0.5 + 0.3 * sin(p.x * 2.0 + i));
    float3 body = uDark > 0.5 ? k * (0.20 + 0.34 * s) : mix(float3(1.0), k, 0.30 + 0.34 * s);
    return mix(c, body, smoothstep(-0.004, 0.006, p.y - y) * 0.86);
}
float3 paint(float2 p) {
    float t = uT * 0.35;
    float3 c = uDark > 0.5 ? uA * 0.16 : mix(float3(1.0), uA, 0.24);
    c = sheet(c, p, t, 0.0);
    c = sheet(c, p, t, 1.0);
    c = sheet(c, p, t, 2.0);
    c = sheet(c, p, t, 3.0);
    return sheet(c, p, t, 4.0);
}
"""

        /** Ends in the colour of the page, with a little noise against bands. */
        const val TAIL = """
half4 main(float2 xy) {
    float2 p = xy / uSize.x;
    float3 c = paint(p);
    c = mix(c, uDark > 0.5 ? float3(0.0) : float3(0.969), smoothstep(1.4, 2.1, p.y));
    float n = fract(sin(dot(xy, float2(12.9, 78.2))) * 43758.5);
    return half4(half3(clamp(c + (n - 0.5) / 255.0, 0.0, 1.0)), 1.0);
}
"""
    }
}
