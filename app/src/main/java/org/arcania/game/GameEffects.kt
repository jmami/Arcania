package org.arcania.game

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Music quiz: celebrations and feedback — confetti, the podium, haptics.
 */

// ---------------------------------------------------------------- haptics

enum class Buzz { PRESS, RIGHT, WRONG }

fun View.buzz(kind: Buzz) {
    val constant = when (kind) {
        Buzz.PRESS -> HapticFeedbackConstants.LONG_PRESS
        Buzz.RIGHT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        Buzz.WRONG -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
    }
    performHapticFeedback(constant)
}

// ---------------------------------------------------------------- confetti

private class Piece(
    val x: Float, // 0..1 start across the width
    val y: Float, // start height, as a fraction above the top (burst: around the origin)
    val vx: Float,
    val vy: Float,
    val spin: Float,
    val size: Float,
    val color: Color,
    val round: Boolean,
)

/**
 * Confetti falling over the whole box for [durationMs]. With [burst], it bursts from the
 * centre instead of raining from the top. Restart it by changing [key].
 */
@Composable
fun Confetti(colors: List<Color>, key: Any?, modifier: Modifier = Modifier, burst: Boolean = false, count: Int = 120, durationMs: Int = 3200) {
    val pieces = remember(key) {
        val r = Random(key.hashCode())
        List(count) {
            val angle = r.nextFloat() * 2 * PI.toFloat()
            val speed = 0.4f + r.nextFloat() * 0.8f
            Piece(
                x = if (burst) 0.5f else r.nextFloat(),
                y = if (burst) 0.4f else -r.nextFloat() * 0.6f,
                vx = if (burst) cos(angle) * speed * 0.6f else (r.nextFloat() - 0.5f) * 0.15f,
                vy = if (burst) sin(angle) * speed - 0.5f else 0.35f + r.nextFloat() * 0.35f,
                spin = (r.nextFloat() - 0.5f) * 900f,
                size = 6f + r.nextFloat() * 8f,
                color = colors[r.nextInt(colors.size)],
                round = r.nextInt(3) == 0,
            )
        }
    }
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { progress.animateTo(1f, tween(durationMs, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize()) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        val seconds = t * durationMs / 1000f
        val fade = if (t > 0.75f) (1f - t) / 0.25f else 1f
        val scale = size.minDimension
        pieces.forEach { p ->
            // Bursts fall back under gravity; rain drifts down and sways.
            val gravity = if (burst) 0.9f * seconds * seconds else 0f
            val px = (p.x + p.vx * seconds) * size.width + if (burst) 0f else sin(seconds * 3 + p.spin) * 12f
            val py = p.y * size.height + (p.vy * seconds + gravity) * (if (burst) scale else size.height)
            if (py < -20 || py > size.height + 20) return@forEach
            val s = p.size.dp.toPx()
            val c = p.color.copy(alpha = fade)
            if (p.round) drawCircle(c, s / 2, Offset(px, py))
            else rotate(p.spin * seconds, Offset(px, py)) {
                drawRect(c, Offset(px - s / 2, py - s / 4), Size(s, s / 2))
            }
        }
    }
}

val ConfettiColors = listOf(
    Color(0xFFFFC83D), Color(0xFFF472B6), Color(0xFF60A5FA), Color(0xFF34D399), Color(0xFFA78BFA), Color(0xFFFB923C),
)

// ---------------------------------------------------------------- podium

/** The top three on steps of different heights, rising one after another. */
@Composable
fun Podium(state: GameState, modifier: Modifier = Modifier) {
    val order = state.standings.take(3)
    if (order.isEmpty()) return
    // Classic arrangement: 2nd, 1st, 3rd.
    val arranged = listOfNotNull(order.getOrNull(1), order[0], order.getOrNull(2))
    val heights = mapOf(0 to 132.dp, 1 to 96.dp, 2 to 72.dp)
    val medals = listOf("🥇", "🥈", "🥉")
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        arranged.forEach { i ->
            val team = state.config.teams[i]
            // Ties share a step.
            val rank = state.scores.count { it > state.scores[i] }
            val rise = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(150L * (2 - rank.coerceAtMost(2)))
                rise.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
            }
            val color = Color(team.color)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(104.dp).padding(horizontal = 4.dp),
            ) {
                Text(team.emoji, fontSize = if (rank == 0) 44.sp else 34.sp, modifier = Modifier.padding(bottom = 2.dp))
                Text(
                    team.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
                Text("${state.scores[i]}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .height(heights.getValue(rank.coerceAtMost(2)) * rise.value.coerceAtLeast(0.01f))
                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                        .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.35f)))),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text(medals[rank.coerceAtMost(2)], fontSize = 26.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- score pop

/** Scale for a score chip: a quick bounce whenever [score] goes up. */
@Composable
fun rememberScorePop(score: Int): Float {
    val pop = remember { Animatable(1f) }
    val last = remember { intArrayOf(score) }
    LaunchedEffect(score) {
        if (score > last[0]) {
            pop.snapTo(1f)
            pop.animateTo(1.18f, tween(140, easing = FastOutSlowInEasing))
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
        last[0] = score
    }
    return pop.value
}
