package com.miassolutions.milkledger.core.session

import com.miassolutions.milkledger.utils.customview.DateFilterView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class DateFilterSessionState(
    val selectedDate: LocalDate = LocalDate.now(),
    val filterMode: DateFilterView.FilterMode = DateFilterView.FilterMode.DAY
)

/**
 * Single source of truth for the active date and filter mode across app sessions/screens.
 * Injected as a Singleton so top-level tabs (Dashboard, Wallet, etc.) remain in sync.
 */
@Singleton
class DateFilterSessionManager @Inject constructor() {

    private val _sessionState = MutableStateFlow(DateFilterSessionState())
    val sessionState: StateFlow<DateFilterSessionState> = _sessionState.asStateFlow()

    val currentSelectedDate: LocalDate
        get() = _sessionState.value.selectedDate

    val currentFilterMode: DateFilterView.FilterMode
        get() = _sessionState.value.filterMode

    fun updateDateFilter(date: LocalDate, mode: DateFilterView.FilterMode) {
        if (_sessionState.value.selectedDate != date || _sessionState.value.filterMode != mode) {
            _sessionState.value = DateFilterSessionState(
                selectedDate = date,
                filterMode = mode
            )
        }
    }

    fun setDate(date: LocalDate) {
        if (_sessionState.value.selectedDate != date) {
            _sessionState.value = _sessionState.value.copy(selectedDate = date)
        }
    }

    fun setFilterMode(mode: DateFilterView.FilterMode) {
        if (_sessionState.value.filterMode != mode) {
            _sessionState.value = _sessionState.value.copy(filterMode = mode)
        }
    }
}
