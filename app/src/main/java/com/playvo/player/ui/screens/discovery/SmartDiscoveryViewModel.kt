package com.playvo.player.ui.screens.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.DuplicateScanState
import com.playvo.player.domain.model.MediaInsightCardModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.SearchScopeFilter
import com.playvo.player.domain.model.SmartDiscoveryCollectionType
import com.playvo.player.domain.model.SmartSearchHit
import com.playvo.player.domain.model.StorageAnalyticsModel
import com.playvo.player.domain.repository.SmartDiscoveryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SmartDiscoveryViewModel @Inject constructor(
    private val smartDiscoveryRepository: SmartDiscoveryRepository
) : ViewModel() {

    private val _selectedCollection = MutableStateFlow(SmartDiscoveryCollectionType.RECENTLY_ADDED)
    val selectedCollection: StateFlow<SmartDiscoveryCollectionType> = _selectedCollection.asStateFlow()

    val collectionCounts: StateFlow<Map<SmartDiscoveryCollectionType, Int>> =
        smartDiscoveryRepository.observeCollectionCounts()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val collectionItems: StateFlow<List<MediaItemModel>> = _selectedCollection
        .flatMapLatest { smartDiscoveryRepository.observeCollection(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val insights: StateFlow<List<MediaInsightCardModel>> =
        smartDiscoveryRepository.observeInsights()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val storageAnalytics: StateFlow<StorageAnalyticsModel> =
        smartDiscoveryRepository.observeStorageAnalytics()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageAnalyticsModel())

    val duplicateScanState: StateFlow<DuplicateScanState> = smartDiscoveryRepository.duplicateScanState

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchScope = MutableStateFlow(SearchScopeFilter.ALL)
    val searchScope: StateFlow<SearchScopeFilter> = _searchScope.asStateFlow()

    val searchHits: StateFlow<List<SmartSearchHit>> = combine(_searchQuery, _searchScope) { q, scope ->
        q to scope
    }.flatMapLatest { (q, scope) ->
        smartDiscoveryRepository.smartSearch(q, scope)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectCollection(type: SmartDiscoveryCollectionType) {
        _selectedCollection.value = type
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSearchScope(scope: SearchScopeFilter) {
        _searchScope.value = scope
    }

    fun startDuplicateScan() {
        viewModelScope.launch {
            smartDiscoveryRepository.scanForDuplicates()
        }
    }

    fun cancelDuplicateScan() {
        smartDiscoveryRepository.cancelDuplicateScan()
    }

    fun confirmDeleteDuplicate(item: MediaItemModel) {
        viewModelScope.launch {
            smartDiscoveryRepository.deleteDuplicateItem(item)
        }
    }
}
