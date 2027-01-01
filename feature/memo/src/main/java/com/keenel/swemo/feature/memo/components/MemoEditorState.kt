package com.keenel.swemo.feature.memo.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.focus.FocusRequester
import com.keenel.swemo.model.Memo

/** LazyColumn에서 카드가 사라져도 유지되어야 하는 단일 메모 편집 세션. */
internal class MemoEditorState(memo: Memo) {
    val memoId: Long = memo.id
    val textFieldState: TextFieldState = bulletedListTextFieldState(memo.contents.toBulletedListText())
    val focusRequester: FocusRequester = FocusRequester()
}
