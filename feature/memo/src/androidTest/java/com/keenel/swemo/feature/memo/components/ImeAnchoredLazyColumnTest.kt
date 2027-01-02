package com.keenel.swemo.feature.memo.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ImeAnchoredLazyColumnTest {
    @get:Rule val compose = createComposeRule()

    private val state = LazyListState()
    private var selected by mutableStateOf<Int?>(null)
    private var selectedHeight by mutableStateOf(60.dp)
    private var defaultCardHeight by mutableStateOf(60.dp)
    private var imeHeight by mutableStateOf(160.dp)
    private var targetImeHeight by mutableStateOf(160.dp)
    private var closing by mutableStateOf(false)

    /** 실제 Android의 WindowInsets.ime처럼 인스턴스가 고정된 단일 WindowInsets */
    private fun stableBottomInsets(height: () -> Dp): WindowInsets = object : WindowInsets {
        override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0
        override fun getTop(density: Density) = 0
        override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0
        override fun getBottom(density: Density) = with(density) { height().roundToPx() }
    }

    private fun showList(count: Int) {
        val stableIme = stableBottomInsets { if (selected == null) 0.dp else imeHeight }
        val stableTarget = stableBottomInsets { if (selected == null || closing) 0.dp else targetImeHeight }
        compose.setContent {
            ImeAnchoredLazyColumn(
                anchoredItemKey = selected,
                anchoredIndex = selected,
                imeInsets = stableIme,
                imeTargetInsets = stableTarget,
                contentPadding = PaddingValues(top = 40.dp, bottom = 20.dp),
                modifier = Modifier.height(400.dp),
                state = state,
            ) {
                items(count, key = { it }) {
                    Spacer(Modifier.height(if (it == selected) selectedHeight else defaultCardHeight))
                }
            }
        }
    }

    /** 목록 하단 가장자리로부터의 카드 시각적 하단 거리 */
    private fun visualBottom(key: Int): Int {
        val layout = state.layoutInfo
        val card = layout.visibleItemsInfo.single { it.key == key }
        return card.offset - layout.viewportStartOffset
    }

    private fun assertBottom(key: Int) = compose.runOnIdle {
        val bottomInset = with(compose.density) {
            if (selected == null) 20.dp.roundToPx() else targetImeHeight.roundToPx()
        }
        assertEquals(bottomInset, visualBottom(key))
    }

    @Test fun singleCardFollowsKeyboardAndReturnsToBottom() {
        showList(1)
        assertBottom(0)
        selected = 0
        assertBottom(0)
        selected = null
        assertBottom(0)
    }

    @Test fun shortListSwitchesCardsAndRestoresBottom() {
        showList(2)
        assertBottom(0)
        selected = 1
        assertBottom(1)
        selectedHeight = 90.dp
        assertBottom(1)
        selected = 0
        assertBottom(0)
        selected = null
        assertBottom(0)
    }

    @Test fun growingAnchoredCardKeepsBottomFixedWithoutScrollChange() {
        showList(30)
        selected = 5
        assertBottom(5)
        val indexBefore = state.firstVisibleItemIndex
        val offsetBefore = state.firstVisibleItemScrollOffset
        selectedHeight = 140.dp
        assertBottom(5)
        compose.runOnIdle {
            assertEquals(indexBefore, state.firstVisibleItemIndex)
            assertEquals(offsetBefore, state.firstVisibleItemScrollOffset)
        }
        selectedHeight = 60.dp
        assertBottom(5)
    }

    @Test fun bottomPaddingTracksImeEachFrameWithoutScroll() {
        showList(4)
        compose.waitForIdle()
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            val navBar = with(compose.density) { 20.dp.roundToPx() }
            val midIme = with(compose.density) { 60.dp.roundToPx() }

            imeHeight = 0.dp
            selected = 0
            clock.advanceTimeByFrame()

            imeHeight = 20.dp; clock.advanceTimeByFrame()
            compose.runOnIdle { assertEquals(navBar, visualBottom(0)) }

            imeHeight = 60.dp; clock.advanceTimeByFrame()
            compose.runOnIdle {
                assertEquals(0, state.firstVisibleItemScrollOffset)
                assertEquals(midIme, visualBottom(0))
            }

            imeHeight = 160.dp; clock.advanceTimeByFrame()
            compose.runOnIdle { assertEquals(with(compose.density) { 160.dp.roundToPx() }, visualBottom(0)) }

            closing = true
            imeHeight = 60.dp; clock.advanceTimeByFrame()
            compose.runOnIdle { assertEquals(midIme, visualBottom(0)) }

            imeHeight = 20.dp; clock.advanceTimeByFrame()
            compose.runOnIdle { assertEquals(navBar, visualBottom(0)) }
        } finally {
            clock.autoAdvance = true
        }
    }

    @Test fun closingAfterOpeningLowerMiddleCardRestoresInitialScreen() {
        showList(30)
        val initialCard0Bottom = compose.runOnIdle { visualBottom(0) }
        val initialCard2Bottom = compose.runOnIdle { visualBottom(2) }
        val expectedImeBottom = with(compose.density) { 160.dp.roundToPx() }

        selected = 2
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(expectedImeBottom, visualBottom(2)) }

        closing = true
        imeHeight = 60.dp
        compose.waitForIdle()
        imeHeight = 0.dp
        selected = null
        closing = false
        compose.waitForIdle()

        compose.runOnIdle {
            assertEquals(initialCard0Bottom, visualBottom(0))
            assertEquals(initialCard2Bottom, visualBottom(2))
        }
    }

    @Test fun cancelingPredictiveBackAfterManualScrollKeepsScrolledPosition() {
        showList(30)
        selected = 2
        assertBottom(2)

        compose.runOnIdle { state.requestScrollToItem(10, 30) }
        compose.waitForIdle()
        val scrolledBottom10 = compose.runOnIdle { visualBottom(10) }

        closing = true
        imeHeight = 100.dp
        compose.waitForIdle()

        imeHeight = 160.dp
        closing = false
        compose.waitForIdle()

        compose.runOnIdle {
            assertEquals(scrolledBottom10, visualBottom(10))
        }
    }

    @Test fun topPaddingTracksClosingWithStableWindowInsetsInstance() {
        defaultCardHeight = 45.dp
        selectedHeight = 45.dp
        showList(6)
        val restingBottom5 = compose.runOnIdle { visualBottom(5) }
        val openTarget = with(compose.density) { 160.dp.roundToPx() }

        selected = 5
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(openTarget, visualBottom(5)) }

        closing = true
        var prevBottom = openTarget
        for (h in listOf(120.dp, 80.dp, 40.dp, 0.dp)) {
            imeHeight = h
            compose.waitForIdle()
            val currBottom = compose.runOnIdle { visualBottom(5) }
            assertTrue(
                "topPadding stayed stale or jumped at h=$h: prev=$prevBottom, curr=$currBottom, resting=$restingBottom5",
                currBottom > prevBottom && currBottom <= restingBottom5,
            )
            prevBottom = currBottom
        }
        compose.runOnIdle { assertEquals(restingBottom5, visualBottom(5)) }
    }
}
