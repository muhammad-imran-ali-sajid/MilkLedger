package com.miassolutions.milkledger.features.cashflow

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.miassolutions.milkledger.core.localdb.ledger.FinancialLedgerEntity
import com.miassolutions.milkledger.core.localdb.ledger.LedgerEntryType
import com.miassolutions.milkledger.core.session.DateFilterSessionManager
import com.miassolutions.milkledger.core.ui.BaseViewModel
import com.miassolutions.milkledger.utils.customview.DateFilterView
import com.miassolutions.milkledger.utils.extensions.toLocalDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class CashflowViewModel @Inject constructor(
    private val repository: CashflowRepository,
    private val dateFilterSessionManager: DateFilterSessionManager,
    savedStateHandle: SavedStateHandle
) : BaseViewModel<CashflowUiState, CashflowUiEvent, CashflowUiEffect>(
    CashflowUiState(
        selectedDate = dateFilterSessionManager.currentSelectedDate,
        filterMode = dateFilterSessionManager.currentFilterMode
    )
) {


    init {

        val argDateMillis: Long = savedStateHandle["date"] ?: -1L

        if (argDateMillis != -1L) {
            val date = argDateMillis.toLocalDate()
            dateFilterSessionManager.setDate(date)
            updateState { it.copy(selectedDate = date) }
        }

        viewModelScope.launch {
            dateFilterSessionManager.sessionState.collect { session ->
                val current = uiState.value
                if (current.selectedDate != session.selectedDate || current.filterMode != session.filterMode) {
                    updateState {
                        it.copy(
                            selectedDate = session.selectedDate,
                            filterMode = session.filterMode
                        )
                    }
                }
            }
        }
    }


    override fun onEvent(event: CashflowUiEvent) {
        when (event) {
            is CashflowUiEvent.OnDateFilterChanged -> {
                updateState { it.copy(selectedDate = event.selectedDate, filterMode = event.mode) }
                dateFilterSessionManager.updateDateFilter(event.selectedDate, event.mode)
                loadData(event.start, event.end)
            }
        }
    }

    private var dataJob: Job? = null

    private fun loadData(start: Long, end: Long) {
        dataJob?.cancel()
        updateState { it.copy(isLoading = true) }

        // Combine Summary & List Flows
        dataJob = combine(
            repository.getCashflowSummary(start, end),
            repository.getTransactions(start, end)
        ) { summary, list ->
            // Transformation: Raw List -> Grouped List with Headers
            val groupedTransactions = transformToGroupedList(list)
            Pair(summary, groupedTransactions)
        }.onEach { (summary, groupedTransactions) ->
            updateState { currentState ->
                currentState.copy(
                    isLoading = false,
                    totalIn = summary.totalIn,
                    totalOut = summary.totalOut,
                    netCash = summary.totalIn - summary.totalOut,
                    transactions = groupedTransactions
                )
            }
        }.launchIn(viewModelScope)
    }

    // 🔥 Helper Function to Group Data
    private fun transformToGroupedList(rawData: List<FinancialLedgerEntity>): List<LedgerListItem> {
        val groupedList = mutableListOf<LedgerListItem>()

        // 1. Received (Cash In)
        val received = rawData.filter { it.type == LedgerEntryType.CASH_RECEIVED }
        if (received.isNotEmpty()) {
            groupedList.add(LedgerListItem.Header("Cash Received (In)"))
            groupedList.addAll(received.map { LedgerListItem.Transaction(it) })
        }

        // 2. Paid (Cash Out)
        val paid = rawData.filter { it.type == LedgerEntryType.CASH_PAID }
        if (paid.isNotEmpty()) {
            groupedList.add(LedgerListItem.Header("Payments (Out)"))
            groupedList.addAll(paid.map { LedgerListItem.Transaction(it) })
        }

        // 3. Expenses
        val expenses = rawData.filter { it.type == LedgerEntryType.BUSINESS_EXPENSE }
        if (expenses.isNotEmpty()) {
            groupedList.add(LedgerListItem.Header("Business Expenses"))
            groupedList.addAll(expenses.map { LedgerListItem.Transaction(it) })
        }

        // 4. Owner Drawings
        val drawings = rawData.filter { it.type == LedgerEntryType.OWNER_DRAWING }
        if (drawings.isNotEmpty()) {
            groupedList.add(LedgerListItem.Header("Owner Drawings / Personal"))
            groupedList.addAll(drawings.map { LedgerListItem.Transaction(it) })
        }

        // Agar list bilkul khali hai, to aap yahan empty state handle kar sakte hain
        // ya sirf empty list return kar den.
        return groupedList
    }
}

// --- Updated State Class ---
data class CashflowUiState(
    val isLoading: Boolean = false,
    val totalIn: Long = 0,
    val totalOut: Long = 0,
    val netCash: Long = 0,

    val transactions: List<LedgerListItem> = emptyList(),

    val selectedDate: LocalDate = LocalDate.now(),
    val filterMode: DateFilterView.FilterMode = DateFilterView.FilterMode.DAY
)

sealed class CashflowUiEvent {
    data class OnDateFilterChanged(
        val start: Long,
        val end: Long,
        val selectedDate: LocalDate,
        val mode: DateFilterView.FilterMode
    ) : CashflowUiEvent()


}

sealed interface CashflowUiEffect {
    // Add effects later if needed (e.g. Navigation)
}