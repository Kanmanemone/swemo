package com.example.memo.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import com.example.designsystem.theme.SwemoTheme
import com.example.model.Memo
import com.example.ui.DevicePreviews
import com.example.ui.MemoPreviewParameterProvider
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemoFeed(
    memos: List<Memo>,
    editingMemoId: Long? = null,
    modifier: Modifier = Modifier,
    onMemoClick: (Memo) -> Unit = {},
    onMemoChange: (Memo) -> Unit = {},
    onStopEditing: () -> Unit = {},
    onMemoMoveCategoryClick: (Memo) -> Unit = {},
    onMemoDeleteClick: (Long) -> Unit = {},
    onMemoPositionsChange: (List<Long>) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
) {
    val focusManager = LocalFocusManager.current
    val dragState = remember { ReorderableState() }
    val editingMemo = memos.firstOrNull { it.id == editingMemoId }
    val editorState = remember(editingMemoId, editingMemo?.id) { editingMemo?.let(::MemoEditorState) }
    val currentEditingMemo by rememberUpdatedState(editingMemo)
    val currentOnMemoChange by rememberUpdatedState(onMemoChange)

    LaunchedEffect(editorState) {
        editorState ?: return@LaunchedEffect
        editorState.focusRequester.requestFocus()
        snapshotFlow { editorState.textFieldState.text.toString() }
            .drop(1) // 초기값은 이미 DB에 있는 내용이라 저장하지 않는다
            .distinctUntilChanged()
            .collect { text ->
                currentEditingMemo?.let { currentOnMemoChange(it.copy(contents = text.toMemoContents())) }
            }
    }

    // 드래그 중에는 화면 순서를 여기서 바꾸고, 손을 뗄 때만 저장한다
    var lastMemoCount by remember { mutableStateOf(0) }
    var itemsInListOrder by remember(memos) {
        // 최초 로드이거나 맨 아래에 있을 때 새 메모가 추가된 경우에만 맨 아래로 맞춘다 (편집 자동 저장 시에는 스크롤 간섭 없음)
        val grew = memos.size > lastMemoCount
        val shouldScrollToBottom = (lastMemoCount == 0 && memos.isNotEmpty()) || (grew && !listState.canScrollForward)
        lastMemoCount = memos.size
        if (shouldScrollToBottom) listState.requestScrollToItem(memos.lastIndex)
        mutableStateOf(memos)
    }

    ItemAnchoredLazyColumn(
        anchoredItemKey = editingMemoId,
        anchorBottom = WindowInsets.imeAnimationTarget.asPaddingValues().calculateBottomPadding(),
        modifier = modifier,
        state = listState,
        verticalArrangement = Arrangement.Bottom,
        contentPadding = contentPadding,
    ) {
        items(
            items = itemsInListOrder,
            key = Memo::id
        ) { memo ->
            var isMenuExpanded by remember { mutableStateOf(false) }
            val memoEditorState = editorState?.takeIf { it.memoId == memo.id }
            val isEditing = memoEditorState != null

            Box(
                // 간격을 항목에 포함해야 자리 이동 애니메이션이 카드와 함께 움직인다
                modifier = Modifier
                    .draggedItem(this, dragState, memo.id, listState)
                    .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
            ) {
                MemoCard(
                    memo = memo,
                    editorState = memoEditorState,
                    isMenuExpanded = isMenuExpanded,
                    onMenuExpandedChange = { isMenuExpanded = it },
                    onMoveCategoryClick = { onMemoMoveCategoryClick(memo) },
                    onDeleteClick = { onMemoDeleteClick(memo.id) },
                )

                // 편집 중이 아닐 때만 투명 덮개가 탭·길게 누르기·드래그를 받는다. 편집 중엔 TextField가 직접 터치를 받는다
                if (!isEditing) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(MemoCardShape)
                            .reorderableClickable(
                                key = memo.id,
                                dragState = dragState,
                                listState = listState,
                                onMove = { from, to -> itemsInListOrder = itemsInListOrder.moved(from, to, Memo::id) },
                                onDragEnd = { onMemoPositionsChange(itemsInListOrder.map(Memo::id)) },
                                onLongPress = {
                                    focusManager.clearFocus() // 입력란에 포커스가 남아 있으면 메뉴가 닫힐 때 키보드가 다시 뜬다
                                    onStopEditing()
                                    isMenuExpanded = true
                                },
                                onDragAway = { isMenuExpanded = false },
                                onClick = { onMemoClick(memo) },
                            ),
                    )
                }
            }
        }
    }
}

@DevicePreviews
@Composable
fun MemoFeedPreview(
    @PreviewParameter(MemoPreviewParameterProvider::class)
    memos: List<Memo>,
) {
    SwemoTheme {
        MemoFeed(
            memos = memos
        )
    }
}
