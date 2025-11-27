package com.example.localexpancetracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.localexpancetracker.data.Category
import com.example.localexpancetracker.data.Transaction
import com.example.localexpancetracker.data.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExpenseTrackerUiState(
    val transactions: List<Transaction> = emptyList(),
    val recentTransactions: List<Transaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val totalCredit: Double = 0.0,
    val totalDebit: Double = 0.0,
    val balance: Double = 0.0,
    val isLoading: Boolean = false,
    val searchQuery: String = "",
    val filterType: String = "ALL" // ALL, DEBIT, CREDIT
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: TransactionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExpenseTrackerUiState(isLoading = true))
    val uiState: StateFlow<ExpenseTrackerUiState> = _uiState.asStateFlow()

    init {
        initializeApp()
        loadData()
    }

    private fun initializeApp() {
        viewModelScope.launch {
            repository.initializeDefaultCategories()
        }
    }

    private fun loadData() {
        viewModelScope.launch {
            combine(
                repository.getAllTransactions(),
                repository.getRecentTransactions(3),
                repository.getAllCategories(),
                repository.getTotalCredit(),
                repository.getTotalDebit()
            ) { transactions, recent, categories, credit, debit ->
                val totalCredit = credit ?: 0.0
                val totalDebit = debit ?: 0.0

                ExpenseTrackerUiState(
                    transactions = transactions,
                    recentTransactions = recent,
                    categories = categories,
                    totalCredit = totalCredit,
                    totalDebit = totalDebit,
                    balance = totalCredit - totalDebit,
                    isLoading = false,
                    searchQuery = _uiState.value.searchQuery,
                    filterType = _uiState.value.filterType
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    fun addTransaction(
        amount: Double,
        description: String,
        category: String,
        type: String,
        bankName: String = "Manual Entry"
    ) {
        viewModelScope.launch {
            val transaction = Transaction(
                amount = amount,
                description = description,
                category = category,
                date = System.currentTimeMillis(),
                type = type,
                bankName = bankName
            )
            repository.insertTransaction(transaction)
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.deleteTransaction(transaction)
        }
    }

    fun searchTransactions(query: String) {
        _uiState.update { it.copy(searchQuery = query) }

        if (query.isBlank()) {
            loadData()
            return
        }

        viewModelScope.launch {
            repository.searchTransactions(query).collect { results ->
                _uiState.update { it.copy(transactions = results) }
            }
        }
    }

    fun filterByType(type: String) {
        _uiState.update { it.copy(filterType = type) }

        viewModelScope.launch {
            if (type == "ALL") {
                repository.getAllTransactions().collect { transactions ->
                    _uiState.update { it.copy(transactions = transactions) }
                }
            } else {
                repository.getTransactionsByType(type).collect { transactions ->
                    _uiState.update { it.copy(transactions = transactions) }
                }
            }
        }
    }

    fun addCategory(name: String, color: String) {
        viewModelScope.launch {
            val category = Category(name = name, color = color)
            repository.insertCategory(category)
        }
    }

    fun deleteCategory(category: Category) {
        viewModelScope.launch {
            repository.deleteCategory(category)
        }
    }

    fun getTransactionsByCategory(): Map<String, Double> {
        val debitTransactions = _uiState.value.transactions.filter { it.type == "DEBIT" }
        return debitTransactions.groupBy { it.category }
            .mapValues { (_, transactions) -> transactions.sumOf { it.amount } }
    }
}