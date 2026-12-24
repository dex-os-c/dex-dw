package com.dex.dw.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Pastel bento tokens, taken 1:1 from the Dex DW reference HTML. */
object Bento {
    val Card = Color(0xFF0D1828)
    val Ink = Color(0xFFE6F7FF)
    val Muted = Color(0xFF7C7C88)
    val Gray = Color(0xFF06090F)
    val Black = Color(0xFF0E0E10)
    val NavDark = Color(0xFF1A1A1F)
    val NavIdle = Color(0xFF8C8C98)
    val Hairline = Color(0xFF32323F)
    val Peach = Color(0xFF5D2C14)
    val Peach2 = Color(0xFFE27F4F)
    val Lavender = Color(0xFF2C145D)
    val Lavender2 = Color(0xFF2B155B)
    val Mint = Color(0xFF325D14)
    val Mint2 = Color(0xFF5DB637)
    val Sky = Color(0xFF14325D)
    val Sky2 = Color(0xFF4F8BE0)
    val Yellow = Color(0xFF5D4D14)
    val Pink = Color(0xFF5D142E)
    val Orange = Color(0xFF5D2C14)
    val DexSheet = Color(0xFF06090F)
    val Napping = Color(0xFF2A1957)

    /** Tile colours cycled through the App Guard grid. */
    val TileCycle = listOf(Peach, Lavender, Mint, Sky, Pink, Yellow)
}

/** Shorthand text style: size in sp, weight, tracking and optional line-height multiple. */
fun bt(
    size: Float,
    weight: FontWeight = FontWeight.SemiBold,
    ls: Float = 0f,
    color: Color = Bento.Ink,
    lh: Float? = null
): TextStyle = TextStyle(
    fontFamily = DexFontFamily,
    fontSize = size.sp,
    fontWeight = weight,
    letterSpacing = ls.sp,
    color = color,
    lineHeight = if (lh != null) (size * lh).sp else TextUnit.Unspecified,
    fontFeatureSettings = "tnum"
)

/** One-line toast hook provided by the app scaffold. */
val LocalBentoToast = compositionLocalOf<(String) -> Unit> { {} }

@Composable
fun Modifier.bentoClickable(onClick: () -> Unit, pressedScale: Float = 0.97f): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(160),
        label = "bentoPress"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

@Composable
fun BentoTile(
    color: Color,
    modifier: Modifier = Modifier,
    radius: Dp = 28.dp,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier
    if (onClick != null) m = m.bentoClickable(onClick)
    m = m.clip(RoundedCornerShape(radius)).background(color).padding(padding)
    Column(modifier = m, content = content)
}

@Composable
fun BentoPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    small: Boolean = false,
    enabled: Boolean = true
) {
    val bg = if (outlined) Color.White else Bento.Ink
    val fg = if (outlined) Bento.Ink else Color.White
    var m = modifier
        .alpha(if (enabled) 1f else 0.4f)
        .bentoClickable(onClick = { if (enabled) onClick() }, pressedScale = 0.95f)
        .clip(CircleShape)
        .background(bg)
    if (outlined) m = m.border(1.5.dp, Bento.Ink, CircleShape)
    Box(
        modifier = m.padding(
            vertical = if (small) 10.dp else 14.dp,
            horizontal = if (small) 18.dp else 0.dp
        ),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, style = bt(if (small) 13f else 14f, FontWeight.Bold, color = fg))
    }
}

@Composable
fun BentoSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val track by animateColorAsState(
        targetValue = if (checked) Bento.Ink else Bento.Ink.copy(alpha = 0.2f),
        animationSpec = tween(250),
        label = "bentoSwitchTrack"
    )
    val knobX by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "bentoSwitchKnob"
    )
    Box(
        modifier = modifier
            .size(46.dp, 28.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(track)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobX, y = 3.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun BentoTag(text: String, dark: Boolean = false, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (dark) Bento.Ink else Color.White.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = bt(11f, FontWeight.Bold, color = if (dark) Color.White else Bento.Ink)
        )
    }
}

@Composable
fun BentoRoundButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bordered: Boolean = true
) {
    var m = modifier
        .size(42.dp)
        .bentoClickable(onClick, 0.9f)
        .clip(CircleShape)
        .background(Color.White)
    if (bordered) m = m.border(1.5.dp, Bento.Hairline, CircleShape)
    Box(modifier = m, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Bento.Ink,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** 10dp rounded progress bar on translucent ink, as `.lvb` in the reference. */
@Composable
fun BentoProgress(fraction: Float, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(1000),
        label = "bentoProgress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Bento.Ink.copy(alpha = 0.14f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(10.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Bento.Ink)
        )
    }
}

/** Large page title with an optional muted subtitle (`.ph`). */
@Composable
fun BentoPageHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 14.dp)) {
        Text(text = title, style = bt(28f, FontWeight.ExtraBold, -0.8f, lh = 1.1f))
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = bt(12f, FontWeight.SemiBold, color = Bento.Muted),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/** Back button, centred title, optional trailing action (`.ph .ctr`). */
@Composable
fun BentoCenteredHeader(
    title: String,
    subtitle: String? = null,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit = { Spacer(Modifier.width(42.dp)) },
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
    ) {
        leading()
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = title, style = bt(17f, FontWeight.ExtraBold, -0.2f))
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = bt(12f, FontWeight.SemiBold, color = Bento.Muted),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        trailing()
    }
}

/** Rounded square with an app's first letter (`.ai`). */
@Composable
fun BentoLetterBadge(letter: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(text = letter, style = bt(16f, FontWeight.ExtraBold))
    }
}

/** "3h07min" style number with small unit suffixes (`.big small`). */
fun bentoDuration(totalMinutes: Long, bigSp: Float, smallSp: Float = 16f, color: Color = Bento.Ink) =
    buildAnnotatedString {
        val m = totalMinutes.coerceAtLeast(0L)
        val h = m / 60
        val r = m % 60
        val big = SpanStyle(fontSize = bigSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03f * bigSp).sp, color = color)
        val small = SpanStyle(fontSize = smallSp.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp, color = color)
        withStyle(big) { append("$h") }
        withStyle(small) { append("h ") }
        withStyle(big) { append(r.toString().padStart(2, '0')) }
        withStyle(small) { append("min") }
    }

enum class MoodKind { HAPPY, CALM, SLEEPY, BORED, ANGRY, SHOCK }

/** Mood tile drawn on a 40x40 grid, ported from the reference SVG faces. */
@Composable
fun MoodFace(kind: MoodKind, background: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = size.minDimension / 40f
        val ink = Color(0xFFE6F7FF)
        val sw = 2.4f * s
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(ink, p(x1, y1), p(x2, y2), strokeWidth = sw, cap = StrokeCap.Round)
        fun dot(cx: Float, cy: Float, r: Float) = drawCircle(ink, radius = r * s, center = p(cx, cy))
        fun ring(cx: Float, cy: Float, r: Float) =
            drawCircle(ink, radius = r * s, center = p(cx, cy), style = stroke)
        fun curve(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, filled: Boolean = false) {
            val path = Path().apply {
                moveTo(x0 * s, y0 * s)
                quadraticTo(cx * s, cy * s, x1 * s, y1 * s)
                if (filled) close()
            }
            if (filled) drawPath(path, ink, style = Fill)
            drawPath(path, ink, style = stroke)
        }

        drawRoundRect(
            color = background,
            cornerRadius = CornerRadius(12f * s, 12f * s),
            size = androidx.compose.ui.geometry.Size(40f * s, 40f * s)
        )
        when (kind) {
            MoodKind.HAPPY -> {
                curve(9f, 17f, 12.5f, 12f, 16f, 17f)
                curve(24f, 17f, 27.5f, 12f, 31f, 17f)
                curve(12f, 24f, 20f, 34f, 28f, 24f, filled = true)
            }
            MoodKind.CALM -> {
                dot(14f, 17f, 1.6f)
                dot(26f, 17f, 1.6f)
                curve(13f, 25f, 20f, 31f, 27f, 25f)
            }
            MoodKind.SLEEPY -> {
                line(9f, 18f, 16f, 18f)
                line(24f, 18f, 31f, 18f)
                ring(20f, 27f, 2.4f)
            }
            MoodKind.BORED -> {
                line(9f, 18f, 16f, 18f)
                line(24f, 18f, 31f, 18f)
                line(14f, 27f, 26f, 27f)
            }
            MoodKind.ANGRY -> {
                line(9f, 12f, 17f, 15.5f)
                line(31f, 12f, 23f, 15.5f)
                dot(14f, 20f, 1.6f)
                dot(26f, 20f, 1.6f)
                curve(13f, 30f, 20f, 24f, 27f, 30f)
            }
            MoodKind.SHOCK -> {
                ring(14f, 17f, 3f)
                ring(26f, 17f, 3f)
                dot(20f, 28f, 3f)
                ring(20f, 28f, 3f)
            }
        }
    }
}

/** Mood colour for a day's usage relative to the goal (matches `kind()`/`KC` in the reference). */
fun moodKindForUsage(minutes: Long, goalMinutes: Int): MoodKind {
    val r = if (goalMinutes <= 0) 0.0 else minutes.toDouble() / goalMinutes.toDouble()
    return when {
        r < 0.62 -> MoodKind.HAPPY
        r < 0.85 -> MoodKind.CALM
        r <= 1.0 -> MoodKind.BORED
        r <= 1.12 -> MoodKind.ANGRY
        else -> MoodKind.SHOCK
    }
}

fun moodColor(kind: MoodKind): Color = when (kind) {
    MoodKind.HAPPY -> Bento.Mint
    MoodKind.CALM -> Bento.Sky
    MoodKind.SLEEPY -> Bento.Sky
    MoodKind.BORED -> Bento.Yellow
    MoodKind.ANGRY -> Bento.Orange
    MoodKind.SHOCK -> Bento.Lavender
}

/** Scroll padding that leaves room for the floating nav bar (`main{padding:14px 10px 104px}`). */
@Composable
fun bentoContentPadding(): PaddingValues {
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PaddingValues(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 104.dp + navInset)
}

/** Round crop of Mr. Dex's face on a flat colour (header avatar / nav orb). */
@Composable
fun DexFaceCircle(
    size: Dp,
    background: Color,
    modifier: Modifier = Modifier,
    zoom: Float = 2f,
    pose: DexPose = DexPose.IDLE
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.TopCenter
    ) {
        Image(
            painter = painterResource(pose.res),
            contentDescription = "Mr. Dex",
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    transformOrigin = TransformOrigin(0.5f, 0.05f)
                }
        )
    }
}

/** Pill filter chip (`.pc`): grey, ink when selected. */
@Composable
fun BentoChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) Bento.Ink else Bento.Gray)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, style = bt(13f, FontWeight.Bold, color = if (selected) Color.White else Bento.Ink))
    }
}
