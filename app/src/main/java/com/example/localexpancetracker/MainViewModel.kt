package com.example.localexpancetracker

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.localexpancetracker.ai.HybridSmsParserManager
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
    val filterType: String = "ALL", // ALL, DEBIT, CREDIT
    val aiParsingEnabled: Boolean = false,
    val availableAIParsers: List<String> = emptyList()
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: TransactionRepository,
    private val hybridParser: HybridSmsParserManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExpenseTrackerUiState(isLoading = true))
    val uiState: StateFlow<ExpenseTrackerUiState> = _uiState.asStateFlow()

    init {
        initializeApp()
        loadData()
        initializeAIParser()
    }

    private fun initializeApp() {
        viewModelScope.launch {
            repository.initializeDefaultCategories()
        }
    }

    private fun initializeAIParser() {
        viewModelScope.launch {
            try {
                // Initialize the AI parsing engine
                hybridParser.initialize()

                // Get available parsing methods
                val availableParsers = hybridParser.getAvailableParsingMethods()
                val isAIAvailable = hybridParser.isAIParsingAvailable()

                _uiState.update {
                    it.copy(
                        aiParsingEnabled = isAIAvailable,
                        availableAIParsers = availableParsers
                    )
                }

                Log.d("MainViewModel", "AI Parser initialized. Available: $availableParsers")
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error initializing AI parser", e)
            }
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

                _uiState.value.copy(
                    transactions = transactions,
                    recentTransactions = recent,
                    categories = categories,
                    totalCredit = totalCredit,
                    totalDebit = totalDebit,
                    balance = totalCredit - totalDebit,
                    isLoading = false
                )
            }.collect { newState ->
                _uiState.update { currentState ->
                    currentState.copy(
                        transactions = newState.transactions,
                        recentTransactions = newState.recentTransactions,
                        categories = newState.categories,
                        totalCredit = newState.totalCredit,
                        totalDebit = newState.totalDebit,
                        balance = newState.balance,
                        isLoading = newState.isLoading
                    )
                }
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

    /**
     * Manually re-parse a transaction using AI (for testing/debugging)
     */
    fun reparseTransaction(transaction: Transaction) {
        viewModelScope.launch {
            // This could be used to re-analyze stored transactions with updated AI
            Log.d("MainViewModel", "Re-parsing transaction: ${transaction.id}")
        }
    }
}