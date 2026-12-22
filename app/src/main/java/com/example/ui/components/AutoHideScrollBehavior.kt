package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Continuous, 1:1 finger-tracking scroll chrome state.
 *
 * Unlike boolean AnimatedVisibility containers that resize layout height during scroll
 * (causing list jitter/offset jumps), this state tracks real-time scroll pixels in [offsetPx]
 * and drives GPU-only [graphicsLayer] translations on overlay top/bottom bars while leaving
 * the underlying list viewport completely fixed.
 */
@Stable
class ScrollChromeState(
    private val scope: CoroutineScope,
    private val flingSnapVelocityThresholdPx: Float
) {
    /**
     * Current vertical translation offset of the collapsible top chrome in pixels,
     * clamped to [-maxOffsetPx, 0f]. 0f = fully visible, -maxOffsetPx = fully hidden.
     */
    var offsetPx by mutableFloatStateOf(0f)
        private set

    /**
     * Measured collapsible height in pixels for the currently active screen's top chrome.
     */
    var maxOffsetPx by mutableFloatStateOf(0f)
        private set

    /**
     * Normalized collapse progress in [0f, 1f]:
     * 0f = fully visible, 1f = fully hidden.
     */
    val collapseFraction: Float
        get() = if (maxOffsetPx > 0.5f) {
            (-offsetPx / maxOffsetPx).coerceIn(0f, 1f)
        } else {
            0f
        }

    /**
     * When true, chrome remains expanded (e.g. empty states, typing search/reply).
     */
    var isLockedExpanded: Boolean = false
        set(value) {
            field = value
            if (value && offsetPx < 0f) {
                expand(animate = true)
            }
        }

    /**
     * Reports whether the active list is still within the top collapsible header distance,
     * so releasing a drag never snaps into a blank gap above the first item.
     */
    var isHeaderAreaExposedProvider: () -> Boolean = { false }

    private var snapJob: Job? = null

    fun updateMaxOffset(newMaxPx: Float) {
        val clamped = newMaxPx.coerceAtLeast(0f)
        if (abs(clamped - maxOffsetPx) < 0.5f) return
        val prevFraction = collapseFraction
        maxOffsetPx = clamped
        offsetPx = if (isLockedExpanded || clamped <= 0.5f) {
            0f
        } else {
            (-clamped * prevFraction).coerceIn(-clamped, 0f)
        }
    }

    fun expand(animate: Boolean = true) {
        snapJob?.cancel()
        if (!animate || abs(offsetPx) < 0.5f) {
            offsetPx = 0f
            return
        }
        snapJob = scope.launch {
            Animatable(offsetPx).animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) {
                offsetPx = value
            }
        }
    }

    fun collapse(animate: Boolean = true) {
        if (isLockedExpanded || maxOffsetPx <= 0.5f) return
        snapJob?.cancel()
        val target = -maxOffsetPx
        if (!animate || abs(offsetPx - target) < 0.5f) {
            offsetPx = target
            return
        }
        snapJob = scope.launch {
            Animatable(offsetPx).animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) {
                offsetPx = value
            }
        }
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // Immediately hand control back to the user's finger if a settle snap is running.
            if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                snapJob?.cancel()
            }
            // Never consume scroll before the list: list scrolling and bar translation stay
            // strictly parallel and 1:1 with the finger with zero stall or offset shift.
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (isLockedExpanded || maxOffsetPx <= 0.5f) {
                if (offsetPx != 0f) {
                    snapJob?.cancel()
                    offsetPx = 0f
                }
                return Offset.Zero
            }

            val dy = consumed.y
            if (abs(dy) > 0.01f) {
                snapJob?.cancel()
                offsetPx = (offsetPx + dy).coerceIn(-maxOffsetPx, 0f)
            } else if (available.y > 0.5f && offsetPx < 0f) {
                // List reached top boundary while user pulls down: finish revealing top chrome.
                snapJob?.cancel()
                offsetPx = (offsetPx + available.y).coerceIn(-maxOffsetPx, 0f)
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (maxOffsetPx <= 0.5f) return Velocity.Zero
            val fraction = collapseFraction
            if (fraction <= 0.005f) {
                offsetPx = 0f
                return Velocity.Zero
            }
            if (fraction >= 0.995f) {
                if (isLockedExpanded || isHeaderAreaExposedProvider()) {
                    expand(animate = true)
                } else {
                    offsetPx = -maxOffsetPx
                }
                return Velocity.Zero
            }

            val shouldExpand = when {
                isLockedExpanded -> true
                isHeaderAreaExposedProvider() -> true
                consumed.y > flingSnapVelocityThresholdPx -> true
                consumed.y < -flingSnapVelocityThresholdPx -> false
                else -> fraction < 0.5f
            }
            if (shouldExpand) {
                expand(animate = true)
            } else {
                collapse(animate = true)
            }
            return Velocity.Zero
        }
    }
}

@Composable
fun rememberScrollChromeState(): ScrollChromeState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val flingThresholdPx = with(density) { 400.dp.toPx() }
    return remember(scope, flingThresholdPx) {
        ScrollChromeState(
            scope = scope,
            flingSnapVelocityThresholdPx = flingThresholdPx
        )
    }
}

/**
 * Returns true when the list is scrolled less than [collapsibleHeightPx] from its top,
 * so collapsing the top bar completely would expose an empty gap above item 0.
 */
fun LazyListState.isHeaderAreaExposed(collapsibleHeightPx: Float): Boolean {
    if (collapsibleHeightPx <= 0.5f) return false
    val firstVisible = layoutInfo.visibleItemsInfo.firstOrNull() ?: return true
    return firstVisible.index == 0 && (collapsibleHeightPx + firstVisible.offset) > 1f
}

/**
 * Returns true when the grid is scrolled less than [collapsibleHeightPx] from its top.
 */
fun LazyGridState.isHeaderAreaExposed(collapsibleHeightPx: Float): Boolean {
    if (collapsibleHeightPx <= 0.5f) return false
    val firstVisible = layoutInfo.visibleItemsInfo.firstOrNull() ?: return true
    return firstVisible.index == 0 && (collapsibleHeightPx + firstVisible.offset.y) > 1f
}

/**
 * Applies smooth, 1:1 finger-tracked translation to a top overlay bar without altering layout.
 */
fun Modifier.scrollHideTopBar(
    chromeState: ScrollChromeState,
    collapsibleHeightPx: () -> Float
): Modifier = graphicsLayer {
    val maxPx = collapsibleHeightPx()
    translationY = if (maxPx > 0.5f) -maxPx * chromeState.collapseFraction else 0f
}

/**
 * Applies smooth, 1:1 finger-tracked downward slide to a bottom overlay bar without altering layout.
 */
fun Modifier.scrollHideBottomBar(
    chromeState: ScrollChromeState,
    barHeightPx: () -> Float
): Modifier = graphicsLayer {
    val heightPx = barHeightPx()
    translationY = if (heightPx > 0.5f) heightPx * chromeState.collapseFraction else 0f
}

/**
 * Applies smooth, 1:1 finger-tracked slide + scale + fade to a floating action button.
 */
fun Modifier.scrollHideFab(
    chromeState: ScrollChromeState,
    slideDistancePx: () -> Float
): Modifier = graphicsLayer {
    val fraction = chromeState.collapseFraction
    val scale = (1f - 0.18f * fraction).coerceIn(0.82f, 1f)
    scaleX = scale
    scaleY = scale
    alpha = (1f - fraction * 1.25f).coerceIn(0f, 1f)
    translationY = slideDistancePx() * fraction
}
