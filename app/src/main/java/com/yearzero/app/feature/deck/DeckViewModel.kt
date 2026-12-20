package com.yearzero.app.feature.deck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yearzero.app.appContainer
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.daycycle.data.WakeResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DeckUiState(val loading: Boolean = true, val activeCycle: DayCycleEntity? = null)

class DeckViewModel(private val dayCycles: DayCycleRepository) : ViewModel() {

    val state: StateFlow<DeckUiState> = dayCycles.observeActive()
        .map { DeckUiState(loading = false, activeCycle = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeckUiState())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun wakeUpNow() {
        viewModelScope.launch {
            _message.value = when (dayCycles.wakeUp(System.currentTimeMillis())) {
                is WakeResult.Started -> "New day started. Fair winds, captain."
                is WakeResult.AlreadyAwake -> "Today's day cycle has already started."
            }
        }
    }

    fun messageShown() {
        _message.value = null
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { DeckViewModel(this[APPLICATION_KEY]!!.appContainer.dayCycleRepository) }
        }
    }
}
