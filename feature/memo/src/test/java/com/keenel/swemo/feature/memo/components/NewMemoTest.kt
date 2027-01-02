package com.keenel.swemo.feature.memo.components

import com.keenel.swemo.data.FakeMemoRepositoryImpl
import com.keenel.swemo.feature.memo.DraftSaver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewMemoTest {
    private val repository = FakeMemoRepositoryImpl()
    private val saver = DraftSaver(repository)

    @Test
    fun emptyWhitespaceAndErasedDraftsLeaveNoRow() = runBlocking {
        val before = repository.getMemos(1L).first()
        for (text in listOf("", "  \n\t", "지울 내용", "")) {
            val contents = if (text.isBlank()) emptyList() else text.toMemoContents()
            saver.save(1L, contents)
            if (text.isBlank()) {
                assertNull(saver.syncState.value.memoId)
                assertEquals(1, saver.syncState.value.draftSlots(1L).size)
                assertEquals(before, repository.getMemos(1L).first())
            }
        }
    }

    @Test
    fun typingPersistsPositiveDbIdAndAdvancesSlotOnFinish() = runBlocking {
        val count = repository.getMemos(1L).first().size
        saver.save(1L, "장".toMemoContents())
        val id = requireNotNull(saver.syncState.value.memoId)
        assertTrue(id > 0L)
        assertEquals(listOf(-1L, -2L), saver.syncState.value.draftSlots(1L).map { it.id })

        saver.save(1L, "장보기: 우유\n빵".toMemoContents())
        saver.save(1L, "장보기: 우유\n빵".toMemoContents())

        // finish 없이 강제종료돼도 DB에는 양수 ID로 최신 내용이 이미 저장되어 있다.
        val memos = repository.getMemos(1L).first()
        assertEquals(count + 1, memos.size)
        val memo = memos.single { it.id == id }
        assertEquals(listOf("우유", "빵"), memo.contents.map { it.text })
        assertEquals("장보기", memo.contents.first().label)
        assertEquals(count, saver.syncState.value.filterVisible(memos, emptyList()).size)

        saver.finish()
        assertNull(saver.syncState.value.memoId)
        assertEquals(listOf(-2L), saver.syncState.value.draftSlots(1L).map { it.id })
        assertEquals(count + 1, saver.syncState.value.filterVisible(memos, emptyList()).size)
    }
}
