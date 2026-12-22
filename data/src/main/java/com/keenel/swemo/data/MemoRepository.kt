package com.keenel.swemo.data

import com.keenel.swemo.model.Category
import com.keenel.swemo.model.Memo
import kotlinx.coroutines.flow.Flow

interface MemoRepository {
    fun getCategories(): Flow<List<Category>>
    suspend fun getCategory(categoryId: Long): Category?
    fun getMemos(): Flow<List<Memo>>
    fun getMemos(categoryId: Long): Flow<List<Memo>>

    suspend fun insertCategory(name: String): Long
    suspend fun insertMemo(memo: Memo): Long

    suspend fun updateCategoryName(categoryId: Long, name: String)
    suspend fun updateCategoryPositions(categoryIdsInOrder: List<Long>)
    suspend fun updateMemo(memo: Memo)
    suspend fun updateMemoCategory(memoId: Long, categoryId: Long)
    suspend fun updateMemoPositions(memoIdsInOrder: List<Long>)
    suspend fun deleteCategory(categoryId: Long): Long?
    suspend fun deleteMemo(memoId: Long): Long?
    suspend fun deleteMemoContent(memoContentId: Long)
}
