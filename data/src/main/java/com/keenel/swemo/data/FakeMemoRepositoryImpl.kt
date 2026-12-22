package com.keenel.swemo.data

import com.keenel.swemo.model.Category
import com.keenel.swemo.model.Memo
import com.keenel.swemo.model.MemoContent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject

class FakeMemoRepositoryImpl @Inject constructor() : MemoRepository {
    private val categoriesFlow: MutableStateFlow<List<Category>> = MutableStateFlow(
        listOf(
            Category(id = 1L, name = "category 1"),
            Category(id = 2L, name = "category 2"),
            Category(id = 3L, name = "category 3"),
        )
    )

    private val memosFlow: MutableStateFlow<List<Memo>> = MutableStateFlow(
        listOf(
            Memo(categoryId = 1L, id = 1L, contents = listOf(MemoContent(id = 1L, label = "label 1", text = "Fake memo 1"))),
            Memo(categoryId = 1L, id = 2L, contents = listOf(MemoContent(id = 2L, label = "label 2", text = "Fake memo 2"))),
            Memo(categoryId = 2L, id = 3L, contents = listOf(MemoContent(id = 3L, label = "label 3", text = "Fake memo 3"))),
            Memo(
                categoryId = 2L, id = 4L, contents = listOf(
                    MemoContent(id = 4L, label = "label 4", text = "Fake memo 4-1"),
                    MemoContent(id = 5L, label = "label 5", text = "Fake memo 4-2")
                )
            ),
            Memo(
                categoryId = 3L, id = 5L, contents = listOf(
                    MemoContent(id = 6L, label = "label 6", text = "Fake memo 5-1"),
                    MemoContent(id = 7L, label = "label 7", text = "Fake memo 5-2"),
                    MemoContent(id = 8L, label = "label 8", text = "Fake memo 5-3")
                )
            ),
            Memo(
                categoryId = 3L, id = 6L, contents = listOf(
                    MemoContent(id = 9L, label = "label 9", text = "Fake memo 6-1"),
                    MemoContent(id = 10L, label = "label 1", text = "Fake memo 6-2"),
                )
            ),
        )
    )

    override fun getCategories(): Flow<List<Category>> {
        return categoriesFlow
    }

    override suspend fun getCategory(categoryId: Long): Category? =
        categoriesFlow.value.firstOrNull { category -> category.id == categoryId }

    override fun getMemos(): Flow<List<Memo>> {
        return memosFlow
    }

    override fun getMemos(categoryId: Long): Flow<List<Memo>> {
        return memosFlow.map { memos ->
            memos.filter { it.categoryId == categoryId }
        }
    }

    override suspend fun insertCategory(name: String): Long {
        val trimmedName = name.trim()
        val nextId = (categoriesFlow.value.maxOfOrNull(Category::id) ?: 0L) + 1L
        val newCategory = Category(id = nextId, name = trimmedName)
        categoriesFlow.update { current ->
            current + newCategory
        }
        return nextId
    }

    override suspend fun insertMemo(memo: Memo): Long {
        require(categoriesFlow.value.any { category -> category.id == memo.categoryId }) {
            "Category ${memo.categoryId} does not exist."
        }
        val nextMemoId = (memosFlow.value.maxOfOrNull(Memo::id) ?: 0L) + 1L
        val insertedMemo = memo.copy(
            id = nextMemoId
        )
        memosFlow.update { current ->
            current + insertedMemo
        }
        return nextMemoId
    }

    override suspend fun updateCategoryName(categoryId: Long, name: String) {
        categoriesFlow.update { categories ->
            categories.map { category ->
                if (category.id == categoryId) {
                    category.copy(name = name)
                } else {
                    category
                }
            }
        }
    }

    override suspend fun updateCategoryPositions(categoryIdsInOrder: List<Long>) {
        categoriesFlow.update { categories ->
            categories.reordered(categoryIdsInOrder, Category::id)
        }
    }

    override suspend fun updateMemo(memo: Memo) {
        memosFlow.update { current ->
            current.map { existingMemo ->
                if (existingMemo.id == memo.id) memo else existingMemo
            }
        }
    }

    override suspend fun updateMemoCategory(memoId: Long, categoryId: Long) {
        // 옮긴 카테고리의 맨 끝에 둔다 (MemoDao.updateMemoCategory와 같음)
        memosFlow.update { memos ->
            val target = memos.firstOrNull { it.id == memoId } ?: return@update memos
            memos.filterNot { it.id == memoId } + target.copy(categoryId = categoryId)
        }
    }

    override suspend fun updateMemoPositions(memoIdsInOrder: List<Long>) {
        memosFlow.update { memos ->
            memos.reordered(memoIdsInOrder, Memo::id)
        }
    }

    override suspend fun deleteCategory(categoryId: Long): Long? {
        val targetCategoryExists = categoriesFlow.value.any { category ->
            category.id == categoryId
        }

        // Category.id == categoryId인 Category 제거
        categoriesFlow.update { categories ->
            categories.filterNot { category -> category.id == categoryId }
        }

        return if (targetCategoryExists) categoryId else null
    }

    override suspend fun deleteMemo(memoId: Long): Long? {
        val targetMemoExists = memosFlow.value.any { memo ->
            memo.id == memoId
        }

        // Memo.id == memoId인 Memo 제거
        memosFlow.update { memos ->
            memos.filterNot { memo -> memo.id == memoId }
        }

        return if (targetMemoExists) memoId else null
    }

    override suspend fun deleteMemoContent(memoContentId: Long) {
        memosFlow.update { memos ->
            memos.map { memo ->
                memo.copy(
                    contents = memo.contents.filterNot { content -> content.id == memoContentId }
                )
            }
        }
    }
}

private fun <T> List<T>.reordered(idsInOrder: List<Long>, idOf: (T) -> Long): List<T> {
    val itemsById = associateBy(idOf)
    val reorderedItems = idsInOrder.mapNotNull(itemsById::get)
    val reorderedIds = idsInOrder.toSet()
    var reorderedIndex = 0
    return map { item ->
        if (idOf(item) in reorderedIds) reorderedItems[reorderedIndex++] else item
    }
}
