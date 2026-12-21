package com.theneotic.vinyltune.vinyl.fx

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.theneotic.vinyltune.vinyl.model.StylusEffect
import com.theneotic.vinyltune.vinyl.palette.VinylPaletteColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-GC fixed-pool particle engine for audio-reactive stylus contact FX.
 * Pre-allocates arrays once per turntable instance so 60/120fps frames allocate zero objects.
 */
class StylusEffectsEngine(private val maxParticles: Int = 72) {
    private val px = FloatArray(maxParticles)
    private val py = FloatArray(maxParticles)
    private val vx = FloatArray(maxParticles)
    private val vy = FloatArray(maxParticles)
    private val life = FloatArray(maxParticles)
    private val maxLife = FloatArray(maxParticles)
    private val pSize = FloatArray(maxParticles)
    private val seed = FloatArray(maxParticles)

    private val scarX = FloatArray(28)
    private val scarY = FloatArray(28)
    private val scarLife = FloatArray(28)
    private var scarHead = 0

    private var spawnCursor = 0
    private var ripplePhase = 0f

    fun step(
        dt: Float,
        isPlaying: Boolean,
        needlePos: Offset,
        center: Offset,
        effect: StylusEffect,
        energy: Float,
    ) {
        val clampedDt = dt.coerceIn(0f, 0.05f)
        if (effect == StylusEffect.NONE) {
            for (i in 0 until maxParticles) life[i] = 0f
            for (i in scarLife.indices) scarLife[i] = 0f
            return
        }

        ripplePhase += clampedDt * (1.8f + energy * 3.2f)

        // Advance live particles
        for (i in 0 until maxParticles) {
            if (life[i] > 0f) {
                px[i] += vx[i] * clampedDt
                py[i] += vy[i] * clampedDt
                if (effect == StylusEffect.SMOKE || effect == StylusEffect.FLOWERS) {
                    vx[i] *= 0.96f
                    vy[i] -= 18f * clampedDt
                } else {
                    vx[i] *= 0.94f
                    vy[i] *= 0.94f
                }
                life[i] -= clampedDt
            }
        }

        for (i in scarLife.indices) {
            if (scarLife[i] > 0f) scarLife[i] -= clampedDt
        }

        if (!isPlaying) return

        // Tangent vector along spinning groove at needle tip
        val dx = needlePos.x - center.x
        val dy = needlePos.y - center.y
        val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val tx = -dy / len
        val ty = dx / len

        if (effect == StylusEffect.GLOWING_SCAR) {
            scarX[scarHead] = needlePos.x
            scarY[scarHead] = needlePos.y
            scarLife[scarHead] = 0.75f + energy * 0.35f
            scarHead = (scarHead + 1) % scarX.size
        }

        val spawnCount = when (effect) {
            StylusEffect.FIRE_BURNOUT -> if (energy > 0.2f) 3 else 2
            StylusEffect.SMOKE -> 2
            StylusEffect.LIGHTNING -> if (energy > 0.35f) 2 else 1
            StylusEffect.GLITTER -> 2
            StylusEffect.FLOWERS -> if (Random.nextFloat() < 0.45f) 1 else 0
            StylusEffect.GLOWING_SCAR -> 1
            StylusEffect.WATER_RIPPLES, StylusEffect.NONE -> 0
        }

        repeat(spawnCount) {
            val idx = spawnCursor
            spawnCursor = (spawnCursor + 1) % maxParticles
            px[idx] = needlePos.x + (Random.nextFloat() - 0.5f) * 5f
            py[idx] = needlePos.y + (Random.nextFloat() - 0.5f) * 5f
            val speed = when (effect) {
                StylusEffect.FIRE_BURNOUT -> 90f + Random.nextFloat() * 140f + energy * 90f
                StylusEffect.SMOKE -> 24f + Random.nextFloat() * 38f
                StylusEffect.LIGHTNING -> 120f + Random.nextFloat() * 120f
                StylusEffect.GLITTER -> 48f + Random.nextFloat() * 90f
                StylusEffect.FLOWERS -> 36f + Random.nextFloat() * 58f
                else -> 50f + Random.nextFloat() * 60f
            }
            val spread = (Random.nextFloat() - 0.5f) * 0.85f
            val cosS = cos(spread)
            val sinS = sin(spread)
            val rvx = tx * cosS - ty * sinS
            val rvy = tx * sinS + ty * cosS
            vx[idx] = rvx * speed
            vy[idx] = rvy * speed
            val ml = when (effect) {
                StylusEffect.SMOKE -> 0.95f + Random.nextFloat() * 0.65f
                StylusEffect.FLOWERS -> 0.85f + Random.nextFloat() * 0.55f
                StylusEffect.LIGHTNING -> 0.16f + Random.nextFloat() * 0.14f
                else -> 0.35f + Random.nextFloat() * 0.42f
            }
            maxLife[idx] = ml
            life[idx] = ml
            pSize[idx] = when (effect) {
                StylusEffect.SMOKE -> 6f + Random.nextFloat() * 10f
                StylusEffect.FLOWERS -> 4f + Random.nextFloat() * 4.5f
                StylusEffect.FIRE_BURNOUT -> 2.2f + Random.nextFloat() * 3.8f
                else -> 1.8f + Random.nextFloat() * 2.8f
            }
            seed[idx] = Random.nextFloat()
        }
    }

    fun DrawScope.draw(
        effect: StylusEffect,
        needlePos: Offset,
        palette: VinylPaletteColors,
        energy: Float,
    ) {
        if (effect == StylusEffect.NONE) return

        // Water ripples expanding concentrically from the needle tip
        if (effect == StylusEffect.WATER_RIPPLES) {
            for (k in 0..2) {
                val p = ((ripplePhase + k * 0.33f) % 1f)
                val rad = 6f + p * (48f + energy * 24f)
                val alpha = (1f - p) * 0.62f
                drawCircle(
                    color = palette.secondary.copy(alpha = alpha),
                    radius = rad,
                    center = needlePos,
                    style = Stroke(width = 1.8f + (1f - p) * 2f),
                )
            }
            return
        }

        // Glowing scar trailing along groove history
        if (effect == StylusEffect.GLOWING_SCAR) {
            for (i in scarLife.indices) {
                val lf = scarLife[i]
                if (lf > 0f) {
                    val alpha = (lf / 1.1f).coerceIn(0f, 1f)
                    drawCircle(
                        color = palette.glow.copy(alpha = alpha * 0.55f),
                        radius = 3.5f + (1f - alpha) * 4f,
                        center = Offset(scarX[i], scarY[i]),
                    )
                }
            }
        }

        // Needle contact core glow
        val coreColor = when (effect) {
            StylusEffect.FIRE_BURNOUT -> Color(0xFFFFB74D)
            StylusEffect.LIGHTNING -> Color(0xFFB3E5FC)
            StylusEffect.SMOKE -> Color(0xFFE0E0E0)
            StylusEffect.GLITTER -> Color(0xFFFFF59D)
            StylusEffect.FLOWERS -> palette.secondary
            else -> palette.glow
        }
        drawCircle(
            color = coreColor.copy(alpha = (0.35f + energy * 0.45f).coerceIn(0f, 0.85f)),
            radius = 9f + energy * 8f,
            center = needlePos,
        )

        // Pooled particles
        for (i in 0 until maxParticles) {
            val lf = life[i]
            if (lf <= 0f) continue
            val t = (lf / maxLife[i]).coerceIn(0f, 1f)
            val pos = Offset(px[i], py[i])

            when (effect) {
                StylusEffect.FIRE_BURNOUT -> {
                    val col = if (t > 0.55f) Color(0xFFFFE082) else Color(0xFFFF6D00)
                    drawLine(
                        color = col.copy(alpha = t * 0.92f),
                        start = pos,
                        end = Offset(pos.x - vx[i] * 0.032f, pos.y - vy[i] * 0.032f),
                        strokeWidth = pSize[i] * t,
                        cap = StrokeCap.Round,
                    )
                }
                StylusEffect.SMOKE -> {
                    drawCircle(
                        color = Color(0xFFD8D6D2).copy(alpha = t * 0.22f),
                        radius = pSize[i] * (1.8f - t * 0.8f),
                        center = pos,
                    )
                }
                StylusEffect.LIGHTNING -> {
                    val jitter = (seed[i] - 0.5f) * 14f
                    val mid = Offset(pos.x - vx[i] * 0.02f + jitter, pos.y - vy[i] * 0.02f - jitter * 0.6f)
                    val tail = Offset(pos.x - vx[i] * 0.045f, pos.y - vy[i] * 0.045f)
                    val col = if (seed[i] > 0.5f) Color.White else Color(0xFF4FC3F7)
                    drawLine(col.copy(alpha = t), pos, mid, strokeWidth = 2.2f * t, cap = StrokeCap.Round)
                    drawLine(col.copy(alpha = t * 0.8f), mid, tail, strokeWidth = 1.6f * t, cap = StrokeCap.Round)
                }
                StylusEffect.GLITTER -> {
                    val twinkle = (0.5f + 0.5f * sin((seed[i] * 20f + ripplePhase * 6f).toDouble())).toFloat()
                    val r = pSize[i] * (0.7f + twinkle * 0.9f)
                    val col = if (seed[i] > 0.5f) Color(0xFFFFF8E1) else palette.secondary
                    drawLine(col.copy(alpha = t * 0.95f), Offset(pos.x - r, pos.y), Offset(pos.x + r, pos.y), strokeWidth = 1.6f)
                    drawLine(col.copy(alpha = t * 0.95f), Offset(pos.x, pos.y - r), Offset(pos.x, pos.y + r), strokeWidth = 1.6f)
                }
                StylusEffect.FLOWERS -> {
                    val rad = pSize[i] * (0.8f + (1f - t) * 0.5f)
                    val petalCol = if (seed[i] > 0.5f) palette.secondary else palette.glow
                    for (p in 0 until 5) {
                        val a = (p * 2.0 * PI / 5.0 + seed[i] * 4.0 + ripplePhase).toFloat()
                        drawCircle(
                            color = petalCol.copy(alpha = t * 0.85f),
                            radius = rad * 0.45f,
                            center = Offset(pos.x + cos(a) * rad * 0.55f, pos.y + sin(a) * rad * 0.55f),
                        )
                    }
                    drawCircle(Color(0xFFFFF3C4).copy(alpha = t), radius = rad * 0.3f, center = pos)
                }
                StylusEffect.GLOWING_SCAR -> {
                    drawCircle(palette.glow.copy(alpha = t * 0.75f), radius = pSize[i] * t, center = pos)
                }
                StylusEffect.WATER_RIPPLES, StylusEffect.NONE -> Unit
            }
        }
    }
}
