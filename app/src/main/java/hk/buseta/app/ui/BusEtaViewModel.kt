package hk.buseta.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import hk.buseta.app.data.BusOperator
import hk.buseta.app.data.BusRepository
import hk.buseta.app.data.BusRouteItem
import hk.buseta.app.data.BusStopItem
import hk.buseta.app.data.EtaEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BusEtaUiState(
    val isLoadingRoutes: Boolean = false,
    val allRoutes: List<BusRouteItem> = emptyList(),
    val searchQuery: String = "",
    val selectedOperator: BusOperator? = null, // null = All
    val selectedRoute: BusRouteItem? = null,
    val isLoadingStops: Boolean = false,
    val stops: List<BusStopItem> = emptyList(),
    val expandedStopId: String? = null,
    val etaMap: Map<String, List<EtaEntry>> = emptyMap(),
    val loadingEtaStopIds: Set<String> = emptySet(),
    val errorMessage: String? = null
) {
    val filteredRoutes: List<BusRouteItem>
        get() {
            val q = searchQuery.trim().uppercase()
            return allRoutes.filter { route ->
                val matchesOperator = selectedOperator == null || route.operator == selectedOperator
                val matchesQuery = q.isEmpty() ||
                    route.route.uppercase().contains(q) ||
                    route.destTc.contains(searchQuery.trim()) ||
                    route.originTc.contains(searchQuery.trim())
                matchesOperator && matchesQuery
            }.take(80)
        }
}

class BusEtaViewModel(
    private val repository: BusRepository = BusRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(BusEtaUiState())
    val uiState: StateFlow<BusEtaUiState> = _uiState.asStateFlow()

    init {
        loadRoutes()
    }

    fun loadRoutes() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRoutes = true, errorMessage = null) }
            runCatching { repository.fetchAllRoutes() }
                .onSuccess { routes ->
                    _uiState.update {
                        it.copy(
                            isLoadingRoutes = false,
                            allRoutes = routes,
                            errorMessage = if (routes.isEmpty()) "未能載入路線資料，請檢查網絡" else null
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isLoadingRoutes = false,
                            errorMessage = "載入失敗：${e.message}"
                        )
                    }
                }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun onSelectOperator(operator: BusOperator?) {
        _uiState.update { it.copy(selectedOperator = operator) }
    }

    fun openRoute(route: BusRouteItem) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedRoute = route,
                    isLoadingStops = true,
                    stops = emptyList(),
                    expandedStopId = null,
                    etaMap = emptyMap(),
                    errorMessage = null
                )
            }
            runCatching { repository.fetchRouteStops(route) }
                .onSuccess { stops ->
                    _uiState.update { it.copy(isLoadingStops = false, stops = stops) }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isLoadingStops = false,
                            errorMessage = "未能載入巴士站：${e.message}"
                        )
                    }
                }
        }
    }

    fun closeRoute() {
        _uiState.update {
            it.copy(
                selectedRoute = null,
                stops = emptyList(),
                expandedStopId = null,
                etaMap = emptyMap(),
                errorMessage = null
            )
        }
    }

    fun toggleStopEta(stopId: String) {
        val current = _uiState.value
        val route = current.selectedRoute ?: return
        if (current.expandedStopId == stopId) {
            _uiState.update { it.copy(expandedStopId = null) }
            return
        }
        _uiState.update { it.copy(expandedStopId = stopId) }
        refreshEta(route, stopId)
    }

    fun refreshCurrentEta(stopId: String) {
        val route = _uiState.value.selectedRoute ?: return
        refreshEta(route, stopId)
    }

    private fun refreshEta(route: BusRouteItem, stopId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(loadingEtaStopIds = it.loadingEtaStopIds + stopId) }
            runCatching { repository.fetchEta(route, stopId) }
                .onSuccess { etas ->
                    _uiState.update {
                        it.copy(
                            etaMap = it.etaMap + (stopId to etas),
                            loadingEtaStopIds = it.loadingEtaStopIds - stopId
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(loadingEtaStopIds = it.loadingEtaStopIds - stopId)
                    }
                }
        }
    }
}
