package com.eggfine.hypergo.ui.festive

import android.graphics.Canvas
import android.graphics.Paint
import com.eggfine.hypergo.data.Festival
import kotlin.math.sin
import kotlin.random.Random

/** Positions are a function of elapsed foreground time, so a covered page has no work to do. */
internal class FestivalWeather(private val day: Festival, private val art: FestivalArt?) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val seeds = Random(day.ordinal).let { random -> FloatArray(180) { random.nextFloat() } }
    private val meteors = if (day.isShower) List(3) { Meteor(it, day == Festival.GEMINIDS) } else emptyList()
    private var lastTime = 0f

    fun meteorAt(x: Float, y: Float): Int? = meteors.indexOfFirst { it.hit(x, y) }.takeIf { it >= 0 }

    fun wish(index: Int) = meteors[index].wish(lastTime)

    private val rising = day == Festival.LANTERN || day == Festival.CHILD || day == Festival.HALLOWEEN

    fun draw(canvas: Canvas, width: Float, height: Float, time: Float, dark: Boolean, shown: Float) {
        if (day.isShower) return meteors(canvas, width, height, time, dark)
        val term = day.term
        val rain = day == Festival.QINGMING || term == 3 || term == 7
        val count = if (term >= 0) 12 else if (rain) 30 else 34
        val distance = height + 38f
        val speed = when {
            rain -> 150f
            day == Festival.QIXI || day == Festival.EID -> 2f
            else -> 14f
        }
        for (i in 0 until if (height < 300f) count / 2 else count) {
            val z = seeds[120 + i]
            val y0 = (seeds[60 + i] * distance + time * speed * (1f + z)) % distance
            val y = (if (rising) distance - y0 else y0) - 18f
            val x = seeds[i] * width + if (rain) 0f else sin(time * .54f + i) * 11f
            val clear = when {
                x < width * .56f && y < 265f -> .16f
                height > 300f && y < 85f -> .23f
                height > 300f -> (1f - (y / height - .35f) * 1.6f).coerceIn(.06f, 1f)
                else -> 1f
            }
            val alpha = (.31f + .48f * z) * (.33f + .67f * shown) * clear
            val radius = 2.1f + z * 3.5f
            when {
                rain -> {
                    pen.color = if (term == 7) 0xFF679DC5.toInt() else 0xFF9099A0.toInt()
                    pen.alpha = (alpha * 128f).toInt()
                    pen.strokeWidth = .65f
                    canvas.drawLine(x, y, x - 1.5f, y + 7f + z * 6f, pen)
                }
                term >= 0 -> {
                    pen.color = TERM_COLORS[term] or 0xFF000000.toInt()
                    pen.alpha = (alpha * 178f).toInt()
                    canvas.save()
                    canvas.rotate(i * 37f + time * (12f + term), x, y)
                    when (term) {
                        0, 1, 21, 22 -> {
                            pen.strokeWidth = 1.1f
                            repeat(3) {
                                canvas.drawLine(x - radius, y, x + radius, y, pen)
                                canvas.rotate(60f, x, y)
                            }
                        }
                        2, 4, 5, 16, 17 -> repeat(5) {
                            canvas.drawOval(x, y - radius * .38f, x + radius, y + radius * .38f, pen)
                            canvas.rotate(72f, x, y)
                        }
                        else -> canvas.drawOval(x - radius, y - radius * .43f, x + radius, y + radius * .43f, pen)
                    }
                    canvas.restore()
                }
                else -> {
                    canvas.save()
                    canvas.rotate(i * 137f + sin(time * .84f + i) * 46f, x, y)
                    art?.particle(canvas, i, x, y, radius, alpha, dark)
                    canvas.restore()
                }
            }
        }
    }

    private fun meteors(canvas: Canvas, width: Float, height: Float, time: Float, dark: Boolean) {
        lastTime = time
        for (star in meteors) {
            star.move(width, height, time)
            pen.color = if (dark) 0xFFFFE6AC.toInt() else 0xFF425CB0.toInt()
            for (j in 0..11) {
                pen.strokeWidth = 2.1f - .15f * j
                pen.alpha = (star.brightness * (224 - j * 19)).toInt()
                val a = j / 12f
                val b = (j + 1) / 12f
                canvas.drawLine(star.x + a * star.vx, star.y + a * star.vy, star.x + b * star.vx, star.y + b * star.vy, pen)
            }
            pen.alpha = (star.brightness * 50f).toInt()
            canvas.drawCircle(star.x, star.y, 5.6f, pen)
            pen.alpha = (star.brightness * 255f).toInt()
            canvas.drawCircle(star.x, star.y, 2.4f, pen)
            val age = time - star.wishAt
            if (age in 0f..1.15f) {
                val q = age / 1.15f
                canvas.save()
                canvas.translate(star.wishX, star.wishY)
                pen.alpha = (240f * (1f - q)).toInt()
                pen.strokeWidth = 1.7f
                val radius = 5f + 31f * q * (2f - q)
                repeat(12) {
                    val r = if (it % 2 == 0) radius else radius * .68f
                    canvas.drawLine(r, 0f, r + 9f * (1f - q), 0f, pen)
                    canvas.rotate(30f)
                }
                canvas.restore()
            }
        }
    }

    private companion object {
        val TERM_COLORS = intArrayOf(
            0x72ABCA, 0x8F98D4, 0xF78DA6, 0x9BA7BC, 0xFFC14B, 0xEC80BC,
            0, 0x679DC5, 0x53BD90, 0xB9BE43, 0xD9AA45, 0x3AAFA4,
            0x5DA6C6, 0xF6A145, 0xE8AE2C, 0xDC832C, 0x7FBDAA, 0xF09732,
            0xCA6C44, 0xDA4E34, 0xA39DC9, 0x9ABBDD, 0x64ACD8, 0
        )
    }
}
