package com.eggfine.hypergo.ui.festive

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal class CapyPose(
    val x: Float,
    val y: Float,
    val mood: Mood,
    val moodTime: Float,
    val time: Float,
    /** -1 to the left, 1 to the right. */
    val facing: Float,
    val tilt: Float,
    val hop: Float,
    val isFlip: Boolean,
    val walked: Float,
    val hasSkis: Boolean,
    val hasBroom: Boolean,
    val carriesBroom: Boolean,
    val hasBall: Boolean,
    val isStarting: Boolean,
    val outfit: Outfit
)

/**
 * Capy, a capybara seen from the side: one big blunt head on a loaf of a body, a pomelo on top. Whatever
 * happens, the face stays the same. In its own space it is about 10 units long, the feet stand on 0 and it
 * looks to the right.
 */
internal object CapyFigure {
    private const val UNIT = 3.5f
    private const val FUR = 0xFFB98757.toInt()
    private const val HEAD = 0xFFC69765.toInt()
    private const val SHADE = 0xFF9C6D43.toInt()
    private const val PALE = 0xFFE2BE93.toInt()
    private const val INK = 0xFF33201A.toInt()
    private const val RED = 0xFFD63A34.toInt()
    private const val ANTLER = 0xFF8A5A34.toInt()
    private const val GLASSES = 0xFF1D2126.toInt()
    private val path = Path()
    private val loaf = Path()
    private val pomelo = Path().apply { addOval(-1.62f, -1.42f, 1.62f, 1.42f, Path.Direction.CW) }
    private val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }

    fun draw(canvas: Canvas, paint: SnowPaint, pose: CapyPose, isDark: Boolean) {
        canvas.save()
        canvas.translate(pose.x, pose.y - sin(PI.toFloat() * pose.hop) * 17f - if (pose.hasSkis) 2f else 0f)
        if (pose.mood == Mood.BALLOON) drawBalloon(canvas, paint, pose, isDark)
        canvas.scale(pose.facing * UNIT, UNIT)
        drawFigure(canvas, paint, pose, isDark)
        canvas.restore()

        if (pose.mood == Mood.SLEEP) {
            letter.color = if (isDark) 0xFFDFE7EC.toInt() else 0xFF4B5A66.toInt()
            for (i in 0 until 3) {
                val part = (pose.moodTime * 0.42f + i / 3f) % 1f
                letter.alpha = (sin(PI.toFloat() * part) * 255).toInt()
                letter.textSize = 8f + part * 7f
                canvas.drawText("z", pose.x + pose.facing * (8f + part * 15f), pose.y - 32f - part * 26f, letter)
            }
        }
        if (pose.mood == Mood.DIZZY) for (i in 0 until 3) {
            val angle = pose.moodTime * 5f + i * 2.1f
            paint.star(canvas, pose.x + pose.facing * 5f + cos(angle) * 16f, pose.y - 40f + sin(angle) * 4f, 3f)
        }
    }

    private fun drawBalloon(canvas: Canvas, paint: SnowPaint, pose: CapyPose, isDark: Boolean) {
        val size = overshoot(pose.moodTime / 0.6f)
        val x = -pose.facing * 2f
        path.rewind()
        path.moveTo(x, -15f)
        path.quadTo(x + 4f, -32f, x, -50f)
        paint.line(canvas, path, if (isDark) 0xFFAEB8BF.toInt() else 0xFF7B8891.toInt(), 0.9f)
        paint.oval(canvas, x, -50f - 15f * size, 12f * size, 15f * size, 0xFFE5484D.toInt())
        paint.oval(canvas, x - 4f, -56f - 15f * size, 2.6f * size, 4.4f * size, 0x8CFFFFFF.toInt())
    }

    private fun drawFigure(canvas: Canvas, paint: SnowPaint, pose: CapyPose, isDark: Boolean) {
        val mood = pose.mood
        val time = pose.time
        val sleeps = mood == Mood.SLEEP
        val hops = pose.hop > 0f
        val lies = sleeps || (mood == Mood.REST && pose.moodTime > 1.4f && !hops)
        val walks = mood == Mood.SWEEP || mood == Mood.WALK
        val isInAir = mood == Mood.FALL || mood == Mood.HELD || mood == Mood.BALLOON

        // Turns around itself in the air, and around its feet on the ground.
        val turn = pose.tilt - if (pose.isFlip) (1f - pose.hop) * 2f * PI.toFloat() else 0f
        if (pose.isFlip || (mood == Mood.FALL && !pose.hasSkis) || mood == Mood.HELD) canvas.rotate(degrees(turn), 0f, -3.4f) else canvas.rotate(degrees(turn))
        if (pose.isStarting) (pose.moodTime / 0.3f).coerceIn(0.01f, 1f).let { canvas.scale(it, it) }
        if (mood == Mood.DIZZY) canvas.rotate(4f * sin(pose.moodTime * 8f))
        if ((mood == Mood.REST || mood == Mood.DIZZY) && !hops && pose.moodTime < LANDING) {
            val squash = 0.14f * sin(PI.toFloat() * pose.moodTime / LANDING)
            canvas.scale(1f + squash, 1f - squash)
        }

        val step = pose.walked / 4f * PI.toFloat()
        val stroke = if (mood == Mood.SWEEP) sin(pose.moodTime * 5.2f) else 0f
        val breath = if (lies) 0.09f * sin(time * 1.8f) else 0f
        if (pose.hasSkis) {
            paint.block(canvas, -5f, -0.05f, 10.2f, 0.62f, 0.3f, 0xFF2F6FD0.toInt())
            paint.block(canvas, 4.1f, -0.85f, 1.4f, 0.55f, 0.27f, 0xFF2F6FD0.toInt())
            paint.block(canvas, -4.7f, -0.42f, 9.4f, 0.5f, 0.25f, 0xFF5A98F2.toInt())
        }

        // Short legs that grow out of the body. They swing around the hip, so they never come loose.
        fun leg(x: Float, width: Float, phase: Float, color: Int) {
            val swing = when {
                walks -> 0.42f * sin(step + phase)
                mood == Mood.HELD -> 0.2f * sin(time * 8f + phase) - pose.tilt * 0.5f
                isInAir -> 0.16f * sin(time * 4f + phase)
                hops -> (if (x < -1f) 0.4f else -0.4f) * sin(PI.toFloat() * pose.hop)
                mood == Mood.DIZZY -> 0.1f * sin(pose.moodTime * 8f + phase)
                else -> 0f
            }
            canvas.save()
            canvas.translate(x + width / 2f, -2.7f)
            canvas.rotate(degrees(swing))
            val length = 2.7f + width / 2f + if (isInAir || hops) 0.25f else 0f
            paint.block(canvas, -width / 2f, -width / 2f, width, length, width / 2f, width / 2f, 0.62f, 0.62f, color)
            canvas.restore()
        }
        val greets = mood == Mood.WAVE && pose.moodTime in 0.3f..1.6f
        val half = PI.toFloat()
        val drop = (if (lies) 1.05f else 0f) - if (walks) abs(sin(step)) * 0.12f else 0f
        if (!lies) {
            leg(-3.05f, 1.55f, half, SHADE)
            leg(1.35f, 1.45f, 0f, SHADE)
        }
        canvas.save()
        canvas.translate(0f, drop)
        if (lies) paint.block(canvas, 0.9f, -1.75f, 2.5f, 0.8f, 0.4f, SHADE)
        loaf.rewind()
        loaf.addRoundRect(
            -4.75f, -5.1f - breath, 2.65f, -1.2f,
            floatArrayOf(2.2f, 2.2f, 1.6f, 1.6f, 1.2f, 1.2f, if (lies) 1.6f else 0.6f, if (lies) 1.6f else 0.6f), Path.Direction.CW
        )
        paint.shape(canvas, loaf, FUR)
        canvas.restore()
        if (!lies) {
            leg(-4.75f, 1.85f, 0f, FUR)
            if (!greets) leg(-0.35f, 1.65f, half, FUR)
        }
        canvas.translate(0f, drop)

        // The head turns around the neck.
        val nod = when {
            sleeps -> 0.16f + 0.02f * sin(time * 1.8f)
            mood == Mood.SWEEP -> 0.16f + 0.13f * stroke
            // Rolls the ball onto the nose and flicks it away.
            mood == Mood.TOSS -> if (pose.hasBall) 0.3f * (pose.moodTime / 0.3f).coerceAtMost(1f) else -0.42f * max(0f, 1f - (pose.moodTime - 0.38f) * 2.4f)
            mood == Mood.BUILD -> 0.14f + 0.1f * sin(pose.moodTime * 7f)
            mood == Mood.HELD -> 0.12f
            lies -> 0.03f * sin(time * 0.6f)
            walks -> 0.05f * sin(step)
            else -> 0f
        }
        val neckX = 0.2f + if (lies && !sleeps) 0.25f * sin(time * 0.45f) else 0f
        val neckY = (if (sleeps) 1.25f else 0f) - breath * 0.6f
        if (pose.outfit != Outfit.ANTLERS) drawScarf(canvas, paint, pose, neckX, sleeps, walks)
        canvas.save()
        canvas.clipPath(loaf)
        canvas.translate(neckX, neckY)
        canvas.rotate(degrees(nod))
        paint.block(canvas, -1.75f, -6.9f, 5.8f, 5.5f, 1.9f, SHADE)
        canvas.restore()
        canvas.save()
        canvas.translate(neckX, neckY)
        canvas.rotate(degrees(nod))
        drawHead(canvas, paint, pose, sleeps)
        if (pose.hasBroom || pose.carriesBroom) drawBroom(canvas, paint, (if (pose.carriesBroom) -1.45f else -0.98f + 0.12f * stroke) - nod)
        if (pose.hasBall) {
            paint.circle(canvas, 5.4f, -5.3f, 1f, if (isDark) Color.WHITE else 0xFFE4EFF5.toInt())
            paint.ring(canvas, 5.4f, -5.3f, 1f, 0x80608EA8.toInt(), 0.13f)
        }
        drawPomelo(canvas, paint, pose, nod, if (walks) 0.16f * sin(step - 0.8f) else null, isDark)
        if (sleeps) drawBubble(canvas, paint, pose, isDark)
        canvas.restore()

        if (greets) {
            canvas.save()
            canvas.translate(2.3f, -1.7f)
            canvas.rotate(degrees(-1.55f + 0.38f * sin(pose.moodTime * 10f)))
            paint.block(canvas, -0.72f, -0.72f, 1.44f, 4f, 0.7f, FUR)
            canvas.restore()
        }
        if (pose.hasSkis) {
            paint.block(canvas, -2.2f, -3.6f, 0.24f, 4f, 0.1f, 0xFF5B6470.toInt())
            paint.block(canvas, 2.9f, -2f, 0.24f, 2.4f, 0.1f, 0xFF5B6470.toInt())
        }
    }

    private fun drawHead(canvas: Canvas, paint: SnowPaint, pose: CapyPose, sleeps: Boolean) {
        paint.block(canvas, -1.45f, -7.85f, 1.35f, 1.4f, 0.62f, SHADE)
        paint.oval(canvas, -0.8f, -7.1f, 0.3f, 0.34f, 0xFF7A5131.toInt())
        paint.block(canvas, -1.25f, -7.4f, 6f, 5.5f, 1.8f, 1.5f, 1.4f, 1.9f, HEAD)
        paint.block(canvas, 1.7f, -5.05f, 3.4f, 3.2f, 1.3f, 0.95f, 1.25f, 1.4f, PALE)
        if (pose.outfit == Outfit.ANTLERS) {
            paint.oval(canvas, 4.85f, -4.35f, 0.72f, 0.7f, 0xFFE5232B.toInt())
        } else {
            paint.block(canvas, 4.42f, -5f, 0.68f, 1.25f, 0.3f, 0.62f, 0.34f, 0.3f, 0xFF4A2F22.toInt())
        }
        path.rewind()
        path.moveTo(3f, -2.8f)
        path.lineTo(4.45f, -2.8f)
        paint.line(canvas, path, INK, 0.3f)
        paint.oval(canvas, 0.75f, -4.35f, 0.55f, 0.32f, 0xFFDF937B.toInt())

        if (pose.outfit == Outfit.SHADES && !sleeps) {
            paint.block(canvas, 0.2f, -6.25f, 2.4f, 1.25f, 0.4f, GLASSES)
            paint.block(canvas, 0.55f, -6.05f, 0.75f, 0.3f, 0.15f, 0xFF5D6A75.toInt())
            paint.block(canvas, -1.2f, -6f, 1.8f, 0.26f, 0.1f, GLASSES)
            return
        }
        // A dash of an eye. Being thrown around opens it a little, which is all there is to see.
        val isShut = sleeps || pose.time % 4.2f < 0.14f
        val open = when {
            isShut -> 0.2f
            pose.mood == Mood.HELD || pose.mood == Mood.FALL || pose.mood == Mood.DIZZY -> 0.7f
            else -> 0.52f
        }
        paint.block(canvas, 0.75f, if (isShut) -5.55f else -5.85f, 1.25f, open, min(0.22f, open / 2f), INK)
    }

    private fun drawScarf(canvas: Canvas, paint: SnowPaint, pose: CapyPose, neckX: Float, sleeps: Boolean, walks: Boolean) {
        // The end hangs down, and flies when Capy is fast.
        val fly = if (pose.hasSkis || pose.mood == Mood.FALL) 1f else if (walks) 0.25f else 0f
        val wave = sin(pose.time * if (fly > 0.5f) 14f else 2.4f) * if (fly > 0.5f) 0.35f else 0.12f
        canvas.save()
        canvas.translate(-1.35f, if (sleeps) -1.5f else -2.2f)
        path.rewind()
        path.moveTo(-0.2f, 0.2f)
        path.quadTo(-1.4f * fly - 0.2f, 0.9f - 0.6f * fly + wave, -2.6f * fly - 0.5f, 2.1f - 2.1f * fly + wave * 2f)
        path.lineTo(-2.5f * fly + 0.75f, 2.3f - 1.3f * fly + wave * 2f)
        path.quadTo(-1.1f * fly + 0.6f, 1.3f - 0.2f * fly + wave, 0.7f, 0.5f)
        path.close()
        paint.shape(canvas, path, 0xFFB92E2A.toInt())
        canvas.restore()
        canvas.save()
        canvas.translate(0.7f + neckX, if (sleeps) -1.3f else -1.95f)
        canvas.rotate(-6f)
        paint.block(canvas, -2.7f, -0.75f, 5f, 1.5f, 0.7f, RED)
        canvas.restore()
    }

    /** Held in the mouth. */
    private fun drawBroom(canvas: Canvas, paint: SnowPaint, angle: Float) {
        canvas.save()
        canvas.translate(4.3f, -2.8f)
        canvas.rotate(degrees(angle))
        paint.block(canvas, -0.2f, -1.4f, 0.42f, 4.6f, 0.2f, 0xFF8A5A34.toInt())
        paint.block(canvas, -0.8f, 3f, 1.7f, 0.5f, 0.2f, 0xFFC0392B.toInt())
        paint.block(canvas, -1f, 3.35f, 2.1f, 1.7f, 0.35f, 0xFFE6B75E.toInt())
        for (x in BRISTLES) paint.block(canvas, x, 3.9f, 0.16f, 1.1f, 0.08f, 0xFFBD8F39.toInt())
        canvas.restore()
    }

    /** The pomelo is a little late in everything Capy does. */
    private fun drawPomelo(canvas: Canvas, paint: SnowPaint, pose: CapyPose, nod: Float, sway: Float?, isDark: Boolean) {
        val floats = when {
            pose.hop > 0f -> sin(PI.toFloat() * pose.hop).let { it * it } * 1.1f
            pose.mood == Mood.FALL && !pose.hasSkis -> 0.8f
            else -> 0f
        }
        val roll = when (pose.mood) {
            Mood.DIZZY -> 0.8f * sin(pose.moodTime * 8f)
            Mood.HELD -> -pose.tilt * 0.9f
            else -> sway ?: (0.08f * sin(pose.time * 1.3f))
        }
        canvas.save()
        canvas.translate(1.7f + roll, -8.5f - floats)
        canvas.rotate(degrees(roll * 0.4f - nod * 0.5f))
        paint.oval(canvas, 0f, 0f, 1.62f, 1.42f, 0xFFFFC23D.toInt())
        canvas.save()
        canvas.clipPath(pomelo)
        paint.oval(canvas, -0.3f, 0.95f, 2f, 1.1f, 0xFFF3A42A.toInt())
        paint.oval(canvas, 0.05f, -0.2f, 1.42f, 1.12f, 0xFFFFC945.toInt())
        paint.oval(canvas, -0.55f, -0.55f, 0.52f, 0.36f, 0xFFFFE9A8.toInt())
        canvas.restore()
        for ((x, y, angle, color) in LEAVES) {
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(angle)
            paint.oval(canvas, 0.62f, 0f, 0.72f, 0.36f, color)
            canvas.restore()
        }
        if (pose.outfit == Outfit.HAT) {
            canvas.save()
            canvas.translate(-0.1f, -1.1f)
            canvas.rotate(-8f)
            path.rewind()
            path.moveTo(-1.35f, 0f)
            path.quadTo(-1.3f, -1.1f, -1.75f, -1.35f)
            path.lineTo(-2.35f, -1.15f)
            path.quadTo(-2.1f, -2.7f, -0.5f, -2.75f)
            path.quadTo(1.05f, -2.6f, 1.35f, 0f)
            path.close()
            paint.shape(canvas, path, RED)
            paint.block(canvas, -1.6f, -0.35f, 3.2f, 0.75f, 0.37f, Color.WHITE)
            paint.oval(canvas, -2.15f, -1f, 0.6f, 0.6f, Color.WHITE)
            canvas.restore()
        }
        if (pose.outfit == Outfit.ANTLERS) for (side in SIDES) {
            path.rewind()
            path.moveTo(side * 1.5f, 0.9f)
            path.quadTo(side * 2.3f, -0.7f, side * 2.1f, -2.1f)
            path.moveTo(side * 2.1f, -0.6f)
            path.lineTo(side * 3.1f, -1.4f)
            paint.line(canvas, path, ANTLER, 0.46f)
        }
        if (pose.mood == Mood.SLEEP && pose.moodTime > 2f) {
            // Snow gathers on whoever sleeps outside.
            val snow = ((pose.moodTime - 2f) / 9f).coerceIn(0f, 1f)
            paint.oval(canvas, 0f, if (pose.outfit == Outfit.HAT) -3.7f else -1.35f, 1.1f * snow, 0.45f * snow, if (isDark) Color.WHITE else 0xFFDFEAF1.toInt())
        }
        canvas.restore()
    }

    private fun drawBubble(canvas: Canvas, paint: SnowPaint, pose: CapyPose, isDark: Boolean) {
        val size = 0.5f + 0.5f * sin(pose.moodTime * 1.8f - 1.2f)
        paint.circle(canvas, 5.05f + 0.5f * size, -3.9f - 0.35f * size, 0.35f + 0.8f * size, if (isDark) 0xFF9FD0EA.toInt() else 0xFFA9D8EE.toInt(), 0.8f)
        paint.circle(canvas, 4.8f + 0.35f * size, -4.2f - 0.6f * size, 0.12f + 0.16f * size, Color.WHITE)
    }

    private fun degrees(angle: Float) = angle * 180f / PI.toFloat()

    private data class Leaf(val x: Float, val y: Float, val angle: Float, val color: Int)

    /** Seconds it takes to spring back after a landing. */
    private const val LANDING = 0.26f
    private val SIDES = floatArrayOf(-1f, 1f)
    private val BRISTLES = floatArrayOf(-0.5f, 0.1f)
    private val LEAVES = listOf(Leaf(0.1f, -1.25f, -31f, 0xFF4E9F3A.toInt()), Leaf(0.15f, -1.3f, 10f, 0xFF66BF4C.toInt()))
}
