package com.keenel.swemo.feature.memo.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import com.keenel.swemo.designsystem.theme.SwemoTheme
import com.keenel.swemo.model.Memo
import com.keenel.swemo.ui.DevicePreviews
import com.keenel.swemo.ui.MemoPreviewParameterProvider
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemoFeed(
    memos: List<Memo>,
    modifier: Modifier = Modifier,
    editingMemoId: Long? = null,
    onMemoClick: (Memo) -> Unit = {},
    onMemoChange: (Memo) -> Unit = {},
    onStopEditing: () -> Unit = {},
    onMemoMoveCategoryClick: (Memo) -> Unit = {},
    onMemoDeleteClick: (Long) -> Unit = {},
    onMemoPositionsChange: (List<Long>) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    imeInsets: WindowInsets = WindowInsets.ime,
    imeTargetInsets: WindowInsets = WindowInsets.imeAnimationTarget,
) {
    val focusManager = LocalFocusManager.current
    val dragState = remember { ReorderableState() }
    val isEditingAny = editingMemoId != null
    val finishEditing = {
        focusManager.clearFocus()
        onStopEditing()
    }

    // IME가 떠 있을 땐 안드로이드가 뒤로가기를 먼저 소비해 IME만 내린다. IME가 닫혀 있을 때만 여기로 들어와 편집을 종료한다
    BackHandler(enabled = isEditingAny, onBack = finishEditing)

    // 드래그 중에는 화면 순서를 여기서 바꾸고, 손을 뗄 때만 저장한다
    var itemsInListOrder by remember(memos) { mutableStateOf(memos.asReversed()) }
    val movePersistedMemo: (Any, Any) -> Unit = { from, to ->
        if ((to as? Long)?.isPersistedMemoId == true) {
            itemsInListOrder = itemsInListOrder.moved(from, to, Memo::id)
        }
    }
    DisposableEffect(memos) {
        // 맨 아래에 있었다면 key 기준 위치 유지 대신 맨 아래를 보여줘 새 메모가 보이게 한다. 스크롤해 둔 상태면 그대로 둔다
        if (editingMemoId?.isNewMemoId != true && listState.isAtBottom()) listState.requestScrollToItem(0)
        onDispose {}
    }

    val editingIndex = itemsInListOrder.indexOfFirst { it.id == editingMemoId }.takeIf { it >= 0 }
    val editingMemo = editingIndex?.let(itemsInListOrder::get)
    val editorState = remember(editingMemo?.id) { editingMemo?.let(::MemoEditorState) }
    val currentEditingMemo by rememberUpdatedState(editingMemo)
    val currentOnMemoChange by rememberUpdatedState(onMemoChange)

    LaunchedEffect(editorState) {
        editorState ?: return@LaunchedEffect
        editorState.focusRequester.requestFocus()
        snapshotFlow { editorState.textFieldState.text.toString() }
            .drop(1) // 초기값은 이미 DB에 있거나 빈 새 메모이므로 저장하지 않는다
            .distinctUntilChanged()
            .collect { text ->
                val target = currentEditingMemo ?: return@collect
                val contents = if (target.isNewMemo && editorState.textFieldState.isBulletedListBlank()) {
                    emptyList()
                } else {
                    text.toMemoContents()
                }
                currentOnMemoChange(target.copy(contents = contents))
            }
    }

    ImeAnchoredLazyColumn(
        anchoredItemKey = editingMemo?.id,
        anchoredIndex = editingIndex,
        modifier = modifier.pointerInput(isEditingAny) {
            if (isEditingAny) {
                detectTapGestures { finishEditing() }
            }
        },
        state = listState,
        contentPadding = contentPadding,
        gap = 24.dp,
        imeInsets = imeInsets,
        imeTargetInsets = imeTargetInsets,
    ) {
        items(
            items = itemsInListOrder,
            key = Memo::id
        ) { memo ->
            MemoFeedItem(
                memo = memo,
                editorState = editorState?.takeIf { it.memoId == memo.id },
                dragState = dragState,
                listState = listState,
                onMemoClick = { onMemoClick(memo) },
                onMovePersistedMemo = movePersistedMemo,
                onDragEnd = {
                    onMemoPositionsChange(
                        itemsInListOrder.asReversed().map(Memo::id).filter(Long::isPersistedMemoId)
                    )
                },
                onFinishEditing = finishEditing,
                onMemoMoveCategoryClick = { onMemoMoveCategoryClick(memo) },
                onMemoDeleteClick = { onMemoDeleteClick(memo.id) },
            )
        }
    }
}

@Composable
private fun LazyItemScope.MemoFeedItem(
    memo: Memo,
    editorState: MemoEditorState?,
    dragState: ReorderableState,
    listState: LazyListState,
    onMemoClick: () -> Unit,
    onMovePersistedMemo: (Any, Any) -> Unit,
    onDragEnd: () -> Unit,
    onFinishEditing: () -> Unit,
    onMemoMoveCategoryClick: () -> Unit,
    onMemoDeleteClick: () -> Unit,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }
    val isEditing = editorState != null

    Box(
        // 간격을 항목에 포함해야 자리 이동 애니메이션이 카드와 함께 움직인다
        modifier = Modifier
            .then(
                if (memo.isNewMemo) {
                    // 빈 슬롯의 등장·퇴장 fade만 애니메이션한다. placementSpec을 켜 두면 IME 여백 변화 때 새 메모만 스프링으로 뒤처진다
                    if (memo.contents.isEmpty()) Modifier.animateItem(placementSpec = null)
                    else Modifier
                } else {
                    Modifier.draggedItem(this, dragState, memo.id, listState)
                }
            )
            .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
    ) {
        MemoCard(
            memo = memo,
            editorState = editorState,
            isMenuExpanded = isMenuExpanded,
            onMenuExpandedChange = { isMenuExpanded = it },
            onMoveCategoryClick = onMemoMoveCategoryClick,
            onDeleteClick = onMemoDeleteClick,
        )

        // 편집 중이 아닐 때만 투명 덮개가 탭·길게 누르기·드래그를 받는다. 편집 중엔 TextField가 직접 터치를 받는다
        if (!isEditing) {
            val overlayModifier = if (memo.isNewMemo) {
                Modifier.clickable(onClick = onMemoClick)
            } else {
                Modifier.reorderableClickable(
                    key = memo.id,
                    dragState = dragState,
                    listState = listState,
                    onMove = onMovePersistedMemo,
                    onDragEnd = onDragEnd,
                    onLongPress = {
                        // 입력란에 포커스가 남아 있으면 메뉴가 닫힐 때 키보드가 다시 뜬다
                        onFinishEditing()
                        isMenuExpanded = true
                    },
                    onDragAway = { isMenuExpanded = false },
                    onClick = onMemoClick,
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(MemoCardShape)
                    .then(overlayModifier),
            )
        }
    }
}

private val Long.isNewMemoId: Boolean get() = this < 0L
private val Long.isPersistedMemoId: Boolean get() = this > 0L
private val Memo.isNewMemo: Boolean get() = id.isNewMemoId

private fun LazyListState.isAtBottom(): Boolean =
    firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0

@DevicePreviews
@Composable
fun MemoFeedPreview(
    @PreviewParameter(MemoPreviewParameterProvider::class)
    memos: List<Memo>,
) {
    SwemoTheme {
        MemoFeed(
            memos = memos,
        )
    }
}
