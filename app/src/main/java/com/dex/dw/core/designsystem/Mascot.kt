package com.dex.dw.core.designsystem

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dex.dw.R

/**
 * Mr. Dex (alias Dex) — the app mascot. Every pose is a transparent cut-out of the
 * official character sheet, stored in res/drawable-nodpi.
 */
enum class DexPose(@DrawableRes val res: Int) {
    HERO(R.drawable.dex_hero),
    IDLE(R.drawable.dex_idle),
    HAPPY(R.drawable.dex_happy),
    EXCITED(R.drawable.dex_excited),
    SAD(R.drawable.dex_sad),
    ANGRY(R.drawable.dex_angry),
    CONFUSED(R.drawable.dex_confused),
    THINKING(R.drawable.dex_thinking),
    SURPRISED(R.drawable.dex_surprised),
    SLEEPY(R.drawable.dex_sleepy),
    SHY(R.drawable.dex_shy),
    WALK1(R.drawable.dex_walk1),
    WALK2(R.drawable.dex_walk2),
    RUN1(R.drawable.dex_run1),
    RUN2(R.drawable.dex_run2),
    JUMP(R.drawable.dex_jump),
    SIT(R.drawable.dex_sit),
    LIE(R.drawable.dex_lie),
    ROLL(R.drawable.dex_roll),
    PLAY(R.drawable.dex_play),
    WAVE(R.drawable.dex_wave),
    THINK_SIT(R.drawable.dex_think_sit)
}

/**
 * Draws a Dex pose at [size] (height). Width follows the artwork's aspect ratio.
 * With [floating] he bobs gently, like the reference design's mascot.
 */
@Composable
fun DexMascot(
    pose: DexPose,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    floating: Boolean = false,
    contentDescription: String? = "Mr. Dex"
) {
    // Animates only where the screen asked for motion, to save battery elsewhere.
    val turn = if (floating) {
        rememberInfiniteTransition(label = "core").animateFloat(
            0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "spin"
        )
    } else null
    val neon = Color(0xFF22E1FF)
    Canvas(modifier.size(size).semantics { if (contentDescription != null) this.contentDescription = contentDescription }) {
        val r = this.size.minDimension / 2f
        val angle = turn?.value ?: 0f
        drawCircle(Color(0xFF07101C), r)
        drawCircle(neon.copy(alpha = 0.35f), r * 0.92f, style = Stroke(r * 0.02f))
        for (k in 0..2) {
            val inset = r * 0.25f
            drawArc(neon, angle + k * 120f, 70f, false, Offset(center.x - r + inset, center.y - r + inset),
                Size(2 * (r - inset), 2 * (r - inset)), style = Stroke(r * 0.07f))
        }
        drawCircle(neon.copy(alpha = 0.18f), r * 0.48f)
        drawCircle(neon, r * 0.22f)
    }
}

@Composable
fun DexAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    background: Color = Color(0xFFF2B7A6),
    pose: DexPose = DexPose.IDLE
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.BottomCenter
    ) {
        Image(
            painter = painterResource(pose.res),
            contentDescription = "Mr. Dex",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size * 0.92f)
        )
    }
}
