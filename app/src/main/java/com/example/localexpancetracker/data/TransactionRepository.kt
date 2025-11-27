package com.example.localexpancetracker.data

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransactionRepository @Inject constructor(
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao
) {
    // Transactions
    fun getAllTransactions(): Flow<List<Transaction>> = transactionDao.getAllTransactions()

    fun getRecentTransactions(limit: Int): Flow<List<Transaction>> =
        transactionDao.getRecentTransactions(limit)

    fun getTransactionsByType(type: String): Flow<List<Transaction>> =
        transactionDao.getTransactionsByType(type)

    suspend fun insertTransaction(transaction: Transaction) =
        transactionDao.insertTransaction(transaction)

    suspend fun deleteTransaction(transaction: Transaction) =
        transactionDao.deleteTransaction(transaction)

    suspend fun deleteAllTransactions() =
        transactionDao.deleteAllTransactions()

    fun searchTransactions(query: String): Flow<List<Transaction>> =
        transactionDao.searchTransactions(query)

    fun getTotalCredit(): Flow<Double?> = transactionDao.getTotalCredit()

    fun getTotalDebit(): Flow<Double?> = transactionDao.getTotalDebit()

    // Categories
    fun getAllCategories(): Flow<List<Category>> = categoryDao.getAllCategories()

    suspend fun insertCategory(category: Category) = categoryDao.insertCategory(category)

    suspend fun deleteCategory(category: Category) = categoryDao.deleteCategory(category)

    suspend fun getCategoryByName(name: String): Category? =
        categoryDao.getCategoryByName(name)

    // Initialize default categories
    suspend fun initializeDefaultCategories() {
        val defaultCategories = listOf(
            Category(name = "Food & Dining", color = "#FF6B6B"),
            Category(name = "Shopping", color = "#4ECDC4"),
            Category(name = "Transportation", color = "#45B7D1"),
            Category(name = "Bills & Utilities", color = "#FFA07A"),
            Category(name = "Entertainment", color = "#98D8C8"),
            Category(name = "Healthcare", color = "#F7DC6F"),
            Category(name = "Salary", color = "#82E0AA"),
            Category(name = "Other", color = "#B8B8B8")
        )

        defaultCategories.forEach { category ->
            if (getCategoryByName(category.name) == null) {
                insertCategory(category)
            }
        }
    }
}