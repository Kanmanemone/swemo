package com.keenel.swemo.feature.memo.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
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
    val contentBottomPadding = contentPadding.calculateBottomPadding()
    val imeBottom = with(density) { imeInsets.getBottom(density).toDp() }
    val bottomPadding = (imeBottom - contentBottomPadding).coerceAtLeast(0.dp) + if (imeBottom > 0.dp) gap else 0.dp
    val targetImeBottom = imeTargetInsets.getBottom(density)

    LaunchedEffect(anchoredItemKey, targetImeBottom) {
        if (anchoredIndex != null && targetImeBottom > 0) {
            val offset = (targetImeBottom - with(density) { contentBottomPadding.roundToPx() }).coerceAtLeast(0)
            state.animateScrollToItem(anchoredIndex + 1, -offset)
        }
    }

    LazyColumn(
        modifier = modifier,
        state = state,
        reverseLayout = true,
        contentPadding = contentPadding,
    ) {
        item(key = BottomPaddingKey, contentType = BottomPaddingKey) {
            Spacer(Modifier.height(bottomPadding))
        }
        content()
    }
}
