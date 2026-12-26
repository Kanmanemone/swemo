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
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ImeAnchoredLazyColumnTest {
    @get:Rule val compose = createComposeRule()

    private val state = LazyListState()
    private var selected by mutableStateOf<Int?>(null)
    private var replacementKey by mutableStateOf<Int?>(null)
    private var selectedHeight by mutableStateOf(60.dp)
    private var defaultCardHeight by mutableStateOf(60.dp)
    private var imeHeight by mutableStateOf(160.dp)
    private var targetImeHeight by mutableStateOf(160.dp)
    private var closing by mutableStateOf(false)
    private var gap by mutableStateOf(0.dp)

    private fun showList(count: Int) {
        compose.setContent {
            ImeAnchoredLazyColumn(
                anchoredItemKey = replacementKey ?: selected,
                anchoredIndex = selected,
                imeInsets = WindowInsets(bottom = if (selected == null) 0.dp else imeHeight),
                imeTargetInsets = WindowInsets(bottom = if (selected == null || closing) 0.dp else targetImeHeight),
                contentPadding = PaddingValues(top = 40.dp, bottom = 20.dp),
                gap = gap,
                modifier = Modifier.height(400.dp),
                state = state,
            ) {
                items(count, key = { if (it == 1) replacementKey ?: it else it }) {
                    Spacer(Modifier.height(if (it == selected) selectedHeight else defaultCardHeight))
                }
            }
        }
    }

    /** reverseLayout에서는 item.offset이 곧 화면 하단으로부터의 거리(시각적 하단 위치)다 */
    private fun assertBottom(key: Int) = compose.runOnIdle {
        val card = state.layoutInfo.visibleItemsInfo.single { it.key == key }
        val bottomInset = with(compose.density) {
            if (selected == null) 20.dp.roundToPx() else (targetImeHeight + gap).roundToPx()
        }
        assertEquals(bottomInset, card.offset)
    }

    @Test fun scrollStartsWhileImeIsStillRising() {
        showList(30)
        compose.waitForIdle()
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            selected = 0
            repeat(7) { frame ->
                imeHeight = (1 + frame * 12).dp
                clock.advanceTimeByFrame()
                compose.waitForIdle()
            }
            compose.runOnIdle {
                val bottomCard = state.layoutInfo.visibleItemsInfo.single { it.key == 0 }
                val defaultBottom = with(compose.density) { 20.dp.roundToPx() }
                assertTrue("Bottom card should rise before the IME stops", bottomCard.offset > defaultBottom)
            }
        } finally {
            clock.autoAdvance = true
        }
        imeHeight = 160.dp
        assertBottom(0)
    }

    @Test fun predictiveBackFollowsHeldImeAndCanReverse() {
        showList(4)
        selected = 0
        assertBottom(0)
        closing = true
        compose.waitForIdle()
        imeHeight = 120.dp
        compose.runOnIdle {
            val bottomCard = state.layoutInfo.visibleItemsInfo.single { it.key == 0 }
            assertTrue(bottomCard.offset < with(compose.density) { 160.dp.roundToPx() })
            assertTrue(bottomCard.offset > with(compose.density) { 20.dp.roundToPx() })
        }
        imeHeight = 160.dp
        closing = false
        assertBottom(0)
        selected = null
        assertBottom(0)
    }

    @Test fun visibleBottomOpensFirstCardWithPaddingOnlyThenSwitchesByScrollOnly() {
        showList(2)
        compose.runOnIdle { assertTrue(state.layoutInfo.visibleItemsInfo.any { it.index == 0 }) }
        selected = 0
        assertBottom(0)
        compose.runOnIdle { assertEquals(0, state.firstVisibleItemScrollOffset) }

        val bottomPaddingHeight = compose.runOnIdle { state.layoutInfo.visibleItemsInfo.single { it.index == 0 }.size }
        selected = 1
        assertBottom(1)
        compose.runOnIdle {
            assertEquals(bottomPaddingHeight, state.layoutInfo.visibleItemsInfo.single { it.index == 0 }.size)
        }
    }

    @Test fun visibleBottomOpensNonFirstCardAtBottom() {
        showList(2)
        compose.runOnIdle { assertTrue(state.layoutInfo.visibleItemsInfo.any { it.index == 0 }) }
        selected = 1
        assertBottom(1)
    }

    @Test fun replacingCardAtSameIndexTriggersScrollWhenImeIsOpen() {
        showList(2)
        selected = 1
        assertBottom(1)
        compose.runOnIdle { state.requestScrollToItem(0) }
        assertBottom(0)
        replacementKey = 99
        assertBottom(99)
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

    @Test fun gapAppliesToBothEndsAndChangesWhileOpen() {
        showList(4)
        gap = 12.dp
        selected = 0
        assertBottom(0)
        selected = 3
        assertBottom(3)
        gap = 24.dp
        assertBottom(3)
        selected = null
        assertBottom(0)
    }

    @Test fun singleCardFollowsKeyboardAndReturnsToBottom() {
        showList(1)
        assertBottom(0)
        selected = 0
        assertBottom(0)
        selected = null
        assertBottom(0)
    }

    @Test fun offscreenBottomKeepsTargetHeightWhenItEntersDuringScroll() {
        showList(30)
        compose.runOnIdle { state.requestScrollToItem(1, 20) }
        compose.runOnIdle { assertEquals(1, state.firstVisibleItemIndex) }
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            selected = 0
            clock.advanceTimeBy(150)
            compose.waitForIdle()
            compose.runOnIdle {
                val bottomPadding = state.layoutInfo.visibleItemsInfo.single { it.index == 0 }
                val expectedBottom = with(compose.density) { 160.dp.roundToPx() }
                assertTrue(bottomPadding.offset < 0)
                assertEquals(expectedBottom, bottomPadding.size)
            }
        } finally {
            clock.autoAdvance = true
        }
        assertBottom(0)
    }

    @Test fun longListCrossesBottomAndRestores() {
        showList(30)
        compose.runOnIdle { state.requestScrollToItem(1, 20) }
        compose.runOnIdle { assertEquals(1, state.firstVisibleItemIndex) }
        selected = 5
        assertBottom(5)
        compose.runOnIdle { state.requestScrollToItem(0) }
        assertBottom(0)
        selected = 1
        assertBottom(1)
        selected = 0
        assertBottom(0)
        selected = null
        assertBottom(0)
    }

    @Test fun openingAtTopMeasuresTopCardOnReturn() {
        showList(30)
        compose.runOnIdle { state.requestScrollToItem(30) }
        selected = 29
        assertBottom(29)
        compose.runOnIdle { state.requestScrollToItem(0) }
        assertBottom(0)
    }

    @Test fun visibleTopPaddingFollowsClosingWhenBottomIsOffscreen() {
        showList(30)
        gap = 24.dp
        compose.runOnIdle { state.requestScrollToItem(30) }
        selected = 29
        assertBottom(29)
        closing = true
        compose.waitForIdle()
        imeHeight = 80.dp
        compose.runOnIdle {
            val topPadding = state.layoutInfo.visibleItemsInfo.single { it.index == 31 }
            val closedTop = with(compose.density) { 40.dp.roundToPx() }
            val openTop = state.layoutInfo.viewportEndOffset -
                with(compose.density) { (160.dp + 24.dp + 60.dp).roundToPx() }
            assertTrue(topPadding.size in (closedTop + 1) until openTop)
        }
        selected = null
        compose.runOnIdle {
            val topCard = state.layoutInfo.visibleItemsInfo.single { it.key == 29 }
            val layout = state.layoutInfo
            assertEquals(layout.viewportEndOffset - with(compose.density) { 40.dp.roundToPx() }, topCard.offset + topCard.size)
        }
    }

    @Test fun openingFourthCardMovesMonotonicallyWithoutReversal() {
        showList(30)
        compose.waitForIdle()
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            var previousOffset = compose.runOnIdle {
                state.layoutInfo.visibleItemsInfo.single { it.key == 3 }.offset
            }
            selected = 3
            repeat(10) {
                clock.advanceTimeByFrame()
                compose.waitForIdle()
                val currentOffset = compose.runOnIdle {
                    state.layoutInfo.visibleItemsInfo.single { it.key == 3 }.offset
                }
                assertTrue("Expected monotonic down: prev=$previousOffset, curr=$currentOffset", currentOffset <= previousOffset)
                previousOffset = currentOffset
            }
        } finally {
            clock.autoAdvance = true
        }
        assertBottom(3)
    }

    @Test fun closingWithOffscreenBottomKeepsCardInPlace() {
        showList(30)
        compose.runOnIdle { state.requestScrollToItem(2) }
        selected = 5
        assertBottom(5)
        val offsetWhileOpen = compose.runOnIdle {
            state.layoutInfo.visibleItemsInfo.single { it.key == 5 }.offset
        }
        selected = null
        compose.runOnIdle {
            val offsetAfterClose = state.layoutInfo.visibleItemsInfo.single { it.key == 5 }.offset
            assertEquals(offsetWhileOpen, offsetAfterClose)
        }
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

    @Test fun openingTopCardInShortListMovesSmoothlyWithoutJumping() {
        defaultCardHeight = 40.dp
        selectedHeight = 40.dp
        imeHeight = 220.dp
        targetImeHeight = 220.dp
        showList(4)
        compose.waitForIdle()
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            val initialOffset = compose.runOnIdle {
                state.layoutInfo.visibleItemsInfo.single { it.key == 3 }.offset
            }
            val targetOffset = with(compose.density) { 220.dp.roundToPx() }
            selected = 3
            clock.advanceTimeByFrame()
            compose.waitForIdle()
            val firstFrameOffset = compose.runOnIdle {
                state.layoutInfo.visibleItemsInfo.single { it.key == 3 }.offset
            }
            assertTrue("Should not jump straight to target on frame 1: initial=$initialOffset, first=$firstFrameOffset, target=$targetOffset", firstFrameOffset < targetOffset)
            assertTrue("Should not move backwards on frame 1: initial=$initialOffset, first=$firstFrameOffset", firstFrameOffset >= initialOffset)
        } finally {
            clock.autoAdvance = true
        }
        assertBottom(3)
    }
}
