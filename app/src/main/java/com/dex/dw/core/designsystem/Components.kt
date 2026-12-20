package com.dex.dw.core.designsystem

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

enum class StatusTone {
    NEUTRAL,
    PRIMARY,
    SUCCESS,
    WARNING,
    DANGER,
    INFO
}

@Composable
private fun toneForeground(tone: StatusTone): Color = when (tone) {
    StatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    StatusTone.PRIMARY -> DexTheme.semantic.accent
    StatusTone.SUCCESS -> DexTheme.semantic.success
    StatusTone.WARNING -> DexTheme.semantic.warning
    StatusTone.DANGER -> DexTheme.semantic.danger
    StatusTone.INFO -> DexTheme.semantic.info
}

/** Bright fill used for rings and bars (the reference design's sky blue for PRIMARY). */
@Composable
private fun toneFill(tone: StatusTone): Color = when (tone) {
    StatusTone.NEUTRAL -> MaterialTheme.colorScheme.secondary
    StatusTone.PRIMARY -> DexTheme.semantic.chartPrimary
    else -> toneForeground(tone)
}

@Composable
private fun toneBackground(tone: StatusTone): Color = when (tone) {
    StatusTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
    StatusTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
    StatusTone.SUCCESS -> DexTheme.semantic.successContainer
    StatusTone.WARNING -> DexTheme.semantic.warningContainer
    StatusTone.DANGER -> DexTheme.semantic.dangerContainer
    StatusTone.INFO -> DexTheme.semantic.infoContainer
}

// ---------------------------------------------------------------------------
// Motion helpers
// ---------------------------------------------------------------------------

/**
 * Fades and lifts a composable into place once. Pass the item index to stagger a list.
 * The played flag survives scrolling and rotation, so items never replay.
 */
fun Modifier.dexEnter(index: Int = 0, offset: Dp = 20.dp): Modifier = composed {
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played) {
            delay((index * 55L).coerceAtMost(330L))
            progress.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
            played = true
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * offset.toPx()
    }
}

/** Wraps a list item so it fades and lifts in once, staggered by [index]. */
@Composable
fun DexEnterItem(index: Int = 0, content: @Composable () -> Unit) {
    Box(modifier = Modifier.dexEnter(index)) { content() }
}

/** Counts from zero to [target] on first show and glides to new values afterwards. */
@Composable
fun rememberAnimatedLong(target: Long, durationMillis: Int = 900): Long {
    val animatable = remember { Animatable(0f) }
    LaunchedEffect(target) {
        animatable.animateTo(
            targetValue = target.toFloat(),
            animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)
        )
    }
    return animatable.value.toLong()
}

@Composable
private fun rememberEnteringProgress(target: Float, durationMillis: Int): Float {
    var goal by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(target) { goal = target.coerceIn(0f, 1f) }
    val animated by animateFloatAsState(
        targetValue = goal,
        animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
        label = "dexProgress"
    )
    return animated
}

// ---------------------------------------------------------------------------
// Containers
// ---------------------------------------------------------------------------

@Composable
fun DexCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    @Suppress("UNUSED_PARAMETER") borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(DexTheme.spacing.cardRadius)
    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.975f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            label = "cardPress"
        )
        Surface(
            modifier = modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            onClick = onClick,
            shape = shape,
            color = containerColor,
            interactionSource = interaction
        ) {
            Column(
                modifier = Modifier
                    .animateContentSize()
                    .padding(DexTheme.spacing.md),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor
        ) {
            Column(
                modifier = Modifier
                    .animateContentSize()
                    .padding(DexTheme.spacing.md),
                content = content
            )
        }
    }
}

/**
 * Tonal group container. Rows inside are separated with DexHairlineDivider.
 */
@Composable
fun DexGroupedSurface(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DexTheme.spacing.cardRadius),
        color = containerColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(),
            content = content
        )
    }
}

@Composable
fun DexHairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = DexTheme.semantic.hairline
    )
}

/** Top-of-screen header: white translucent pill with a title, matching the reference `.dc` chip. */
@Composable
fun DexPill(
    text: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leading != null) leading()
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Screen intro: big heading on the left, Dex floating on the right, as in the reference Home hero. */
@Composable
fun DexScreenHero(
    title: String,
    pose: DexPose,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    mascotSize: Dp = 128.dp
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        DexMascot(pose = pose, size = mascotSize, floating = true)
    }
}

@Composable
fun DexSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun DexStatusChip(
    text: String,
    tone: StatusTone = StatusTone.NEUTRAL,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = toneBackground(tone)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = toneForeground(tone),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun DexMetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    tone: StatusTone = StatusTone.NEUTRAL
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = if (tone == StatusTone.NEUTRAL) MaterialTheme.colorScheme.onSurface else toneForeground(tone),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (supportingText != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Progress
// ---------------------------------------------------------------------------

@Composable
fun DexProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    tone: StatusTone = StatusTone.PRIMARY
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated = rememberEnteringProgress(clamped, durationMillis = 800)
    val fill = toneFill(tone)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(DexTheme.semantic.chartTrack)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) }
    ) {
        if (animated > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(fill)
            )
        }
    }
}

/** Circular progress ring. Animates sweep on first show and on every change. */
@Composable
fun DexRing(
    progress: Float,
    modifier: Modifier = Modifier,
    tone: StatusTone = StatusTone.PRIMARY,
    ringSize: Dp = 184.dp,
    strokeWidth: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated = rememberEnteringProgress(clamped, durationMillis = 1100)
    val track = DexTheme.semantic.chartTrack
    val fill = toneFill(tone)
    Box(
        modifier = modifier
            .size(ringSize)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = strokeWidth.toPx()
            val topLeft = Offset(sw / 2f, sw / 2f)
            val arcSize = Size(size.width - sw, size.height - sw)
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            if (animated > 0.001f) {
                drawArc(
                    color = fill,
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}

// ---------------------------------------------------------------------------
// Feedback surfaces
// ---------------------------------------------------------------------------

@Composable
fun DexEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    pose: DexPose = DexPose.SLEEPY
) {
    DexGroupedSurface(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DexTheme.spacing.lg, vertical = DexTheme.spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DexMascot(pose = pose, size = 96.dp, floating = true)
            Spacer(modifier = Modifier.height(DexTheme.spacing.sm))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                TextButton(onClick = onActionClick) {
                    Text(text = actionLabel)
                }
            }
        }
    }
}

@Composable
fun DexPermissionBanner(
    icon: ImageVector,
    title: String,
    rationale: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActionLabel: String? = null,
    onSecondaryActionClick: (() -> Unit)? = null,
    tone: StatusTone = StatusTone.WARNING
) {
    val semantic = DexTheme.semantic
    val accent = when (tone) {
        StatusTone.DANGER -> semantic.danger
        StatusTone.INFO -> semantic.info
        StatusTone.SUCCESS -> semantic.success
        else -> semantic.warning
    }
    val container = when (tone) {
        StatusTone.DANGER -> semantic.dangerContainer
        StatusTone.INFO -> semantic.infoContainer
        StatusTone.SUCCESS -> semantic.successContainer
        else -> semantic.warningContainer
    }
    val onContainer = when (tone) {
        StatusTone.DANGER -> semantic.onDangerContainer
        StatusTone.INFO -> semantic.onInfoContainer
        StatusTone.SUCCESS -> semantic.onSuccessContainer
        else -> semantic.onWarningContainer
    }
    DexGroupedSurface(modifier = modifier, containerColor = container) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DexTheme.spacing.md),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(22.dp)
            )
            Spacer(modifier = Modifier.width(DexTheme.spacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = onContainer
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = rationale,
                    style = MaterialTheme.typography.bodyMedium,
                    color = onContainer.copy(alpha = 0.82f)
                )
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)
                ) {
                    TextButton(
                        onClick = onActionClick,
                        colors = ButtonDefaults.textButtonColors(contentColor = accent)
                    ) {
                        Text(text = actionLabel)
                    }
                    if (secondaryActionLabel != null && onSecondaryActionClick != null) {
                        TextButton(
                            onClick = onSecondaryActionClick,
                            colors = ButtonDefaults.textButtonColors(contentColor = onContainer)
                        ) {
                            Text(text = secondaryActionLabel)
                        }
                    }
                }
            }
        }
    }
}
