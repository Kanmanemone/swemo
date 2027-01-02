package com.keenel.swemo.feature.memo.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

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
    val currentAnchoredIndex by rememberUpdatedState(anchoredIndex)
    val currentContentPadding by rememberUpdatedState(contentPadding)
    val currentGap by rememberUpdatedState(gap)
    val currentImeInsets by rememberUpdatedState(imeInsets)
    val currentImeTargetInsets by rememberUpdatedState(imeTargetInsets)

    var viewportHeightPx by remember { mutableIntStateOf(0) }
    val maxImeCache = remember { IntArray(1) }
    val topCardHeightCache = remember { IntArray(1) }

    // 최초 IME 열림 1회만 앵커링 후 종료해, 이후 수동 스크롤·예측 뒤로가기 취소 시 재발동을 막는다.
    LaunchedEffect(anchoredItemKey, density) {
        if (anchoredItemKey == null) return@LaunchedEffect
        snapshotFlow { currentImeTargetInsets.getBottom(density) }
            .first { it > 0 }
        val targetIndex = currentAnchoredIndex ?: return@LaunchedEffect
        state.animateScrollToItem(targetIndex, 0)
    }

    // 참조 고정 PaddingValues: calculate*Padding()이 Measure 단계에서 호출될 때만 스냅샷을 읽어
    // IME 애니메이션 전 프레임 동안 LazyColumn 리컴포지션 0회를 유지한다.
    val deferredPadding = remember(density, state) {
        object : PaddingValues {
            private fun resolveImeMetrics(): Triple<Int, Int, Float> {
                val minBottomPx = with(density) { currentContentPadding.calculateBottomPadding().roundToPx() }
                val imePx = currentImeInsets.getBottom(density)
                val targetImePx = currentImeTargetInsets.getBottom(density)
                if (targetImePx > 0) maxImeCache[0] = targetImePx
                val maxImePx = maxOf(maxImeCache[0], imePx)
                val denom = (maxImePx - minBottomPx).coerceAtLeast(1)
                val progress = ((imePx - minBottomPx).toFloat() / denom).coerceIn(0f, 1f)
                return Triple(imePx, maxImePx, progress)
            }

            override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
                currentContentPadding.calculateLeftPadding(layoutDirection)

            override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
                currentContentPadding.calculateRightPadding(layoutDirection)

            override fun calculateTopPadding(): Dp {
                val minTopPx = with(density) { currentContentPadding.calculateTopPadding().roundToPx() }
                val (_, maxImePx, progress) = resolveImeMetrics()
                val gapPx = with(density) { currentGap.roundToPx().coerceAtLeast(0) }

                Snapshot.withoutReadObservation {
                    val layout = state.layoutInfo
                    val topIndex = layout.totalItemsCount - 1
                    if (topIndex >= 0) {
                        layout.visibleItemsInfo.lastOrNull { it.index == topIndex }?.let {
                            topCardHeightCache[0] = it.size
                        }
                    }
                }

                val openTopPx = maxOf(minTopPx, viewportHeightPx - (maxImePx + gapPx) - topCardHeightCache[0])
                val topPx = minTopPx + ((openTopPx - minTopPx) * progress).roundToInt()
                return with(density) { topPx.toDp() }
            }

            override fun calculateBottomPadding(): Dp {
                val minBottomPx = with(density) { currentContentPadding.calculateBottomPadding().roundToPx() }
                val (imePx, _, progress) = resolveImeMetrics()
                val gapPx = with(density) { currentGap.roundToPx().coerceAtLeast(0) }
                val bottomPx = maxOf(minBottomPx, imePx) + (gapPx * progress).roundToInt()
                return with(density) { bottomPx.toDp() }
            }
        }
    }

    LazyColumn(
        modifier = modifier.onSizeChanged { viewportHeightPx = it.height },
        state = state,
        reverseLayout = true,
        contentPadding = deferredPadding,
        content = content,
    )
}

@Suppress("unused")
private fun syncScrollWithImeFrameByFrame(): Nothing =
    TODO(
        "현재는 LaunchedEffect(.first) + animateScrollToItem(targetIndex, 0)을 사용 중. " +
            "0프레임 + IME 곡선 1:1 동기화가 필요하면 격리된 초경량 Composable의 DisposableEffect(imePx) + " +
            "1회성 isAnchoring 래치 + requestScrollToItem(targetIndex, lerp(startOffset, 0, progress))로 교체할지 결정 필요 " +
            "(트레이드오프: 열림 250ms 동안 itemAnimator.reset() 발생)"
    )

@Suppress("unused")
private fun resolveTopCardHeightStrategy(): Nothing =
    TODO(
        "현재 topCardHeight는 layoutInfo.visibleItemsInfo에서 lastIndex의 item.size를 자동 캐싱 중. " +
            "외부(MemoFeed)에서 람다(() -> Int)로 직접 주입받을지, 지금처럼 내부 자동 추적을 유지할지 결정 필요"
    )
