package com.keenel.swemo.feature.memo.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal const val BottomPaddingKey = "BottomPadding"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImeAnchoredLazyColumn(
    anchoredItemKey: Any?,
    anchoredIndex: Int?,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    gap: Dp = 0.dp,
    imeInsets: WindowInsets = WindowInsets.ime,
    imeTargetInsets: WindowInsets = WindowInsets.imeAnimationTarget,
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val horizontalPadding = remember(contentPadding, layoutDirection) {
        PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection),
            end = contentPadding.calculateEndPadding(layoutDirection),
        )
    }

    val minBottomPaddingHeight = with(density) { contentPadding.calculateBottomPadding().roundToPx().coerceAtLeast(0) }
    val gapHeight = with(density) { gap.roundToPx().coerceAtLeast(0) }
    val currentImeHeight by remember(imeInsets, density) { derivedStateOf { imeInsets.getBottom(density) } }
    val targetImeHeight = imeTargetInsets.getBottom(density)

    val paddingScaler = remember(state, density) { ImePaddingScaler() }
    val bottomPaddingHeight by remember(targetImeHeight, imeInsets, minBottomPaddingHeight, gapHeight, density) {
        derivedStateOf {
            paddingScaler.scale(
                currentImeHeight = currentImeHeight,
                targetImeHeight = targetImeHeight,
                minPaddingHeight = minBottomPaddingHeight,
                extraPaddingHeight = gapHeight,
            )
        }
    }

    LazyColumn(
        modifier = modifier,
        state = state,
        reverseLayout = true,
        contentPadding = horizontalPadding,
    ) {
        item(key = BottomPaddingKey, contentType = BottomPaddingKey) {
            Spacer(Modifier.measuredHeight { bottomPaddingHeight })
        }
        content()
    }
}

/**
 * 키보드 높이가 0 ~ maxImeHeight일 때,
 * 각 지점에 연속적으로 1:1 대응하는
 * 여백의 높이(`minPaddingHeight` ~ `maxPaddingHeight`)를 계산한다
 */
private class ImePaddingScaler {
    private var lastMaxImeHeight = 0

    fun scale(
        currentImeHeight: Int,
        targetImeHeight: Int,
        minPaddingHeight: Int = 0,
        maxPaddingHeight: Int? = null,
        extraPaddingHeight: Int = 0,
    ): Int {
        if (targetImeHeight > 0) lastMaxImeHeight = targetImeHeight
        if (currentImeHeight <= 0) return minPaddingHeight

        val maxImeHeight = maxOf(lastMaxImeHeight, currentImeHeight)
        val resolvedMaxPaddingHeight = maxOf(minPaddingHeight, maxPaddingHeight ?: maxImeHeight) + extraPaddingHeight
        val paddingHeightRange = resolvedMaxPaddingHeight - minPaddingHeight
        val heightScaleRatio = paddingHeightRange.toFloat() / maxImeHeight

        return minPaddingHeight + (currentImeHeight * heightScaleRatio).roundToInt()
    }
}

/**
 * 컴포지션 대신 레이아웃 측정 단계에서 높이를 읽어,
 * IME 애니메이션 콜백과 같은 프레임(0프레임 지연)에 높이를 반영한다.
 */
private fun Modifier.measuredHeight(heightPx: () -> Int): Modifier = layout { measurable, constraints ->
    val height = heightPx().coerceIn(constraints.minHeight, constraints.maxHeight)
    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}
