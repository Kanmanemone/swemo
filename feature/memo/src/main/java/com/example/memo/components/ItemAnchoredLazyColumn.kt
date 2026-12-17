package com.example.memo.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val HeaderPaddingKey = "HeaderPadding"
private const val FooterPaddingKey = "FooterPadding"
private object PaddingItem

private val AnchorScrollSpec = spring<Float>(stiffness = Spring.StiffnessMediumLow)

private sealed interface AnchorPhase {
    data object Base : AnchorPhase
    data class Anchored(val bottomPx: Int) : AnchorPhase
}

/** 스크롤 가능한 범위에서 [anchoredItemKey] 항목 하단을 바닥에서 [anchorBottom] + [anchorOffset]만큼 위에 맞춘다. */
@Composable
internal fun ItemAnchoredLazyColumn(
    anchoredItemKey: Any?,
    anchorBottom: Dp = 0.dp,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    anchorOffset: Dp = 0.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val baseHeader = contentPadding.calculateTopPadding()
    val baseFooter = contentPadding.calculateBottomPadding()
    val baseHeaderPx = with(density) { baseHeader.toPx() }
    val headerPadding = remember { Animatable(baseHeaderPx) }
    val footerPadding = remember { Animatable(0f) }

    val anchorPhase = when (val bottomPx = with(density) { anchorBottom.roundToPx() }) {
        0 -> AnchorPhase.Base
        else -> AnchorPhase.Anchored(bottomPx)
    }

    LaunchedEffect(state, anchoredItemKey, anchorPhase) {
        when (anchorPhase) {
            AnchorPhase.Base -> alignToBase(
                state = state,
                headerPadding = headerPadding,
                footerPadding = footerPadding,
                baseHeaderPx = baseHeaderPx,
            )
            is AnchorPhase.Anchored -> alignToAnchor(
                state = state,
                headerPadding = headerPadding,
                footerPadding = footerPadding,
                anchoredItemKey = anchoredItemKey,
                anchorBottomPx = anchorPhase.bottomPx,
                anchorOffsetPx = with(density) { anchorOffset.roundToPx() },
                baseHeaderPx = baseHeaderPx,
            )
        }
    }

    val layoutDirection = LocalLayoutDirection.current

    LazyColumn(
        modifier = modifier,
        state = state,
        contentPadding = PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection),
            end = contentPadding.calculateEndPadding(layoutDirection),
        ),
        verticalArrangement = verticalArrangement,
    ) {
        item(key = HeaderPaddingKey, contentType = PaddingItem) {
            Spacer(modifier = Modifier.height(maxOf(baseHeader, with(density) { headerPadding.value.roundToInt().toDp() })))
        }
        content()
        item(key = FooterPaddingKey, contentType = PaddingItem) {
            Spacer(modifier = Modifier.height(maxOf(baseFooter, with(density) { footerPadding.value.roundToInt().toDp() })))
        }
    }
}

private suspend fun animateAlignment(
    state: LazyListState,
    headerPadding: Animatable<Float, AnimationVector1D>,
    footerPadding: Animatable<Float, AnimationVector1D>,
    targetHeader: Float,
    targetFooter: Float,
    scrollDelta: Float = 0f,
) = coroutineScope {
    if (headerPadding.value != targetHeader) {
        launch { headerPadding.animateTo(targetHeader, AnchorScrollSpec) }
    }
    if (footerPadding.value != targetFooter) {
        launch { footerPadding.animateTo(targetFooter, AnchorScrollSpec) }
    }
    if (scrollDelta != 0f) {
        launch { state.animateScrollBy(scrollDelta, AnchorScrollSpec) }
    }
}

// 나중에 구현할 두 함수.
// 정렬 전략의 순서: 패딩 선확보 → 목표치 계산 → animateAlignment 호출
private suspend fun alignToBase(
    state: LazyListState,
    headerPadding: Animatable<Float, AnimationVector1D>,
    footerPadding: Animatable<Float, AnimationVector1D>,
    baseHeaderPx: Float,
) = animateAlignment(
    state = state,
    headerPadding = headerPadding,
    footerPadding = footerPadding,
    targetHeader = baseHeaderPx,
    targetFooter = 0f,
)

private suspend fun alignToAnchor(
    state: LazyListState,
    headerPadding: Animatable<Float, AnimationVector1D>,
    footerPadding: Animatable<Float, AnimationVector1D>,
    anchoredItemKey: Any?,
    anchorBottomPx: Int,
    anchorOffsetPx: Int,
    baseHeaderPx: Float,
) {
    // 1. 패딩 선확보 (필요 시 headerPadding/footerPadding snapTo)
    // 2. 목표치 계산 후 동시 애니메이션 실행
    val layout = state.layoutInfo
    val item = layout.visibleItemsInfo.firstOrNull { it.key == anchoredItemKey } ?: return
    val delta = (item.offset + item.size - (layout.viewportEndOffset - anchorBottomPx) + anchorOffsetPx).toFloat()

    animateAlignment(
        state = state,
        headerPadding = headerPadding,
        footerPadding = footerPadding,
        targetHeader = baseHeaderPx,
        targetFooter = 0f,
        scrollDelta = delta,
    )
}
