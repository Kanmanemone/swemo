package com.keenel.swemo.feature.memo.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.keenel.swemo.data.FakeMemoRepositoryImpl
import com.keenel.swemo.data.MemoRepository
import com.keenel.swemo.designsystem.theme.SwemoTheme
import com.keenel.swemo.feature.memo.DraftSaver
import com.keenel.swemo.feature.memo.R
import com.keenel.swemo.model.Memo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class MemoFeedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val newMemo get() = compose.activity.getString(R.string.memo_new_placeholder)

    @Test fun typingAddsNextDraftAndClearingRemovesItWithoutDuplicatingSavedRows() {
        val listState = LazyListState()
        val older = (1L..3L).map { Memo(1, it, "Memo $it".toMemoContents()) }
        var savedCount = older.size
        setFeedContent(older, listState) { savedCount = it.size }

        compose.onNodeWithText(newMemo, useUnmergedTree = true).performTouchInput { click() }
        compose.onNode(isFocused()).assertIsFocused()

        // 첫 입력 시 저장 + 아래에 다음 빈 "새 메모" 카드가 나타난다.
        compose.onNode(isFocused()).performTextInput("새 항목")
        compose.waitUntil(3_000) { savedCount == older.size + 1 }
        compose.onNodeWithText(newMemo, useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithText("새 항목", substring = true, useUnmergedTree = true).assertCountEquals(1)

        // 내용을 모두 지우면 DB 행이 삭제되고 다음 빈 카드도 사라진다.
        compose.onNode(isFocused()).performTextClearance()
        compose.waitUntil(3_000) { savedCount == older.size }
        compose.waitForIdle()
        assertEquals(older.size, savedCount)
        compose.onAllNodesWithText(newMemo, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun tappingExistingMemoClearsNewMemoFocusAndCommitsDraft() {
        val listState = LazyListState()
        val older = (1L..3L).map { Memo(1, it, "Memo $it".toMemoContents()) }
        var editingMemoId: Long? = null
        setFeedContent(older, listState, onEditingChange = { editingMemoId = it })

        compose.onNodeWithText(newMemo, useUnmergedTree = true).performTouchInput { click() }
        compose.onNode(isFocused()).performTextInput("작성 중")
        compose.waitForIdle()

        // 기존 메모를 탭하면 새 메모는 확정되고 기존 메모가 편집 상태가 된다.
        compose.onNodeWithText("Memo 3", substring = true, useUnmergedTree = true).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(3L, editingMemoId)
        compose.onAllNodesWithText("작성 중", substring = true, useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithText(newMemo, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun newMemoMovesInLockstepWithPersistedMemosOnImeCloseAndScroll() {
        val listState = LazyListState()
        val older = (1L..15L).map { Memo(1, it, "Memo $it".toMemoContents()) }
        var imeHeight by mutableStateOf(0.dp)
        var targetImeHeight by mutableStateOf(0.dp)
        setFeedContent(
            older = older,
            listState = listState,
            contentPadding = PaddingValues(top = 64.dp, bottom = 48.dp),
            imeInsets = { WindowInsets(bottom = imeHeight) },
            imeTargetInsets = { WindowInsets(bottom = targetImeHeight) },
            repository = FakeMemoRepositoryImpl(),
        )

        fun gapBetweenMemo15And(newMemoText: String): Float? {
            val m15Node = runCatching {
                compose.onNodeWithText("Memo 15", substring = true, useUnmergedTree = true).fetchSemanticsNode()
            }.getOrNull() ?: return null
            val targetNode = runCatching {
                compose.onNodeWithText(newMemoText, substring = true, useUnmergedTree = true).fetchSemanticsNode()
            }.getOrNull() ?: return null
            if (m15Node.boundsInRoot.isEmpty || targetNode.boundsInRoot.isEmpty) return null
            return targetNode.positionInRoot.y - m15Node.positionInRoot.y
        }

        compose.waitForIdle()
        val baseEmptyGap = requireNotNull(gapBetweenMemo15And(newMemo))

        // 1. 빈 '새 메모' 편집 중 IME가 닫히고 바로 스크롤해도 기존 메모와 간격이 틀어지지 않는다.
        compose.onNodeWithText(newMemo, useUnmergedTree = true).performTouchInput { click() }
        targetImeHeight = 240.dp
        imeHeight = 240.dp
        compose.waitForIdle()

        val drifts = mutableListOf<String>()
        // 카드와 Memo 15 사이 간격이 기준에서 2px 넘게 어긋나면 기록한다
        fun recordDrift(text: String, base: Float, tag: String) {
            val gap = gapBetweenMemo15And(text) ?: return
            val drift = gap - base
            if (abs(drift) > 2f) drifts.add("$tag drift=$drift")
        }
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            targetImeHeight = 0.dp
            for (h in listOf(180.dp, 120.dp, 60.dp, 0.dp)) {
                imeHeight = h
                clock.advanceTimeByFrame()
                compose.waitForIdle()
                recordDrift(newMemo, baseEmptyGap, "empty-imeClose h=$h")
            }

            repeat(8) { step ->
                compose.runOnUiThread { listState.dispatchRawDelta(-30f) }
                clock.advanceTimeByFrame()
                compose.waitForIdle()
                recordDrift(newMemo, baseEmptyGap, "empty-scrollDown s=$step")
            }
            repeat(8) { step ->
                compose.runOnUiThread { listState.dispatchRawDelta(30f) }
                clock.advanceTimeByFrame()
                compose.waitForIdle()
                recordDrift(newMemo, baseEmptyGap, "empty-scrollUp s=$step")
            }
        } finally {
            clock.autoAdvance = true
        }

        // 2. 내용을 입력해 아래 빈 슬롯(-2L)이 생긴 상태에서도 IME 닫힘·스크롤 시 두 카드 모두 기존 메모와 함께 움직인다.
        targetImeHeight = 240.dp
        imeHeight = 240.dp
        compose.onNode(isFocused()).performTextInput("테스트메모")
        compose.waitForIdle()
        val baseTypedGap = requireNotNull(gapBetweenMemo15And("테스트메모"))
        val baseNextSlotGap = requireNotNull(gapBetweenMemo15And(newMemo))

        clock.autoAdvance = false
        try {
            targetImeHeight = 0.dp
            for (h in listOf(180.dp, 120.dp, 60.dp, 0.dp)) {
                imeHeight = h
                clock.advanceTimeByFrame()
                compose.waitForIdle()
                recordDrift("테스트메모", baseTypedGap, "typed-imeClose h=$h")
                recordDrift(newMemo, baseNextSlotGap, "nextSlot-imeClose h=$h")
            }

            repeat(8) { step ->
                compose.runOnUiThread { listState.dispatchRawDelta(-30f) }
                clock.advanceTimeByFrame()
                compose.waitForIdle()
                recordDrift("테스트메모", baseTypedGap, "typed-scrollDown s=$step")
                recordDrift(newMemo, baseNextSlotGap, "nextSlot-scrollDown s=$step")
            }
            repeat(8) { step ->
                compose.runOnUiThread { listState.dispatchRawDelta(30f) }
                clock.advanceTimeByFrame()
                compose.waitForIdle()
                recordDrift("테스트메모", baseTypedGap, "typed-scrollUp s=$step")
                recordDrift(newMemo, baseNextSlotGap, "nextSlot-scrollUp s=$step")
            }
        } finally {
            clock.autoAdvance = true
        }

        assertTrue("Expected zero relative drift, got: ${drifts.take(10)}", drifts.isEmpty())
    }

    @OptIn(ExperimentalLayoutApi::class)
    private fun setFeedContent(
        older: List<Memo>,
        listState: LazyListState,
        contentPadding: PaddingValues = PaddingValues(),
        imeInsets: (() -> WindowInsets)? = null,
        imeTargetInsets: (() -> WindowInsets)? = null,
        repository: MemoRepository? = null,
        onEditingChange: (Long?) -> Unit = {},
        onMemosChange: (List<Memo>) -> Unit = {},
    ) {
        compose.setContent {
            var memos by remember { mutableStateOf(older) }
            var editingMemoId by remember { mutableStateOf<Long?>(null) }
            val scope = rememberCoroutineScope()
            // 목록 갱신과 저장 완료를 다른 프레임에 발생시켜 중복 표시 회귀를 검증한다.
            val activeRepository = remember(repository) {
                repository ?: object : MemoRepository by FakeMemoRepositoryImpl() {
                    override suspend fun insertMemo(memo: Memo): Long {
                        memos = older + memo.copy(id = older.size + 1L)
                        onMemosChange(memos)
                        delay(80)
                        return older.size + 1L
                    }

                    override suspend fun deleteMemo(memoId: Long): Long {
                        scope.launch {
                            delay(80)
                            memos = older
                            onMemosChange(memos)
                        }
                        return memoId
                    }
                }
            }
            val draftSaver = remember(activeRepository) { DraftSaver(activeRepository) }
            val saveRequests = remember(draftSaver) { Channel<suspend () -> Unit>(Channel.UNLIMITED) }
            LaunchedEffect(saveRequests) {
                for (save in saveRequests) save()
            }
            val draftSync by draftSaver.syncState.collectAsState()
            var lastVisible by remember { mutableStateOf(older) }
            val persistedMemos = draftSync.filterVisible(memos, lastVisible).also { lastVisible = it }
            val visibleMemos = persistedMemos + draftSync.draftSlots(1L)
            val updateEditingId: (Long?) -> Unit = { nextId ->
                if ((editingMemoId ?: 0L) < 0L && nextId != editingMemoId) {
                    saveRequests.trySend { draftSaver.finish() }
                }
                editingMemoId = nextId
                onEditingChange(nextId)
            }

            SwemoTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize()) {
                    MemoFeed(
                        listState = listState,
                        memos = visibleMemos,
                        editingMemoId = editingMemoId,
                        contentPadding = contentPadding,
                        imeInsets = imeInsets?.invoke() ?: WindowInsets.ime,
                        imeTargetInsets = imeTargetInsets?.invoke() ?: WindowInsets.imeAnimationTarget,
                        onMemoClick = { updateEditingId(it.id) },
                        onMemoChange = { memo ->
                            if (memo.id < 0L) {
                                saveRequests.trySend { draftSaver.save(1L, memo.contents) }
                            }
                        },
                        onStopEditing = { updateEditingId(null) },
                    )
                }
            }
        }
    }
}
