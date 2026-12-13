package uz.eldor.ai.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import uz.eldor.ai.domain.models.AssistantState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Holatga mos asosiy rang. */
fun AssistantState.color(): Color = when (this) {
    AssistantState.IDLE -> EldorColors.Cyan
    AssistantState.LISTENING -> EldorColors.Turquoise
    AssistantState.THINKING -> EldorColors.Cyan
    AssistantState.SPEAKING -> EldorColors.Cyan
    AssistantState.EXECUTING -> EldorColors.Gold
    AssistantState.ERROR -> EldorColors.Error
}

/** Sakkiz qirrali yulduz (o'zbek girih naqshining asosiy elementi): ikki kesishgan kvadrat. */
private fun DrawScope.eightPointStar(center: Offset, radius: Float, color: Color, strokeWidth: Float, rotation: Float = 0f) {
    for (k in 0..1) {
        val path = Path()
        for (i in 0..3) {
            val angle = (rotation + k * 45f + i * 90f + 45f) * PI.toFloat() / 180f
            val p = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        drawPath(path, color, style = Stroke(width = strokeWidth))
    }
}

/**
 * Animatsiyali markaziy AI orb. Holatlar: kutish (sekin nafas), tinglash (ovoz darajasiga qarab kengayadi),
 * fikrlash (tez aylanuvchi yoylar), javob berish (to'lqinlar), buyruq bajarish (oltin), xatolik (qizil).
 */
@Composable
fun AiOrb(state: AssistantState, level: Float, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "orb")
    val speed = when (state) {
        AssistantState.THINKING -> 1400
        AssistantState.EXECUTING -> 1800
        AssistantState.LISTENING -> 3000
        else -> 9000
    }
    val rotation by transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(speed, easing = LinearEasing)), label = "rot",
    )
    val slowRotation by transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(40_000, easing = LinearEasing)), label = "slow",
    )
    val breath by transition.animateFloat(
        0.92f, 1.04f,
        infiniteRepeatable(tween(if (state == AssistantState.SPEAKING) 520 else 2600), RepeatMode.Reverse), label = "breath",
    )
    val wave by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "wave")
    val color by animateColorAsState(state.color(), tween(500), label = "color")
    val levelAnimated by animateFloatAsState(level, tween(90), label = "level")
    val accent = EldorColors.Gold

    Canvas(modifier) {
        val c = center
        val base = min(size.width, size.height) / 2f
        val boost = if (state == AssistantState.LISTENING) 1f + levelAnimated * 0.18f else breath
        val core = base * 0.42f * boost

        // Tashqi nur
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.08f), Color.Transparent), c, base),
            radius = base, center = c,
        )

        // Javob berish: tarqaluvchi to'lqin halqalari
        if (state == AssistantState.SPEAKING || state == AssistantState.LISTENING) {
            for (i in 0..2) {
                val p = (wave + i / 3f) % 1f
                drawCircle(
                    color.copy(alpha = (1f - p) * 0.45f), radius = core + (base - core) * p, center = c,
                    style = Stroke(width = 2.5f),
                )
            }
        }

        // Aylanuvchi yoylar
        val ringR = base * 0.72f
        rotate(rotation, c) {
            drawArc(
                color, 0f, if (state == AssistantState.THINKING) 110f else 70f, false,
                topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2, ringR * 2),
                style = Stroke(width = base * 0.025f, cap = StrokeCap.Round),
            )
            drawArc(
                color.copy(alpha = 0.6f), 180f, 50f, false,
                topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2, ringR * 2),
                style = Stroke(width = base * 0.015f, cap = StrokeCap.Round),
            )
        }
        val ring2 = base * 0.84f
        rotate(-rotation * 0.6f, c) {
            drawArc(
                accent.copy(alpha = 0.7f), 90f, 40f, false,
                topLeft = Offset(c.x - ring2, c.y - ring2), size = Size(ring2 * 2, ring2 * 2),
                style = Stroke(width = base * 0.012f, cap = StrokeCap.Round),
            )
            drawArc(
                accent.copy(alpha = 0.4f), 270f, 25f, false,
                topLeft = Offset(c.x - ring2, c.y - ring2), size = Size(ring2 * 2, ring2 * 2),
                style = Stroke(width = base * 0.012f, cap = StrokeCap.Round),
            )
        }
        // Nuqtali halqa (o'lchov shkalasi)
        for (i in 0 until 48) {
            val a = (i * 7.5f + slowRotation) * PI.toFloat() / 180f
            val r1 = base * 0.93f
            val r2 = if (i % 6 == 0) base * 0.87f else base * 0.9f
            drawLine(
                color.copy(alpha = if (i % 6 == 0) 0.7f else 0.25f),
                Offset(c.x + r1 * cos(a), c.y + r1 * sin(a)), Offset(c.x + r2 * cos(a), c.y + r2 * sin(a)),
                strokeWidth = 2f,
            )
        }

        // Yadro
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.95f), color, color.copy(alpha = 0.55f), color.copy(alpha = 0.05f)),
                c, core,
            ),
            radius = core, center = c,
        )
        // Yadro ichidagi girih yulduzi
        eightPointStar(c, core * 0.62f, accent.copy(alpha = 0.75f), base * 0.012f, slowRotation)
        eightPointStar(c, core * 0.38f, Color.White.copy(alpha = 0.5f), base * 0.008f, -slowRotation)
    }
}

/** Mikrofon darajasiga bog'langan ovoz to'lqini. Faol bo'lmaganda tekis chiziq. */
@Composable
fun VoiceWaveform(level: Float, active: Boolean, color: Color, modifier: Modifier = Modifier, bars: Int = 36) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "phase")
    val amp by animateFloatAsState(if (active) max(0.12f, level) else 0.03f, tween(120), label = "amp")
    Canvas(modifier) {
        val w = size.width / bars
        val mid = size.height / 2f
        for (i in 0 until bars) {
            val x = i * w + w / 2
            val envelope = sin(PI.toFloat() * i / (bars - 1))
            val h = (0.15f + 0.85f * ((sin(phase + i * 0.55f) + 1f) / 2f)) * envelope * amp * size.height
            val half = max(2f, h / 2f)
            drawLine(
                color.copy(alpha = 0.35f + 0.65f * envelope),
                Offset(x, mid - half), Offset(x, mid + half),
                strokeWidth = w * 0.45f, cap = StrokeCap.Round,
            )
        }
    }
}

/** Fon: to'q ko'k gradient va juda nozik o'zbek geometrik naqshi. */
@Composable
fun OrnamentBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.3f
    val lineColor = if (dark) EldorColors.Gold.copy(alpha = 0.06f) else Color(0xFF9C7A12).copy(alpha = 0.06f)
    val glow = if (dark) EldorColors.Cyan.copy(alpha = 0.07f) else Color(0xFF006E80).copy(alpha = 0.05f)
    val top = scheme.background
    val bottom = if (dark) EldorColors.NavyLight else scheme.surfaceVariant
    Box(
        modifier.drawWithCache {
            val gradient = Brush.verticalGradient(listOf(top, bottom))
            val glowBrush = Brush.radialGradient(listOf(glow, Color.Transparent), Offset(size.width / 2, size.height * 0.32f), size.width)
            val step = 72.dp.toPx()
            onDrawBehind {
                drawRect(gradient)
                drawRect(glowBrush)
                var y = 0f
                var row = 0
                while (y < size.height + step) {
                    var x = if (row % 2 == 0) 0f else step / 2
                    while (x < size.width + step) {
                        eightPointStar(Offset(x, y), step * 0.32f, lineColor, 1.2f)
                        drawCircle(lineColor, radius = step * 0.09f, center = Offset(x, y), style = Stroke(1f))
                        x += step
                    }
                    y += step * 0.75f
                    row++
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) { content() }
    }
}
