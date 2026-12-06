package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Tracks actual consumed vertical scroll distance with hysteresis thresholds
 * so scrolling down hides chrome smoothly and scrolling up reveals it without jitter.
 */
@Composable
fun rememberAutoHideNestedScrollConnection(
    hideThreshold: Dp = 20.dp,
    showThreshold: Dp = 12.dp,
    onVisibilityChange: (Boolean) -> Unit
): NestedScrollConnection {
    val density = LocalDensity.current
    val hidePx = with(density) { hideThreshold.toPx() }
    val showPx = with(density) { showThreshold.toPx() }
    val latestCallback by rememberUpdatedState(onVisibilityChange)

    return remember(hidePx, showPx) {
        object : NestedScrollConnection {
            private var accumulatedDelta = 0f

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val dy = consumed.y
                if (dy < -0.5f) {
                    // User scrolling down (finger moving up)
                    if (accumulatedDelta > 0f) accumulatedDelta = 0f
                    accumulatedDelta += dy
                    if (accumulatedDelta <= -hidePx) {
                        latestCallback(false)
                        accumulatedDelta = 0f
                    }
                } else if (dy > 0.5f) {
                    // User scrolling up (finger moving down)
                    if (accumulatedDelta < 0f) accumulatedDelta = 0f
                    accumulatedDelta += dy
                    if (accumulatedDelta >= showPx) {
                        latestCallback(true)
                        accumulatedDelta = 0f
                    }
                } else if (available.y > 4f && dy == 0f) {
                    // Reached top boundary and pulling down
                    latestCallback(true)
                    accumulatedDelta = 0f
                }
                return Offset.Zero
            }
        }
    }
}

@Composable
fun AutoHideTopContainer(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(
            animationSpec = tween(durationMillis = 220),
            expandFrom = Alignment.Top
        ) + fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = shrinkVertically(
            animationSpec = tween(durationMillis = 220),
            shrinkTowards = Alignment.Top
        ) + fadeOut(animationSpec = tween(durationMillis = 160))
    ) {
        content()
    }
}

@Composable
fun AutoHideBottomContainer(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = 220),
            initialOffsetY = { it }
        ) + expandVertically(
            animationSpec = tween(durationMillis = 220),
            expandFrom = Alignment.Bottom
        ) + fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = 220),
            targetOffsetY = { it }
        ) + shrinkVertically(
            animationSpec = tween(durationMillis = 220),
            shrinkTowards = Alignment.Bottom
        ) + fadeOut(animationSpec = tween(durationMillis = 160))
    ) {
        content()
    }
}

@Composable
fun AutoHideFabContainer(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = scaleIn(animationSpec = tween(durationMillis = 200), initialScale = 0.8f) +
            fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = scaleOut(animationSpec = tween(durationMillis = 180), targetScale = 0.8f) +
            fadeOut(animationSpec = tween(durationMillis = 150))
    ) {
        content()
    }
}
