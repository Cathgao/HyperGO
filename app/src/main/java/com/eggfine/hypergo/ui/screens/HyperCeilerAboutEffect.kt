/*
 * SPDX-License-Identifier: AGPL-3.0-only
 *
 * This file is part of HyperGO. Unlike the rest of HyperGO, which is licensed under
 * GPL-3.0-or-later, this file is licensed under the GNU Affero General Public License
 * version 3, because it contains code derived from HyperCeiler
 * (https://github.com/ReChronoRain/HyperCeiler). The full license text is in
 * LICENSES/AGPL-3.0.txt at the root of this repository.
 *
 * Copyright (C) 2023-2026 HyperCeiler Contributions
 * Modifications Copyright (C) 2026 HyperGO Contributors
 *
 * Derived from HyperCeiler's About page:
 *   - the AGSL background shader (res/Ju.glsl at the time of porting)
 *   - about/controller/BgEffectController.java and BgEffectPainter.java
 *   - about/widget/VersionCard.java (logo / wordmark blur header)
 *   - the app_about_logo_color1/2/3 blend colors
 *
 * Modifications (2026-11): ported from Java to Kotlin; removed the unused uTex/uTexBitmap
 * shader uniforms and added a zero-alpha guard; replaced the HyperCeiler logo and wordmark
 * with HyperGO artwork; adapted the header layout to the HyperGO About screen.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.eggfine.hypergo.ui.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.reflect.Method
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Exact HyperOS / HyperCeiler About page dynamic shader background + native MiuiBlurUtils
 * hardware backdrop blending for icon squircle and wordmark text.
 */
object HyperAboutMiuiBlur {
    private var methodSetBgBlurMode: Method? = null
    private var methodSetBgBlurRadius: Method? = null
    private var methodSetViewBlurMode: Method? = null
    private var methodAddBgBlendColor: Method? = null
    private var methodClearBgBlendColor: Method? = null
    private var probed = false
    private var supported = false

    private fun ensureProbed() {
        if (probed) return
        probed = true
        runCatching {
            val viewCls = View::class.java
            methodSetBgBlurMode = viewCls.getMethod("setMiBackgroundBlurMode", Int::class.javaPrimitiveType)
            methodSetBgBlurRadius = viewCls.getMethod("setMiBackgroundBlurRadius", Int::class.javaPrimitiveType)
            methodSetViewBlurMode = viewCls.getMethod("setMiViewBlurMode", Int::class.javaPrimitiveType)
            methodAddBgBlendColor = viewCls.getMethod(
                "addMiBackgroundBlendColor",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
            methodClearBgBlendColor = runCatching {
                viewCls.getMethod("clearMiBackgroundBlendColor")
            }.getOrNull()
            supported = true
        }.onFailure {
            supported = false
        }
    }

    fun isSupported(): Boolean {
        ensureProbed()
        return supported
    }

    fun setBackgroundBlur(view: View, radiusPx: Int, viewBlurMode: Int = 0): Boolean {
        ensureProbed()
        if (!supported) return false
        return runCatching {
            val clamped = radiusPx.coerceIn(0, 400)
            methodSetBgBlurMode?.invoke(view, 1)
            methodSetBgBlurRadius?.invoke(view, clamped)
            methodSetViewBlurMode?.invoke(view, viewBlurMode)
            true
        }.getOrDefault(false)
    }

    fun enableForegroundBlend(view: View, colors: IntArray, modes: IntArray): Boolean {
        ensureProbed()
        if (!supported) return false
        return runCatching {
            methodClearBgBlendColor?.invoke(view)
            methodSetViewBlurMode?.invoke(view, 3)
            val n = minOf(colors.size, modes.size)
            for (i in 0 until n) {
                methodAddBgBlendColor?.invoke(view, colors[i], modes[i])
            }
            true
        }.getOrDefault(false)
    }

    fun clearForegroundBlend(view: View) {
        ensureProbed()
        if (!supported) return
        runCatching {
            methodSetViewBlurMode?.invoke(view, 0)
            methodClearBgBlendColor?.invoke(view)
        }
    }

    // Exact HyperCeiler app_about_logo_color1/2/3 & blend modes for Light / Dark themes
    val LIGHT_BLEND_COLORS = intArrayOf(
        0xCC4A4A4A.toInt(),
        0xFF4F4F4F.toInt(),
        0xFF1AF200.toInt()
    )
    val LIGHT_BLEND_MODES = intArrayOf(19, 100, 106)

    val DARK_BLEND_COLORS = intArrayOf(
        0xE6A1A1A1.toInt(),
        0x4DE6E6E6,
        0xFF1AF500.toInt()
    )
    val DARK_BLEND_MODES = intArrayOf(18, 100, 106)
}

private data class AboutBgEffectData(
    val uTranslateY: Float = 0f,
    val uPoints: FloatArray = floatArrayOf(
        0.8f, 0.2f, 1f,
        0.8f, 0.9f, 1f,
        0.2f, 0.9f, 1f,
        0.2f, 0.2f, 1f
    ),
    val uAlphaMulti: Float = 1f,
    val uNoiseScale: Float = 1.5f,
    val uPointOffset: Float,
    val uPointRadiusMulti: Float = 1f,
    val uSaturateOffset: Float,
    val uLightOffset: Float,
    val uAlphaOffset: Float = 0.5f,
    val uShadowColorMulti: Float = 0.3f,
    val uShadowColorOffset: Float = 0.3f,
    val uShadowNoiseScale: Float = 5f,
    val uShadowOffset: Float = 0.01f,
    val colorInterpPeriod: Float,
    val gradientSpeedChange: Float,
    val gradientSpeedRest: Float,
    val gradientColors1: FloatArray,
    val gradientColors2: FloatArray,
    val gradientColors3: FloatArray
)

private object AboutBgPalettes {
    val PHONE_LIGHT = AboutBgEffectData(
        uPointOffset = 0.2f,
        uSaturateOffset = 0.2f,
        uLightOffset = 0.1f,
        colorInterpPeriod = 5f,
        gradientSpeedChange = 1.6f,
        gradientSpeedRest = 1.05f,
        gradientColors1 = floatArrayOf(
            1f, 0.9f, 0.94f, 1f,
            1f, 0.84f, 0.89f, 1f,
            0.97f, 0.73f, 0.82f, 1f,
            0.64f, 0.65f, 0.98f, 1f
        ),
        gradientColors2 = floatArrayOf(
            0.58f, 0.74f, 1f, 1f,
            1f, 0.9f, 0.93f, 1f,
            0.74f, 0.76f, 1f, 1f,
            0.97f, 0.77f, 0.84f, 1f
        ),
        gradientColors3 = floatArrayOf(
            0.98f, 0.86f, 0.9f, 1f,
            0.6f, 0.73f, 0.98f, 1f,
            0.92f, 0.93f, 1f, 1f,
            0.56f, 0.69f, 1f, 1f
        )
    )

    val PHONE_DARK = AboutBgEffectData(
        uPointOffset = 0.4f,
        uSaturateOffset = 0.17f,
        uLightOffset = 0f,
        colorInterpPeriod = 8f,
        gradientSpeedChange = 1f,
        gradientSpeedRest = 1f,
        gradientColors1 = floatArrayOf(
            0.2f, 0.06f, 0.88f, 0.4f,
            0.3f, 0.14f, 0.55f, 0.5f,
            0f, 0.64f, 0.96f, 0.5f,
            0.11f, 0.16f, 0.83f, 0.4f
        ),
        gradientColors2 = floatArrayOf(
            0.07f, 0.15f, 0.79f, 0.5f,
            0.62f, 0.21f, 0.67f, 0.5f,
            0.06f, 0.25f, 0.84f, 0.5f,
            0f, 0.2f, 0.78f, 0.5f
        ),
        gradientColors3 = floatArrayOf(
            0.58f, 0.3f, 0.74f, 0.4f,
            0.27f, 0.18f, 0.6f, 0.5f,
            0.66f, 0.26f, 0.62f, 0.5f,
            0.12f, 0.16f, 0.7f, 0.6f
        )
    )

    val TABLET_LIGHT = AboutBgEffectData(
        uPointOffset = 0.2f,
        uSaturateOffset = 0.2f,
        uLightOffset = 0.1f,
        colorInterpPeriod = 7f,
        gradientSpeedChange = 1.8f,
        gradientSpeedRest = 1f,
        gradientColors1 = floatArrayOf(
            0.99f, 0.77f, 0.86f, 1f,
            0.74f, 0.76f, 1f, 1f,
            0.72f, 0.74f, 1f, 1f,
            0.98f, 0.76f, 0.8f, 1f
        ),
        gradientColors2 = floatArrayOf(
            0.66f, 0.75f, 1f, 1f,
            1f, 0.86f, 0.91f, 1f,
            0.74f, 0.76f, 1f, 1f,
            0.97f, 0.77f, 0.84f, 1f
        ),
        gradientColors3 = floatArrayOf(
            0.97f, 0.79f, 0.85f, 1f,
            0.65f, 0.68f, 0.98f, 1f,
            0.66f, 0.77f, 1f, 1f,
            0.72f, 0.73f, 0.98f, 1f
        )
    )

    val TABLET_DARK = AboutBgEffectData(
        uPointOffset = 0.2f,
        uSaturateOffset = 0f,
        uLightOffset = 0f,
        colorInterpPeriod = 7f,
        gradientSpeedChange = 1.6f,
        gradientSpeedRest = 1.2f,
        gradientColors1 = floatArrayOf(
            0.66f, 0.26f, 0.62f, 0.4f,
            0.06f, 0.25f, 0.84f, 0.5f,
            0f, 0.64f, 0.96f, 0.5f,
            0.14f, 0.18f, 0.55f, 0.5f
        ),
        gradientColors2 = floatArrayOf(
            0.07f, 0.15f, 0.79f, 0.5f,
            0.11f, 0.16f, 0.83f, 0.5f,
            0.06f, 0.25f, 0.84f, 0.5f,
            0.66f, 0.26f, 0.62f, 0.5f
        ),
        gradientColors3 = floatArrayOf(
            0.58f, 0.3f, 0.74f, 0.5f,
            0.11f, 0.16f, 0.83f, 0.5f,
            0.66f, 0.26f, 0.62f, 0.5f,
            0.27f, 0.18f, 0.6f, 0.6f
        )
    )
}

/**
 * Lightweight 1D critically/under-damped spring matching FolmeEase.spring(damping, response).
 */
private class ScalarSpring(
    var value: Float,
    var target: Float = value,
    var damping: Float = 0.9f,
    var response: Float = 1.3f
) {
    private var velocity: Float = 0f

    fun snapTo(v: Float) {
        value = v
        target = v
        velocity = 0f
    }

    fun animateTo(newTarget: Float, newDamping: Float, newResponse: Float) {
        target = newTarget
        damping = newDamping
        response = newResponse
    }

    fun step(dtSec: Float) {
        val dt = dtSec.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        val omega = (2.0 * PI / response.coerceAtLeast(0.05f)).toFloat()
        val stiffness = omega * omega
        val c = 2f * damping * omega
        val force = -stiffness * (value - target) - c * velocity
        velocity += force * dt
        value += velocity * dt
        if (abs(value - target) < 0.0005f && abs(velocity) < 0.0005f) {
            value = target
            velocity = 0f
        }
    }
}

/**
 * Full-screen animated AGSL shader View replicating HyperCeiler's `BgEffectController` + `BgEffectPainter`.
 */
class HyperCeilerBgEffectView(context: Context) : FrameLayout(context) {

    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var runtimeShader: RuntimeShader? = null

    private val shaderView = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            val shader = runtimeShader ?: return
            if (width <= 0 || height <= 0) return
            shaderPaint.shader = shader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shaderPaint)
        }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    private var data: AboutBgEffectData = AboutBgPalettes.PHONE_LIGHT
    private var appliedDark: Boolean? = null

    private val uColors = FloatArray(16)
    private var startColorValue: FloatArray = data.gradientColors2
    private var endColorValue: FloatArray = data.gradientColors2
    private var uBound = floatArrayOf(0f, 0.4489f, 1f, 0.5511f)

    private var uAnimTime = 0f
    private var cycleCount = 0f
    private var prevT = 0f

    private var pingPongTime = 0f
    private var pingPongDirection = 1f
    private var lastFrameNanos = 0L
    private var running = false

    private val colorInterpSpring = ScalarSpring(0f, 0f, 0.9f, 1.3f)
    private val speedSpring = ScalarSpring(1.05f, 1.05f, 0.9f, 1.3f)

    private val speedRelaxRunnable = Runnable {
        speedSpring.animateTo(data.gradientSpeedRest, 0.9f, 0.6f)
    }

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            stepFrame()
            if (running) {
                shaderView.postOnAnimation(this)
            }
        }
    }

    init {
        setWillNotDraw(true)
        // Base canvas color matching HyperOS About background behind the fading shader
        setBackgroundColor(0xFFF7F7F7.toInt())
        shaderView.setWillNotDraw(false)
        shaderView.layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        addView(shaderView)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runtimeShader = runCatching { RuntimeShader(ABOUT_BG_AGSL) }
                .onFailure { t -> android.util.Log.e("HyperGO_About", "RuntimeShader compile failed", t) }
                .getOrNull()
        }
        applyPalette(isDark = false)
    }

    fun setDarkTheme(dark: Boolean) {
        if (appliedDark == dark) return
        appliedDark = dark
        setBackgroundColor(if (dark) Color.BLACK else 0xFFF7F7F7.toInt())
        applyPalette(dark)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            recalcBound(w, h)
            runtimeShader?.let { s ->
                s.setFloatUniform("uBound", uBound)
                s.setFloatUniform("uResolution", w.toFloat(), h.toFloat())
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && isAttachedToWindow) {
            start()
        } else {
            stop()
        }
    }

    private fun start() {
        if (running || runtimeShader == null) return
        running = true
        lastFrameNanos = System.nanoTime()
        shaderView.removeCallbacks(frameRunnable)
        shaderView.postOnAnimation(frameRunnable)
    }

    private fun stop() {
        running = false
        shaderView.removeCallbacks(frameRunnable)
        mainHandler.removeCallbacks(speedRelaxRunnable)
    }

    private fun recalcBound(viewW: Int, viewH: Int) {
        val density = resources.displayMetrics.density
        val statusBarH = runCatching {
            val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (resId > 0) resources.getDimensionPixelSize(resId) else (36f * density).roundToInt()
        }.getOrDefault((36f * density).roundToInt())

        // Exact HyperCeiler calcAnimationBound: logoAreaHeight (389dp) + top bar inset
        val logoAreaPx = (389f * density + 0.5f) + statusBarH.toFloat()
        val h = viewH.toFloat().coerceAtLeast(1f)
        val w = viewW.toFloat().coerceAtLeast(1f)
        val boundH = (logoAreaPx / h).coerceIn(0.2f, 1f)
        uBound = if (w <= logoAreaPx) {
            floatArrayOf(0f, 1f - boundH, 1f, boundH)
        } else {
            val x = (w - logoAreaPx) * 0.5f / w
            floatArrayOf(x, 1f - boundH, logoAreaPx / w, boundH)
        }
    }

    private fun applyPalette(isDark: Boolean) {
        val isTablet = resources.configuration.smallestScreenWidthDp >= 600
        data = when {
            isDark && isTablet -> AboutBgPalettes.TABLET_DARK
            isDark -> AboutBgPalettes.PHONE_DARK
            isTablet -> AboutBgPalettes.TABLET_LIGHT
            else -> AboutBgPalettes.PHONE_LIGHT
        }
        uAnimTime = 0f
        cycleCount = 0f
        prevT = 0f
        pingPongTime = 0f
        pingPongDirection = 1f
        startColorValue = data.gradientColors2
        endColorValue = data.gradientColors2
        linearInterpolate(uColors, startColorValue, endColorValue, 0f)

        mainHandler.removeCallbacks(speedRelaxRunnable)
        colorInterpSpring.snapTo(0f)
        speedSpring.snapTo(data.gradientSpeedRest)

        if (width > 0 && height > 0) {
            recalcBound(width, height)
        }

        val shader = runtimeShader ?: return
        val initW = width.takeIf { it > 0 }?.toFloat() ?: resources.displayMetrics.widthPixels.toFloat().coerceAtLeast(1f)
        val initH = height.takeIf { it > 0 }?.toFloat() ?: resources.displayMetrics.heightPixels.toFloat().coerceAtLeast(1f)
        shader.setFloatUniform("uResolution", initW, initH)
        shader.setFloatUniform("uTranslateY", data.uTranslateY)
        shader.setFloatUniform("uPoints", data.uPoints)
        shader.setFloatUniform("uColors", uColors)
        shader.setFloatUniform("uNoiseScale", data.uNoiseScale)
        shader.setFloatUniform("uPointOffset", data.uPointOffset)
        shader.setFloatUniform("uPointRadiusMulti", data.uPointRadiusMulti)
        shader.setFloatUniform("uSaturateOffset", data.uSaturateOffset)
        shader.setFloatUniform("uLightOffset", data.uLightOffset)
        shader.setFloatUniform("uAlphaMulti", data.uAlphaMulti)
        shader.setFloatUniform("uBound", uBound)
        shader.setFloatUniform("uAnimTime", uAnimTime)
    }

    private fun stepFrame() {
        val shader = runtimeShader ?: return
        val w = shaderView.width
        val h = shaderView.height
        if (w <= 0 || h <= 0) return

        val now = System.nanoTime()
        val deltaSec = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((now - lastFrameNanos) * 1e-9).toFloat().coerceIn(0f, 0.05f)
        }
        lastFrameNanos = now

        // Exact HyperCeiler tickPingPong: bounces between 0 and 120 seconds
        pingPongTime += deltaSec * pingPongDirection
        if (pingPongDirection > 0f && pingPongTime >= 120f) {
            pingPongDirection = -1f
        } else if (pingPongDirection < 0f && pingPongTime <= 0f) {
            pingPongDirection = 1f
        }

        colorInterpSpring.step(deltaSec)
        speedSpring.step(deltaSec)

        val signedDt = deltaSec * pingPongDirection
        uAnimTime += signedDt * speedSpring.value
        computeGradientColor()

        shader.setFloatUniform("uResolution", w.toFloat(), h.toFloat())
        shader.setFloatUniform("uAnimTime", uAnimTime)
        shader.setFloatUniform("uColors", uColors)

        shaderView.invalidate()
    }

    private fun computeGradientColor() {
        val period = data.colorInterpPeriod.coerceAtLeast(1f)
        val norm = (uAnimTime / period).toDouble()
        val frac = norm - floor(norm)
        val t = floor(frac * 2.0).toFloat()
        if (abs(prevT - t) > 0.5f) {
            val step = ((cycleCount % 4f).roundToInt() + 4) % 4
            when (step) {
                0 -> {
                    startColorValue = data.gradientColors2
                    endColorValue = data.gradientColors1
                    triggerColorTransitionAnim()
                }
                1 -> {
                    startColorValue = data.gradientColors1
                    endColorValue = data.gradientColors2
                    triggerColorTransitionAnim()
                }
                2 -> {
                    startColorValue = data.gradientColors2
                    endColorValue = data.gradientColors3
                    triggerColorTransitionAnim()
                }
                3 -> {
                    startColorValue = data.gradientColors3
                    endColorValue = data.gradientColors2
                    triggerColorTransitionAnim()
                }
            }
            cycleCount += 1f
        }
        prevT = t
        linearInterpolate(uColors, startColorValue, endColorValue, colorInterpSpring.value.coerceIn(0f, 1f))
    }

    private fun triggerColorTransitionAnim() {
        mainHandler.removeCallbacks(speedRelaxRunnable)
        colorInterpSpring.snapTo(0f)
        colorInterpSpring.animateTo(1f, 0.9f, 1.3f)
        speedSpring.animateTo(data.gradientSpeedChange, 0.9f, 1.3f)
        mainHandler.postDelayed(speedRelaxRunnable, 300L)
    }

    private fun linearInterpolate(dst: FloatArray, start: FloatArray, end: FloatArray, t: Float) {
        val n = minOf(dst.size, start.size, end.size)
        for (i in 0 until n) {
            dst[i] = start[i] + (end[i] - start[i]) * t
        }
    }

    companion object {
        // Exact HyperCeiler res/Ju.glsl AGSL shader (with unused uTex/uTexBitmap removed and zero-alpha guard)
        private const val ABOUT_BG_AGSL = """
uniform vec2 uResolution;
uniform float uAnimTime;
uniform vec4 uBound;
uniform float uTranslateY;
uniform vec3 uPoints[4];
uniform vec4 uColors[4];
uniform float uAlphaMulti;
uniform float uNoiseScale;
uniform float uPointOffset;
uniform float uPointRadiusMulti;
uniform float uSaturateOffset;
uniform float uLightOffset;

vec3 rgb2hsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}

vec3 hsv2rgb(vec3 c) {
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.13);
    p3 += dot(p3, p3.yzx + 3.333);
    return fract((p3.x + p3.y) * p3.z);
}

float perlin(vec2 x) {
    vec2 i = floor(x);
    vec2 f = fract(x);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(a, b, u.x) + (c - a) * u.y * (1.0 - u.x) + (d - b) * u.x * u.y;
}

float gradientNoise(in vec2 uv) {
    return fract(52.9829189 * fract(dot(uv, vec2(0.06711056, 0.00583715))));
}

vec4 main(vec2 fragCoord) {
    vec2 vUv = fragCoord / uResolution;
    vUv.y = 1.0 - vUv.y;
    vec2 uv = vUv;
    uv -= vec2(0.0, uTranslateY);

    uv.xy -= uBound.xy;
    uv.xy /= uBound.zw;

    vec4 color = vec4(0.0);
    float noiseValue = perlin(vUv * uNoiseScale + vec2(-uAnimTime, -uAnimTime));

    for (int i = 0; i < 4; i++) {
        vec4 pointColor = uColors[i];
        pointColor.rgb *= pointColor.a;
        vec2 point = uPoints[i].xy;
        float rad = uPoints[i].z * uPointRadiusMulti;

        point.x += sin(uAnimTime + point.y) * uPointOffset;
        point.y += cos(uAnimTime + point.x) * uPointOffset;

        float d = distance(uv, point);
        float pct = smoothstep(rad, 0.0, d);

        color.rgb = mix(color.rgb, pointColor.rgb, pct);
        color.a = mix(color.a, pointColor.a, pct);
    }

    float oppositeNoise = smoothstep(0.0, 1.0, noiseValue);
    if (color.a > 0.0001) {
        color.rgb /= color.a;
        vec3 hsv = rgb2hsv(color.rgb);
        hsv.y = mix(hsv.y, 0.0, oppositeNoise * uSaturateOffset);
        color.rgb = hsv2rgb(hsv);
        color.rgb += oppositeNoise * uLightOffset;
    }

    color.a = clamp(color.a, 0.0, 1.0);
    color.a *= uAlphaMulti;
    color.rgb += (10.0 / 255.0) * gradientNoise(fragCoord.xy) - (5.0 / 255.0);
    color = clamp(color, 0.0, 1.0);

    return vec4(color.rgb * color.a, color.a);
}
"""
    }
}

/**
 * Pure-white squircle mask with HyperGO's exact hexagon + `>>` logo punched out as transparent
 * cutouts — matches HyperCeiler's `ic_hyperceiler_logo` so HyperOS `setMiViewBlurMode(3)` +
 * `addMiBackgroundBlendColor` fills the squircle with the exact live background blend while
 * the glowing blurred background shines cleanly through the HyperGO mark.
 */
private class HyperGoCutoutLogoDrawable(
    private val fallbackFillColor: Int
) : Drawable() {

    private val squirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fallbackFillColor
    }

    private val cutoutHexPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.argb(195, 255, 255, 255)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    private val cutoutChevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    private val squircleRect = RectF()
    private val hexPath = Path()
    private val chevronPath = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()).toFloat()
        if (s <= 0f) return

        val left = b.left + (b.width() - s) * 0.5f
        val top = b.top + (b.height() - s) * 0.5f
        val saveCount = canvas.saveLayer(left, top, left + s, top + s, null)

        // 1. Solid squircle mask (exact corner radius ratio from hypergo-app.svg: 21 / 88)
        val radius = (21f / 88f) * s
        squircleRect.set(left, top, left + s, top + s)
        canvas.drawRoundRect(squircleRect, radius, radius, squirclePaint)

        // 2. Exact foreground vector geometry from in/svg/hypergo-app.svg punched out via DST_OUT
        fun mapX(x: Float): Float = left + ((((x - 48f) * 0.84f + 48.5f) - 4f) / 88f) * s
        fun mapY(y: Float): Float = top + ((((y - 48f) * 0.84f + 48f) - 4f) / 88f) * s

        hexPath.reset()
        hexPath.moveTo(mapX(56.1f), mapY(19.4f))
        hexPath.lineTo(mapX(45f), mapY(13f))
        hexPath.lineTo(mapX(14.69f), mapY(30.5f))
        hexPath.lineTo(mapX(14.69f), mapY(65.5f))
        hexPath.lineTo(mapX(45f), mapY(83f))
        hexPath.lineTo(mapX(56.1f), mapY(76.6f))

        chevronPath.reset()
        chevronPath.moveTo(mapX(39f), mapY(31f))
        chevronPath.lineTo(mapX(56f), mapY(48f))
        chevronPath.lineTo(mapX(39f), mapY(65f))
        chevronPath.moveTo(mapX(62f), mapY(31f))
        chevronPath.lineTo(mapX(79f), mapY(48f))
        chevronPath.lineTo(mapX(62f), mapY(65f))

        cutoutHexPaint.strokeWidth = (8f * 0.84f / 88f) * s
        cutoutChevronPaint.strokeWidth = (10f * 0.84f / 88f) * s

        canvas.drawPath(hexPath, cutoutHexPaint)
        canvas.drawPath(chevronPath, cutoutChevronPaint)
        canvas.restoreToCount(saveCount)
    }

    override fun setAlpha(alpha: Int) {
        squirclePaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        squirclePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Pure-white crisp `HyperGO` wordmark Drawable with comfortable MiSans SemiBold (`W600`) weight,
 * matching HyperCeiler's `mTextIconImageView` mask so HyperOS `setMiViewBlurMode(3)` +
 * `addMiBackgroundBlendColor` composites every glyph seamlessly against the animated background.
 */
private class HyperGoWordmarkDrawable(
    context: Context,
    private val text: String = "HyperGO",
    textColor: Int = Color.WHITE
) : Drawable() {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = textColor
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            37f,
            context.resources.displayMetrics
        )
        letterSpacing = -0.02f
        typeface = resolveComfortableSemiBoldTypeface()
    }

    private fun resolveComfortableSemiBoldTypeface(): Typeface {
        // Prefer HyperOS MiSans variable font at exact SemiBold weight 600 (matches HyperCeiler wordmark)
        val candidates = listOf(
            "/system/fonts/MiSansLatinVF.ttf",
            "/system/fonts/MiSansVF.ttf"
        )
        for (path in candidates) {
            val file = java.io.File(path)
            if (file.exists() && file.canRead()) {
                val built = runCatching {
                    Typeface.Builder(file)
                        .setFontVariationSettings("'wght' 600")
                        .build()
                }.getOrNull()
                if (built != null) return built
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.SANS_SERIF, 600, false)
        } else {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val fm = textPaint.fontMetrics
        val centerX = b.exactCenterX()
        val baselineY = b.exactCenterY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, centerX, baselineY, textPaint)
    }

    override fun setAlpha(alpha: Int) {
        textPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        textPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Native Android ViewGroup replicating HyperCeiler's `VersionCard` (`setLogoBlur` + `enableTextBlur`)
 * so HyperOS RenderThread composites both the icon squircle and `HyperGO` wordmark directly against
 * the live `HyperCeilerBgEffectView` shader behind them.
 */
class HyperCeilerHeroHeaderView(context: Context) : LinearLayout(context) {

    private val iconView = View(context)
    private val wordmarkView = View(context)
    private val versionView = TextView(context)

    private var appliedDark: Boolean? = null

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false
        clipToPadding = false

        val density = resources.displayMetrics.density
        fun dp(v: Float): Int = (v * density + 0.5f).toInt()

        // Exact HyperCeiler VersionCard geometry:
        // icon 90dp x 90dp, marginTop 78dp (under status bar padding), wordmark 240dp x 46dp (marginTop 20dp),
        // version text 14sp (marginTop 14dp)
        setPadding(0, dp(74f), 0, dp(34f))

        iconView.layoutParams = LayoutParams(dp(90f), dp(90f))
        addView(iconView)

        wordmarkView.layoutParams = LayoutParams(dp(240f), dp(46f)).apply {
            topMargin = dp(18f)
        }
        addView(wordmarkView)

        versionView.apply {
            layoutParams = LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14f)
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            includeFontPadding = false
        }
        addView(versionView)
    }

    fun bind(versionText: String, isDark: Boolean) {
        if (versionView.text?.toString() != versionText) {
            versionView.text = versionText
        }
        if (appliedDark == isDark) return
        appliedDark = isDark

        // Exact HyperCeiler app_version_text_color (#99000000 light / #99FFFFFF dark)
        versionView.setTextColor(if (isDark) 0x99FFFFFF.toInt() else 0x99000000.toInt())

        val blurSupported = HyperAboutMiuiBlur.isSupported()
        if (blurSupported) {
            val density = resources.displayMetrics.density
            val radiusPx = (50f * density + 0.5f).toInt()
            // Exact VersionCard.setLogoBlur(): root container gets blur mode 1 + 50dp radius + viewBlurMode 0
            HyperAboutMiuiBlur.setBackgroundBlur(this, radiusPx, viewBlurMode = 0)

            val blendColors = if (isDark) {
                HyperAboutMiuiBlur.DARK_BLEND_COLORS
            } else {
                HyperAboutMiuiBlur.LIGHT_BLEND_COLORS
            }
            val blendModes = if (isDark) {
                HyperAboutMiuiBlur.DARK_BLEND_MODES
            } else {
                HyperAboutMiuiBlur.LIGHT_BLEND_MODES
            }

            // Icon squircle & HyperGO wordmark both get pure-white mask + viewBlurMode 3 + 3 blend passes
            HyperAboutMiuiBlur.enableForegroundBlend(iconView, blendColors, blendModes)
            iconView.background = HyperGoCutoutLogoDrawable(Color.WHITE)

            HyperAboutMiuiBlur.enableForegroundBlend(wordmarkView, blendColors, blendModes)
            wordmarkView.background = HyperGoWordmarkDrawable(context, "HyperGO", Color.WHITE)
        } else {
            // Clean non-HyperOS fallback matching the same indigo-violet aesthetic
            val fallbackTint = if (isDark) 0xFFD0C4FF.toInt() else 0xFF4A3B8C.toInt()
            iconView.background = HyperGoCutoutLogoDrawable(fallbackTint)
            wordmarkView.background = HyperGoWordmarkDrawable(context, "HyperGO", fallbackTint)
        }
    }
}
