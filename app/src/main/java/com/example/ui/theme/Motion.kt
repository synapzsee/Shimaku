package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

val LocalReduceMotion = staticCompositionLocalOf { false }

object ShimakuMotion {
    val EaseOutEntrance = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EaseInExit = CubicBezierEasing(0.64f, 0f, 0.78f, 0f)
    val EaseInOutMove = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)

    const val DURATION_ENTER_MS = 220
    const val DURATION_EXIT_MS = 176
    const val DURATION_MOVE_MS = 240
    const val DURATION_DROPDOWN_MS = 180
    const val STAGGER_ROW_MS = 30

    const val PRESS_SCALE = 0.97f
    const val POPOVER_START_SCALE = 0.95f
    const val KNOB_STRETCH_FACTOR = 0.12f

    val FlashcardFlipSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.76f,
        stiffness = 380f
    )

    fun <T> enterTween(durationMs: Int = DURATION_ENTER_MS, delayMs: Int = 0) =
        tween<T>(durationMillis = durationMs, delayMillis = delayMs, easing = EaseOutEntrance)

    fun <T> exitTween(durationMs: Int = DURATION_EXIT_MS) =
        tween<T>(durationMillis = durationMs, easing = EaseInExit)

    fun <T> moveTween(durationMs: Int = DURATION_MOVE_MS) =
        tween<T>(durationMillis = durationMs, easing = EaseInOutMove)

    fun popoverContentTransform(
        reduceMotion: Boolean,
        origin: TransformOrigin = TransformOrigin(0.5f, 0.9f)
    ): ContentTransform {
        if (reduceMotion) {
            return fadeIn(tween(1)) togetherWith fadeOut(tween(1))
        }
        return (fadeIn(enterTween(DURATION_DROPDOWN_MS)) + scaleIn(
            initialScale = POPOVER_START_SCALE,
            transformOrigin = origin,
            animationSpec = enterTween(DURATION_DROPDOWN_MS)
        )) togetherWith (fadeOut(exitTween((DURATION_DROPDOWN_MS * 0.8f).toInt())) + scaleOut(
            targetScale = POPOVER_START_SCALE,
            transformOrigin = origin,
            animationSpec = exitTween((DURATION_DROPDOWN_MS * 0.8f).toInt())
        ))
    }
}

fun Modifier.tactilePressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!reduceMotion && enabled && isPressed) ShimakuMotion.PRESS_SCALE else 1f,
        animationSpec = if (isPressed || reduceMotion) snap() else ShimakuMotion.enterTween(160),
        label = "tactile_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.staggeredRowReveal(
    index: Int,
    maxStaggerItems: Int = 8,
    offsetY: Dp = 10.dp
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion || index >= maxStaggerItems) {
        return@composed this
    }
    var hasRevealed by remember(index) { mutableStateOf(false) }
    val progress = remember(index) { Animatable(if (hasRevealed) 1f else 0f) }

    LaunchedEffect(index) {
        if (!hasRevealed) {
            val delay = index * ShimakuMotion.STAGGER_ROW_MS
            progress.animateTo(
                targetValue = 1f,
                animationSpec = ShimakuMotion.enterTween(
                    durationMs = ShimakuMotion.DURATION_ENTER_MS,
                    delayMs = delay
                )
            )
            hasRevealed = true
        }
    }

    val p = progress.value
    if (p >= 0.999f) {
        this
    } else {
        this.graphicsLayer {
            alpha = p
            translationY = (1f - p) * offsetY.toPx()
        }
    }
}

fun Modifier.rubberBandOverscroll(
    maxPullDp: Dp = 28.dp
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    var overscrollPx by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else overscrollPx,
        animationSpec = if (abs(overscrollPx) > 1f) snap() else ShimakuMotion.enterTween(200),
        label = "rubber_band_offset"
    )

    val connection = remember(reduceMotion) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!reduceMotion && source == NestedScrollSource.UserInput && available.y != 0f) {
                    overscrollPx = (overscrollPx + available.y * 0.25f)
                    return Offset.Zero
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                overscrollPx = 0f
                return androidx.compose.ui.unit.Velocity.Zero
            }

            override suspend fun onPostFling(
                consumed: androidx.compose.ui.unit.Velocity,
                available: androidx.compose.ui.unit.Velocity
            ): androidx.compose.ui.unit.Velocity {
                overscrollPx = 0f
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }

    this
        .nestedScroll(connection)
        .graphicsLayer {
            val limit = maxPullDp.toPx()
            translationY = animatedOffset.coerceIn(-limit, limit)
        }
}

@Composable
fun <T> BlurredIconSwap(
    targetState: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
            } else {
                (fadeIn(ShimakuMotion.enterTween(180)) + scaleIn(
                    initialScale = 0.88f,
                    animationSpec = ShimakuMotion.enterTween(180)
                )) togetherWith (fadeOut(ShimakuMotion.exitTween(140)) + scaleOut(
                    targetScale = 0.88f,
                    animationSpec = ShimakuMotion.exitTween(140)
                ))
            }
        },
        label = "blurred_icon_swap"
    ) { state ->
        val transitionBlur by animateFloatAsState(
            targetValue = if (!reduceMotion && this.transition.isRunning) 2.5f else 0f,
            animationSpec = tween(120),
            label = "icon_swap_blur"
        )
        val iconModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && transitionBlur > 0.2f) {
            Modifier.blur(transitionBlur.dp)
        } else {
            Modifier
        }
        Box(modifier = iconModifier, contentAlignment = Alignment.Center) {
            content(state)
        }
    }
}

@Composable
fun ConfirmationPulseRing(
    triggerCount: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val pulseProgress = remember { Animatable(0f) }
    var lastTrigger by remember { mutableStateOf(triggerCount) }

    LaunchedEffect(triggerCount) {
        if (triggerCount > lastTrigger && !reduceMotion) {
            pulseProgress.snapTo(0f)
            pulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = ShimakuMotion.enterTween(360)
            )
        }
        lastTrigger = triggerCount
    }

    val p = pulseProgress.value
    if (p > 0.01f && p < 0.99f) {
        Canvas(modifier = modifier) {
            val maxRadius = size.minDimension * 0.72f
            val radius = (size.minDimension * 0.34f) + (maxRadius - size.minDimension * 0.34f) * p
            drawCircle(
                color = color.copy(alpha = (1f - p) * 0.55f),
                radius = radius,
                style = Stroke(width = 2.5.dp.toPx() * (1f - p * 0.5f))
            )
        }
    }
}
