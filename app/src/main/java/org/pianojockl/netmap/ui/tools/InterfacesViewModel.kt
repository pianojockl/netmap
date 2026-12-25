package org.pianojockl.netmap.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.NetworkInterfacesSnapshot

data class InterfacesUiState(
    val snapshot: NetworkInterfacesSnapshot = NetworkInterfacesSnapshot(),
)

class InterfacesViewModel(private val repository: NetRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(InterfacesUiState())
    val uiState: StateFlow<InterfacesUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                repository.networkInterfacesSnapshot()
            }
            _uiState.value = InterfacesUiState(snapshot)
        }
    }
}

class InterfacesViewModelFactory(private val repository: NetRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(InterfacesViewModel::class.java)) {
            return InterfacesViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
