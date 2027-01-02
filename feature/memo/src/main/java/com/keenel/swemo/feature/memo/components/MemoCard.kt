package com.keenel.swemo.feature.memo.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.keenel.swemo.designsystem.theme.SwemoTheme
import com.keenel.swemo.feature.memo.R
import com.keenel.swemo.model.Memo
import com.keenel.swemo.model.MemoContent
import com.keenel.swemo.ui.DevicePreviews

/**
 * 메모 내용과 메뉴를 그린다. [editorState]가 있으면 직접 텍스트 입력을 받고,
 * 평소에는 disabled TextField가 터치를 소비하므로 호출부가 카드 위에 덮은 레이어로 탭·길게 누르기를 받는다.
 */
/** 카드 모양. 카드 위에 덮는 터치 레이어도 같은 모양으로 잘라야 하므로 한 곳에서 정한다 */
internal val MemoCardShape: Shape
    @Composable get() = CardDefaults.shape

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemoCard(
    memo: Memo,
    modifier: Modifier = Modifier,
    editorState: MemoEditorState? = null,
    isMenuExpanded: Boolean = false,
    onMenuExpandedChange: (Boolean) -> Unit = {},
    onMoveCategoryClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
) {
    val state = editorState?.textFieldState
        ?: remember(memo.contents) { bulletedListTextFieldState(memo.contents.toBulletedListText()) }
    val isEditing = editorState != null
    val isNewMemo = memo.id < 0L

    Box(modifier = modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MemoCardShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = if (isEditing) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        ) {
            BulletedListTextField(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(editorState?.let { Modifier.focusRequester(it.focusRequester) } ?: Modifier),
                enabled = isEditing, // 편집 중이 아니면 막기. 글자색은 textStyle로 직접 주므로 흐려지지 않는다
                textStyle = bulletedListTextStyle(),
                // 새 메모는 탭 즉시 키보드를 열고, 기존 메모는 커서만 놓되 카드 간 이동 시 열린 키보드는 유지한다.
                keyboardOptions = if (isEditing && !isNewMemo) {
                    KeyboardOptions(showKeyboardOnFocus = WindowInsets.isImeVisible)
                } else {
                    KeyboardOptions.Default
                },
                decorator = { field ->
                    Box(Modifier.padding(16.dp), propagateMinConstraints = true) { field() }
                },
                placeholder = if (isNewMemo) {
                    {
                        Text(
                            text = stringResource(R.string.memo_new_placeholder),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    null
                },
            )
        }

        // 메뉴 앵커: 카드 오른쪽 끝에 붙은 폭 0, 카드 높이의 영역. 메뉴가 카드 오른쪽 아래에 뜬다
        Box(
            modifier = Modifier
                .matchParentSize()
                .wrapContentWidth(Alignment.End)
                .width(0.dp),
        ) {
            DropdownMenu(
                expanded = isMenuExpanded,
                onDismissRequest = { onMenuExpandedChange(false) },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.memo_move_category)) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onMoveCategoryClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.memo_delete_memo)) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onDeleteClick()
                    },
                )
            }
        }
    }
}

@DevicePreviews
@Composable
fun MemoCardPreview() {
    SwemoTheme {
        MemoCard(
            memo = Memo(
                categoryId = 0L,
                id = 0L,
                contents = listOf(
                    MemoContent(id = 1L, label = "label 1", text = "Fake memo 7"),
                    MemoContent(id = 2L, label = "label 2", text = "Fake memo 7"),
                    MemoContent(id = 3L, label = "label 3", text = "Fake memo 7"),
                )
            )
        )
    }
}
