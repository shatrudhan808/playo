package com.playvo.player.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.domain.usecase.SearchMediaUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SearchFilter(val label: String) {
    ALL("All"),
    AUDIO("Music"),
    VIDEO("Videos")
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchMediaUseCase: SearchMediaUseCase,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    val recentSearches: StateFlow<List<String>> = preferencesRepository.preferences
        .map { it.recentSearchQueries }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val results: StateFlow<List<MediaItemModel>> = combine(
        _query.debounce(180L),
        _filter
    ) { q, f -> q.trim() to f }
        .flatMapLatest { (q, f) ->
            if (q.isEmpty()) {
                flowOf(emptyList())
            } else {
                searchMediaUseCase(q).combine(flowOf(f)) { list, activeFilter ->
                    when (activeFilter) {
                        SearchFilter.ALL -> list
                        SearchFilter.AUDIO -> list.filter { it.type == MediaType.AUDIO }
                        SearchFilter.VIDEO -> list.filter { it.type == MediaType.VIDEO }
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }

    fun selectFilter(newFilter: SearchFilter) {
        _filter.value = newFilter
    }

    fun commitSearch(queryOverride: String? = null) {
        val clean = (queryOverride ?: _query.value).trim()
        if (clean.length < 2) return
        viewModelScope.launch {
            preferencesRepository.addRecentSearchQuery(clean)
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            preferencesRepository.clearRecentSearchQueries()
        }
    }
}
