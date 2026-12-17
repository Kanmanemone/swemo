package com.example.memo.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 스크롤 가능한 범위에서 [anchoredItemKey] 항목 하단을 [anchorInsets] 상단보다 [anchorOffset]만큼 위에 맞춘다. */
@Composable
internal fun ItemAnchoredLazyColumn(
    anchoredItemKey: Any?,
    anchorInsets: WindowInsets,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    anchorOffset: Dp = 0.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val anchorBottomPx = anchorInsets.getBottom(density)

    if (anchorBottomPx > 0) {
        LaunchedEffect(state, anchoredItemKey) {
            val layout = state.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.key == anchoredItemKey }
                ?: return@LaunchedEffect
            val anchorY = layout.viewportEndOffset - anchorBottomPx
            val itemBottomY = item.offset + item.size
            val scrollDelta = itemBottomY - anchorY + with(density) { anchorOffset.roundToPx() }
            state.animateScrollBy(scrollDelta.toFloat(), spring(stiffness = Spring.StiffnessMediumLow))
        }
    }

    LazyColumn(
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
        content = content,
    )
}
