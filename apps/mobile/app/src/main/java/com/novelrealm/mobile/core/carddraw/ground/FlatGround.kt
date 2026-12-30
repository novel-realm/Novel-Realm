package com.novelrealm.mobile.core.carddraw.ground

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withSave
import com.novelrealm.mobile.core.carddraw.matter.grain
import com.novelrealm.mobile.core.carddraw.press.CardContrast.mix
import com.novelrealm.mobile.core.carddraw.press.CardPress.WIDTH
import com.novelrealm.mobile.core.carddraw.stroke.Drift
import com.novelrealm.mobile.core.carddraw.stroke.fade
import com.novelrealm.mobile.core.carddraw.stroke.fill
import com.novelrealm.mobile.core.data.card.recipe.CardGlow
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

private const val SOFT_GRAIN = 2.4f
private const val LIFT_TINT = .42f
private const val LIGHT_BLEND = .08f
private const val SQUASH = .5f
private const val SKY_END = 14f
private const val SKY_BLEED = 16f
private const val RIDGE_SHADE = .25f
private const val FLOOR_DROP = 70f
private const val CORNER_X = 1100f
private const val CORNER_Y = -.06f
private const val LIGHT_STEPS = 12
private const val HORIZON_STEPS = 16
private const val HORIZON = .6f
private const val DEPTH = .2f
private const val FIRST_STOP = .22f
private const val SECOND_STOP = .62f
private const val RIDGE_STEP = 12
private const val RIDGE_SEED = 5

internal class FlatGround(private val tone: GroundTone, private val cardHeight: Float) {
    private val palette = tone.palette
    private val base = tone.color
    private val floor = tone.look.glow == CardGlow.FLOOR

    fun glow(canvas: Canvas) {
        val source = if (tone.automatic) palette.key else mix(base, Color.WHITE, LIFT_TINT)
        val lift = mix(source, Color.WHITE, LIGHT_BLEND)
        val colors = IntArray(LIGHT_STEPS + 1) { step ->
            val t = step.toDouble() / LIGHT_STEPS
            val power = if (floor) (t / .5).pow(1.7) else (t / .62).pow(1.9)

            fade(lift, if (step == LIGHT_STEPS) 0.0 else exp(-power))
        }

        val light = RadialGradient(0f, 0f, WIDTH, colors, null, Shader.TileMode.CLAMP)

        canvas.withSave {
            if (floor) {
                translate(WIDTH / 2, cardHeight + FLOOR_DROP)
                scale(1f, SQUASH)
            } else {
                translate(CORNER_X, cardHeight * CORNER_Y)
                scale(1f, cardHeight / WIDTH)
            }

            drawPaint(fill(lift).apply { shader = light })
        }

        grain(canvas, SOFT_GRAIN)
    }

    fun horizon(canvas: Canvas) {
        val y = cardHeight * HORIZON
        val colors = IntArray(HORIZON_STEPS + 1) { skyColor(it.toFloat() / HORIZON_STEPS) }
        val gradient = LinearGradient(0f, 0f, 0f, y + SKY_END, colors, null, Shader.TileMode.CLAMP)

        canvas.drawRect(0f, 0f, WIDTH, y + SKY_BLEED, fill(base).apply { shader = gradient })
        canvas.drawPath(ridge(y), fill(mix(base, Color.BLACK, RIDGE_SHADE)))
        grain(canvas, SOFT_GRAIN)
    }

    private fun skyColor(fraction: Float): Int {
        val key = if (tone.automatic) palette.key else mix(base, Color.WHITE, .25f)
        val second = if (tone.automatic) palette.second else mix(base, Color.WHITE, .6f)
        val middle = if (tone.automatic) palette.mid else mix(base, key, .4f)
        val intensity = exp(-(1 - fraction) * HORIZON / DEPTH)

        return when {
            intensity < FIRST_STOP -> mix(base, middle, intensity / FIRST_STOP)
            intensity < SECOND_STOP -> mix(middle, key, (intensity - FIRST_STOP) / (SECOND_STOP - FIRST_STOP))
            else -> mix(key, second, (intensity - SECOND_STOP) / (1 - SECOND_STOP))
        }
    }

    private fun ridge(y: Float): Path {
        val drift = Drift(RIDGE_SEED, 300.0)

        return Path().apply {
            moveTo(0f, cardHeight)

            for (x in 0..WIDTH.toInt() step RIDGE_STEP) {
                val wave = drift(x.toDouble()) * 15 + sin(x / 170.0) * 3
                lineTo(x.toFloat(), y + wave.toFloat())
            }

            lineTo(WIDTH, cardHeight)
            close()
        }
    }
}
