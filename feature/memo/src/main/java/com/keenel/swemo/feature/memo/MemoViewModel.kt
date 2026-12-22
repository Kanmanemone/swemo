package com.keenel.swemo.feature.memo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keenel.swemo.data.MemoRepository
import com.keenel.swemo.data.UserDataRepository
import com.keenel.swemo.model.Category
import com.keenel.swemo.model.Memo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MemoViewModel @Inject constructor(
    private val repository: MemoRepository,
    private val userDataRepository: UserDataRepository,
) : ViewModel() {

    // null 값 = 아직 DB에 요청한 정보가 전달되지 않은 상태
    private val categories: StateFlow<List<Category>?> =
        repository
            .getCategories()
            .stateIn(
                scope = viewModelScope,
                started = SharingPolicy,
                initialValue = null
            )

    private val selectedCategoryId = MutableStateFlow<Long?>(null)

    private val selectedCategory: StateFlow<Category?> = combine(
        categories.filterNotNull(),
        selectedCategoryId,
        userDataRepository.lastSelectedCategoryId, // 저장값을 읽기 전엔 combine이 값을 내지 않아, 그동안은 로딩으로 남는다
    ) { categories, selectedCategoryId, savedCategoryId ->
        determineCategory(categories, selectedCategoryId ?: savedCategoryId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingPolicy,
        initialValue = null
    )

    private val memos: StateFlow<List<Memo>> =
        selectedCategory
            .map { category -> category?.id }
            .distinctUntilChanged()
            .flatMapLatest { categoryId ->
                if (categoryId == null) {
                    flowOf(emptyList())
                } else {
                    repository.getMemos(categoryId)
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingPolicy,
                initialValue = emptyList()
            )

    // 저장 요청을 순서대로 처리해, 빠른 입력 뒤 DB 쓰기 순서가 뒤바뀌지 않게 한다
    private val saveRequests = Channel<Memo>(Channel.UNLIMITED)

    // 마지막으로 연 카테고리를 기억: 선택이 바뀔 때마다 저장한다
    init {
        viewModelScope.launch {
            selectedCategoryId.filterNotNull().collect(userDataRepository::setLastSelectedCategoryId)
        }
        viewModelScope.launch {
            for (memo in saveRequests) repository.updateMemo(memo)
        }
    }

    // states
    val uiState: StateFlow<MemoUiState> = combine(
        categories,
        selectedCategory,
        memos,
    ) { categories, selectedCategory, memos ->
        val isCategoryListLoaded = categories != null
        val hasNoCategory = isCategoryListLoaded && categories.isEmpty()

        MemoUiState(
            // 보여 줄 카테고리가 아직 없고, "카테고리가 하나도 없음"도 확인되지 않았으면 로딩 중
            isLoading = selectedCategory == null && !hasNoCategory,
            categories = categories.orEmpty(),
            selectedCategory = selectedCategory,
            memos = memos,
            allLabels =
                memos.asSequence()
                    .flatMap { it.contents }
                    .map { it.label }
                    .toSet(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingPolicy,
        initialValue = MemoUiState(isLoading = true)
    )

    // events - crud
    // Category - C
    fun addCategory(name: String) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return

        viewModelScope.launch {
            selectedCategoryId.value = repository.insertCategory(trimmedName)
        }
    }

    // Category - U
    fun renameCategory(categoryId: Long, name: String) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return

        viewModelScope.launch {
            val category = repository.getCategory(categoryId) ?: return@launch
            if (trimmedName == category.name) return@launch
            repository.updateCategoryName(category.id, trimmedName)
        }
    }

    fun updateCategoryPositions(categoryIdsInOrder: List<Long>) {
        viewModelScope.launch {
            repository.updateCategoryPositions(categoryIdsInOrder)
        }
    }

    // Category - D
    fun deleteCategory(categoryId: Long) {
        viewModelScope.launch {
            repository.deleteCategory(categoryId)
        }
    }

    // Memo - U
    fun updateMemo(memo: Memo) {
        saveRequests.trySend(memo)
    }

    fun moveMemo(memoId: Long, categoryId: Long) {
        viewModelScope.launch {
            repository.updateMemoCategory(memoId, categoryId)
        }
    }

    fun updateMemoPositions(memoIdsInOrder: List<Long>) {
        viewModelScope.launch {
            repository.updateMemoPositions(memoIdsInOrder)
        }
    }

    // Memo - D
    fun deleteMemo(memoId: Long) {
        viewModelScope.launch {
            repository.deleteMemo(memoId)
        }
    }

    // event - etc
    fun selectCategory(categoryId: Long) {
        selectedCategoryId.value = categoryId
    }
}

private val SharingPolicy = SharingStarted.WhileSubscribed(5_000)

private fun determineCategory(
    categories: List<Category>,
    selectedCategoryId: Long?,
): Category? =
    when {
        // 카테고리 리스트에 항목이 없음 → null
        categories.isEmpty() -> null
        // 선택된 카테고리가, null값임 → 첫 번째 카테고리 자동 선택
        selectedCategoryId == null -> categories.first()
        // 선택된 카테고리가, 리스트에 있음 → 그대로 유지
        else -> categories.firstOrNull { it.id == selectedCategoryId }
        // 선택된 카테고리가, (카테고리 삭제 등의 이유로) 리스트에 없음 → 첫 번째 카테고리 자동 선택
            ?: categories.first()
    }
