package com.keenel.swemo.feature.memo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keenel.swemo.data.MemoRepository
import com.keenel.swemo.data.UserDataRepository
import com.keenel.swemo.model.Category
import com.keenel.swemo.model.Memo
import com.keenel.swemo.model.MemoContent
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
    private val saveRequests = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val draftSaver = DraftSaver(repository)
    private var lastVisibleMemos: List<Memo> = emptyList()

    // 마지막으로 연 카테고리를 기억: 선택이 바뀔 때마다 저장한다
    init {
        viewModelScope.launch {
            selectedCategoryId.filterNotNull().collect(userDataRepository::setLastSelectedCategoryId)
        }
        viewModelScope.launch {
            for (save in saveRequests) save()
        }
    }

    // states
    val uiState: StateFlow<MemoUiState> = combine(
        categories,
        selectedCategory,
        memos,
        draftSaver.syncState,
    ) { categories, selectedCategory, memos, draft ->
        val isCategoryListLoaded = categories != null
        val hasNoCategory = isCategoryListLoaded && categories.isEmpty()
        val persistedMemos = draft.filterVisible(memos, lastVisibleMemos).also { lastVisibleMemos = it }
        val visibleMemos = if (selectedCategory != null) {
            persistedMemos + draft.draftSlots(selectedCategory.id)
        } else {
            persistedMemos
        }

        MemoUiState(
            // 보여 줄 카테고리가 아직 없고, "카테고리가 하나도 없음"도 확인되지 않았으면 로딩 중
            isLoading = selectedCategory == null && !hasNoCategory,
            categories = categories.orEmpty(),
            selectedCategory = selectedCategory,
            memos = visibleMemos,
            allLabels =
                persistedMemos.asSequence()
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

    // Memo - C / U
    fun updateMemo(memo: Memo) {
        if (memo.id < 0L) {
            saveRequests.trySend { draftSaver.save(memo.categoryId, memo.contents) }
        } else {
            saveRequests.trySend { repository.updateMemo(memo) }
        }
    }

    fun stopEditing() {
        saveRequests.trySend { draftSaver.finish() }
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
        stopEditing()
        selectedCategoryId.value = categoryId
    }
}

internal data class DraftSyncState(
    val draftId: Long = -1L,
    val contents: List<MemoContent> = emptyList(),
    val memoId: Long? = null,
    val inserting: Boolean = false,
    val removedId: Long? = null,
) {
    /** Room 목록과 저장 결과가 다른 프레임에 도착해도 작성 중인 메모가 중복·잔류 표시되지 않게 한다. */
    fun filterVisible(memos: List<Memo>, fallback: List<Memo>): List<Memo> =
        if (inserting) fallback
        else memos.filterNot { it.id == memoId || it.id == removedId }

    /** 작성 중인 새 메모 슬롯(음수 ID)과, 내용이 있을 때 아래에 표시할 다음 빈 슬롯을 반환한다. */
    fun draftSlots(categoryId: Long): List<Memo> =
        if (contents.isNotEmpty()) {
            listOf(
                Memo(categoryId = categoryId, id = draftId, contents = contents),
                Memo(categoryId = categoryId, id = draftId - 1L, contents = emptyList()),
            )
        } else {
            listOf(Memo(categoryId = categoryId, id = draftId, contents = emptyList()))
        }
}

/** 새 메모 작성 중 DB 자동 저장과 표시 동기화를 담당한다. ViewModel 저장 큐에서 순차 호출한다. */
internal class DraftSaver(private val repository: MemoRepository) {
    private val _syncState = MutableStateFlow(DraftSyncState())
    val syncState: StateFlow<DraftSyncState> = _syncState
    private var lastSavedContents: List<MemoContent>? = null

    suspend fun save(categoryId: Long, contents: List<MemoContent>) {
        val normalized = contents.takeIf { it.isNotEmpty() }
        if (normalized == lastSavedContents) return
        val current = _syncState.value
        val currentId = current.memoId
        if (normalized == null) {
            if (currentId != null) {
                _syncState.value = DraftSyncState(draftId = current.draftId, removedId = currentId)
                repository.deleteMemo(currentId)
            } else {
                _syncState.value = current.copy(contents = emptyList())
            }
            lastSavedContents = null
            return
        }
        val memo = Memo(categoryId, currentId ?: 0L, normalized)
        if (currentId != null) {
            _syncState.value = current.copy(contents = normalized)
            repository.updateMemo(memo)
            lastSavedContents = normalized
            return
        }
        _syncState.value = current.copy(contents = normalized, inserting = true)
        val insertedId = try {
            repository.insertMemo(memo)
        } catch (e: Throwable) {
            _syncState.value = DraftSyncState(draftId = current.draftId)
            throw e
        }
        _syncState.value = DraftSyncState(draftId = current.draftId, contents = normalized, memoId = insertedId)
        lastSavedContents = normalized
    }

    fun finish() {
        val current = _syncState.value
        val nextId = if (current.contents.isNotEmpty()) current.draftId - 1L else current.draftId
        _syncState.value = DraftSyncState(draftId = nextId)
        lastSavedContents = null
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
