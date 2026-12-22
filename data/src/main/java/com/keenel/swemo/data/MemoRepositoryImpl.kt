package com.keenel.swemo.data

import com.keenel.swemo.database.dao.CategoryDao
import com.keenel.swemo.database.dao.MemoDao
import com.keenel.swemo.database.model.CategoryEntity
import com.keenel.swemo.database.model.PopulatedMemo
import com.keenel.swemo.database.model.asExternalModel
import com.keenel.swemo.model.Category
import com.keenel.swemo.model.Memo
import dagger.Reusable
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Reusable
class MemoRepositoryImpl @Inject constructor(
    private val categoryDao: CategoryDao,
    private val memoDao: MemoDao
) : MemoRepository {

    override fun getCategories(): Flow<List<Category>> =
        categoryDao.getCategories().map { categories ->
            categories.map(CategoryEntity::asExternalModel)
        }

    override suspend fun getCategory(categoryId: Long): Category? =
        categoryDao.getCategory(categoryId)?.asExternalModel()

    override fun getMemos(): Flow<List<Memo>> =
        memoDao.getPopulatedMemos().map { memos ->
            memos.map(PopulatedMemo::asExternalModel)
        }

    override fun getMemos(categoryId: Long): Flow<List<Memo>> =
        memoDao.getPopulatedMemosByCategoryId(categoryId).map { memos ->
            memos.map(PopulatedMemo::asExternalModel)
        }

    override suspend fun insertCategory(name: String): Long {
        val trimmedName = name.trim()
        return categoryDao.insertCategory(CategoryEntity(name = trimmedName))
    }

    override suspend fun insertMemo(memo: Memo): Long {
        return memoDao.insertPopulatedMemo(memo)
    }

    override suspend fun updateCategoryName(categoryId: Long, name: String) {
        categoryDao.updateCategoryName(categoryId, name)
    }

    override suspend fun updateCategoryPositions(categoryIdsInOrder: List<Long>) {
        categoryDao.updateCategoryPositions(categoryIdsInOrder)
    }

    override suspend fun updateMemo(memo: Memo) {
        memoDao.updatePopulatedMemo(memo)
    }

    override suspend fun updateMemoCategory(memoId: Long, categoryId: Long) {
        memoDao.updateMemoCategory(memoId, categoryId)
    }

    override suspend fun updateMemoPositions(memoIdsInOrder: List<Long>) {
        memoDao.updateMemoPositions(memoIdsInOrder)
    }

    override suspend fun deleteCategory(categoryId: Long): Long? {
        return categoryDao.deleteCategory(categoryId)
    }

    override suspend fun deleteMemo(memoId: Long): Long? {
        return memoDao.deletePopulatedMemo(memoId)
    }

    override suspend fun deleteMemoContent(memoContentId: Long) {
        memoDao.deleteMemoContent(memoContentId)
    }
}
