package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CategoryVisuals
import com.example.core.FormatUtils
import com.example.data.model.AiLanguage
import com.example.data.model.AiMessage
import com.example.data.model.BudgetRule
import com.example.data.model.CustomCategory
import com.example.data.model.GoalContribution
import com.example.data.model.PaymentMethod
import com.example.data.model.RecurringFrequency
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.AiAssistantRepository
import com.example.data.repository.FinanceRepository
import com.example.data.repository.ScannedReceipt
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class BudgetStatus(
    val rule: BudgetRule,
    val spent: Double,
    val remaining: Double,
    val percentUsed: Double,
    val alertLevel: BudgetAlertLevel,
)

enum class BudgetAlertLevel {
    SAFE,
    WARNING,
    EXCEEDED,
}

data class UpcomingRecurringItem(
    val source: TransactionRecord,
    val nextDueEpochMillis: Long,
    val isDueNow: Boolean,
)

data class PendingImportRow(
    val amount: Double,
    val type: TransactionType,
    val category: String,
    val dateEpochMillis: Long,
    val paymentMethod: PaymentMethod,
    val merchant: String,
    val notes: String,
    val selected: Boolean = true,
)

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val text: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

data class ActionFeedback(
    val message: String,
    val isError: Boolean = false,
)

class FinanceViewModel(
    private val repository: FinanceRepository,
    private val aiRepository: AiAssistantRepository,
    val currentUserId: String,
    private val initialDisplayName: String,
    private val initialEmail: String?,
) : ViewModel() {

    private companion object {
        const val TAG = "FinanceVM"
        const val STOP_TIMEOUT_MS = 5_000L
    }

    private val notifiedAlertKeys = mutableSetOf<String>()

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Stream error ($label)", root)
                emit(UiState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toUiState("profile")

    val transactionsState: StateFlow<UiState<List<TransactionRecord>>> =
        repository.observeTransactions(currentUserId).toUiState("transactions")

    val budgetsState: StateFlow<UiState<List<BudgetRule>>> =
        repository.observeBudgets(currentUserId).toUiState("budgets")

    val customCategoriesState: StateFlow<UiState<List<CustomCategory>>> =
        repository.observeCustomCategories(currentUserId).toUiState("categories")

    val goalsState: StateFlow<UiState<List<SavingsGoal>>> =
        repository.observeGoals(currentUserId).toUiState("savings goals")

    val aiMessagesState: StateFlow<UiState<List<AiMessage>>> =
        repository.observeAiMessages(currentUserId).toUiState("AI messages")

    private val _aiStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    private val _feedback = MutableStateFlow<ActionFeedback?>(null)
    val feedback: StateFlow<ActionFeedback?> = _feedback.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(initialDisplayName, initialEmail)
                .onFailure { Log.w(TAG, "Could not ensure profile: ${it.message}") }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    private fun postFeedback(msg: String, isError: Boolean = false) {
        _feedback.value = ActionFeedback(msg, isError)
    }

    fun shouldFireNotificationOnce(key: String): Boolean = notifiedAlertKeys.add(key)

    fun observeGoalContributions(goalId: String): Flow<List<GoalContribution>> =
        repository.observeContributions(currentUserId, goalId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }

    // --- Derived Helpers ---

    fun allCategoryNames(
        customCategories: List<CustomCategory>,
        type: TransactionType? = null,
    ): List<String> {
        val defaults = when (type) {
            TransactionType.INCOME -> CategoryVisuals.incomeDefaultCategories
            TransactionType.EXPENSE -> CategoryVisuals.expenseDefaultCategories
            null -> CategoryVisuals.defaultCategories
        }
        val customs = customCategories
            .filter { type == null || it.type == "BOTH" || it.type == type.name }
            .map { it.name }
        return (defaults + customs).distinct()
    }

    fun computeBudgetStatuses(
        budgets: List<BudgetRule>,
        transactions: List<TransactionRecord>,
        year: Int = Calendar.getInstance().get(Calendar.YEAR),
        monthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH),
    ): List<BudgetStatus> {
        val spentByCategory = transactions
            .filter { it.txType == TransactionType.EXPENSE && FormatUtils.isSameMonth(it.dateEpochMillis, year, monthZeroBased) }
            .groupBy { it.category.lowercase() }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        return budgets.map { rule ->
            val spent = spentByCategory[rule.category.lowercase()] ?: 0.0
            val pct = if (rule.monthlyLimit > 0.0) (spent / rule.monthlyLimit) * 100.0 else 0.0
            val level = when {
                pct > 100.0 -> BudgetAlertLevel.EXCEEDED
                pct >= rule.alertThresholdPercent.toDouble() -> BudgetAlertLevel.WARNING
                else -> BudgetAlertLevel.SAFE
            }
            BudgetStatus(
                rule = rule,
                spent = spent,
                remaining = rule.monthlyLimit - spent,
                percentUsed = pct,
                alertLevel = level,
            )
        }.sortedByDescending { it.percentUsed }
    }

    /** Computes upcoming/due recurring bills, EMIs, and scheduled entries from recurring templates. */
    fun computeUpcomingRecurring(transactions: List<TransactionRecord>): List<UpcomingRecurringItem> {
        val now = System.currentTimeMillis()
        val endOfToday = FormatUtils.startOfDay(now) + 86_400_000L
        return transactions
            .filter { it.recurring && it.recurrence != RecurringFrequency.NONE }
            .groupBy { "${it.type}_${it.category.lowercase()}_${it.merchant.lowercase()}" }
            .values
            .map { group ->
                val latest = group.maxByOrNull { it.dateEpochMillis }!!
                val nextCal = Calendar.getInstance().apply { timeInMillis = latest.dateEpochMillis }
                when (latest.recurrence) {
                    RecurringFrequency.DAILY -> nextCal.add(Calendar.DAY_OF_YEAR, 1)
                    RecurringFrequency.WEEKLY -> nextCal.add(Calendar.WEEK_OF_YEAR, 1)
                    RecurringFrequency.MONTHLY -> nextCal.add(Calendar.MONTH, 1)
                    RecurringFrequency.NONE -> Unit
                }
                val dueMillis = nextCal.timeInMillis
                UpcomingRecurringItem(
                    source = latest,
                    nextDueEpochMillis = dueMillis,
                    isDueNow = dueMillis <= endOfToday,
                )
            }
            .sortedBy { it.nextDueEpochMillis }
    }

    // --- Receipt Scanning (Gemini Vision) ---

    suspend fun scanReceiptWithAi(
        bitmap: Bitmap,
        customCategories: List<CustomCategory>,
    ): Result<ScannedReceipt> {
        return try {
            val cats = allCategoryNames(customCategories, TransactionType.EXPENSE)
            val parsed = aiRepository.scanReceipt(bitmap, cats)
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Receipt scan failed", e)
            Result.failure(e)
        }
    }

    // --- Transaction Actions ---

    fun saveTransaction(
        existingId: String?,
        amount: Double,
        type: TransactionType,
        category: String,
        dateEpochMillis: Long,
        paymentMethod: PaymentMethod,
        merchant: String,
        notes: String,
        recurring: Boolean,
        recurringFrequency: String,
        receiptUri: String?,
        onBudgetAlertCheck: (category: String) -> Unit = {},
        onSuccess: () -> Unit = {},
    ) {
        if (amount <= 0.0) {
            postFeedback("Please enter a valid amount greater than 0.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (existingId.isNullOrBlank()) {
                repository.addTransaction(
                    amount = amount,
                    type = type.name,
                    category = category,
                    dateEpochMillis = dateEpochMillis,
                    paymentMethod = paymentMethod.name,
                    merchant = merchant,
                    notes = notes,
                    recurring = recurring,
                    recurringFrequency = recurringFrequency,
                    receiptUri = receiptUri,
                )
            } else {
                repository.updateTransaction(
                    txId = existingId,
                    amount = amount,
                    type = type.name,
                    category = category,
                    dateEpochMillis = dateEpochMillis,
                    paymentMethod = paymentMethod.name,
                    merchant = merchant,
                    notes = notes,
                    recurring = recurring,
                    recurringFrequency = recurringFrequency,
                    receiptUri = receiptUri,
                )
            }
            _isBusy.value = false
            result
                .onSuccess {
                    postFeedback(if (existingId.isNullOrBlank()) "${type.label} saved!" else "Transaction updated!")
                    if (type == TransactionType.EXPENSE) {
                        onBudgetAlertCheck(category)
                    }
                    onSuccess()
                }
                .onFailure {
                    postFeedback(it.localizedMessage ?: "Failed to save transaction.", isError = true)
                }
        }
    }

    fun logDueRecurring(item: UpcomingRecurringItem, onSuccess: () -> Unit = {}) {
        saveTransaction(
            existingId = null,
            amount = item.source.amount,
            type = item.source.txType,
            category = item.source.category,
            dateEpochMillis = System.currentTimeMillis(),
            paymentMethod = item.source.payment,
            merchant = item.source.merchant,
            notes = item.source.notes.ifBlank { "Scheduled recurring entry" },
            recurring = true,
            recurringFrequency = item.source.recurringFrequency,
            receiptUri = null,
            onSuccess = onSuccess,
        )
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(txId)
                .onSuccess { postFeedback("Transaction deleted.") }
                .onFailure { postFeedback(it.localizedMessage ?: "Delete failed.", isError = true) }
        }
    }

    // --- Budget Actions ---

    fun saveMonthlyTotalBudget(limit: Double) {
        if (limit < 0.0) {
            postFeedback("Budget must be non-negative.", isError = true)
            return
        }
        viewModelScope.launch {
            repository.updateProfile(monthlyTotalBudget = limit)
                .onSuccess { postFeedback("Monthly total budget updated!") }
                .onFailure { postFeedback(it.localizedMessage ?: "Failed to update budget.", isError = true) }
        }
    }

    fun saveCategoryBudget(
        existingId: String?,
        category: String,
        monthlyLimit: Double,
        alertThresholdPercent: Long,
        onSuccess: () -> Unit = {},
    ) {
        if (monthlyLimit <= 0.0) {
            postFeedback("Budget limit must be greater than 0.", isError = true)
            return
        }
        viewModelScope.launch {
            repository.saveBudget(existingId, category, monthlyLimit, alertThresholdPercent)
                .onSuccess {
                    postFeedback("Budget saved for $category!")
                    onSuccess()
                }
                .onFailure { postFeedback(it.localizedMessage ?: "Failed to save budget.", isError = true) }
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
                .onSuccess { postFeedback("Budget removed.") }
                .onFailure { postFeedback(it.localizedMessage ?: "Delete failed.", isError = true) }
        }
    }

    // --- Custom Category ---

    fun addCustomCategory(name: String, type: String, colorHex: String, onSuccess: () -> Unit = {}) {
        if (name.isBlank()) {
            postFeedback("Category name cannot be empty.", isError = true)
            return
        }
        viewModelScope.launch {
            repository.addCustomCategory(name, type, colorHex)
                .onSuccess {
                    postFeedback("Category '$name' created!")
                    onSuccess()
                }
                .onFailure { postFeedback(it.localizedMessage ?: "Failed to add category.", isError = true) }
        }
    }

    fun deleteCustomCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCustomCategory(categoryId)
                .onSuccess { postFeedback("Category removed.") }
                .onFailure { postFeedback(it.localizedMessage ?: "Delete failed.", isError = true) }
        }
    }

    // --- Savings Goals ---

    fun addGoal(
        name: String,
        targetAmount: Double,
        initialSaved: Double,
        targetDateEpochMillis: Long,
        notes: String,
        onSuccess: () -> Unit = {},
    ) {
        if (name.isBlank() || targetAmount <= 0.0) {
            postFeedback("Enter a goal name and positive target amount.", isError = true)
            return
        }
        viewModelScope.launch {
            repository.addGoal(name, targetAmount, initialSaved, targetDateEpochMillis, notes)
                .onSuccess {
                    postFeedback("Savings goal '$name' created!")
                    onSuccess()
                }
                .onFailure { postFeedback(it.localizedMessage ?: "Failed to create goal.", isError = true) }
        }
    }

    fun addContribution(goalId: String, amount: Double, note: String, onSuccess: () -> Unit = {}) {
        if (amount <= 0.0) {
            postFeedback("Contribution must be greater than 0.", isError = true)
            return
        }
        viewModelScope.launch {
            repository.addContribution(goalId, amount, note)
                .onSuccess {
                    postFeedback("Contribution added!")
                    onSuccess()
                }
                .onFailure { postFeedback(it.localizedMessage ?: "Failed to add contribution.", isError = true) }
        }
    }

    fun deleteGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteGoal(goalId)
                .onSuccess { postFeedback("Goal deleted.") }
                .onFailure { postFeedback(it.localizedMessage ?: "Delete failed.", isError = true) }
        }
    }

    // --- Settings & Profile ---

    fun updateDisplayName(name: String) {
        if (name.isBlank()) {
            postFeedback("Display name cannot be empty.", isError = true)
            return
        }
        viewModelScope.launch {
            repository.updateProfile(displayName = name)
                .onSuccess { postFeedback("Profile updated!") }
                .onFailure { postFeedback(it.localizedMessage ?: "Update failed.", isError = true) }
        }
    }

    fun updateCurrency(code: String) {
        viewModelScope.launch {
            repository.updateProfile(currencyCode = code)
                .onSuccess { postFeedback("Currency set to $code") }
                .onFailure { postFeedback(it.localizedMessage ?: "Update failed.", isError = true) }
        }
    }

    fun updateBudgetAlerts(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProfile(budgetAlertsEnabled = enabled)
                .onSuccess { postFeedback(if (enabled) "Budget alerts enabled" else "Budget alerts muted") }
                .onFailure { postFeedback(it.localizedMessage ?: "Update failed.", isError = true) }
        }
    }

    fun updatePreferredLanguage(language: AiLanguage) {
        viewModelScope.launch {
            repository.updateProfile(preferredLanguage = language.name)
                .onFailure { postFeedback(it.localizedMessage ?: "Update failed.", isError = true) }
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.loadLabeledDemoData()
                .onSuccess { postFeedback("Labeled demo data loaded.") }
                .onFailure { postFeedback(it.localizedMessage ?: "Failed to load demo data.", isError = true) }
            _isBusy.value = false
        }
    }

    fun clearDemoData() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.clearDemoData()
                .onSuccess { postFeedback("Demo data removed.") }
                .onFailure { postFeedback(it.localizedMessage ?: "Failed to remove demo data.", isError = true) }
            _isBusy.value = false
        }
    }

    fun deleteAllDataAndSignOut(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteAllUserData()
                .onSuccess {
                    postFeedback("Account data deleted.")
                    onDeleted()
                }
                .onFailure {
                    postFeedback(it.localizedMessage ?: "Failed to delete account data.", isError = true)
                }
            _isBusy.value = false
        }
    }

    // --- AI Personal Finance Assistant (Gemini via Firebase AI Logic) ---

    fun askAi(
        question: String,
        language: AiLanguage,
        transactions: List<TransactionRecord>,
        budgets: List<BudgetRule>,
        goals: List<SavingsGoal>,
        profile: UserProfile?,
        history: List<AiMessage>,
        attachment: Bitmap? = null,
    ) {
        val cleanQuestion = question.trim().ifEmpty { if (attachment != null) "Analyze this bill or receipt image." else "" }
        if (cleanQuestion.isEmpty()) return

        viewModelScope.launch {
            _aiStreamState.value = AiStreamState.Loading
            val savedUserText = if (attachment != null) "[Attached receipt/bill] $cleanQuestion" else cleanQuestion
            repository.saveAiMessage("user", savedUserText, language.name)
            try {
                val contextSnapshot = aiRepository.buildFinancialContext(
                    transactions = transactions,
                    budgets = budgets,
                    goals = goals,
                    monthlyTotalBudget = profile?.monthlyTotalBudget ?: 40000.0,
                    currencyCode = profile?.currencyCode ?: "INR",
                )
                var finalReply = ""
                aiRepository.streamAnswer(
                    question = cleanQuestion,
                    financialContext = contextSnapshot,
                    language = language,
                    history = history,
                    attachment = attachment,
                ).collect { accumulated ->
                    finalReply = accumulated
                    _aiStreamState.value = AiStreamState.Streaming(accumulated)
                }

                if (finalReply.isNotBlank()) {
                    repository.saveAiMessage("model", finalReply, language.name)
                    _aiStreamState.value = AiStreamState.Idle
                } else {
                    _aiStreamState.value = AiStreamState.Error("KHARCHXAI returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                _aiStreamState.value = AiStreamState.Error("AI response timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI request failed", e)
                _aiStreamState.value = AiStreamState.Error(
                    e.localizedMessage ?: "Unable to reach KHARCHXAI right now."
                )
            }
        }
    }

    fun clearAiHistory() {
        viewModelScope.launch {
            repository.clearAiHistory()
                .onSuccess { postFeedback("Chat history cleared.") }
                .onFailure { postFeedback(it.localizedMessage ?: "Failed to clear chat.", isError = true) }
        }
    }

    // --- CSV Export ---

    fun buildCsvExport(transactions: List<TransactionRecord>, currencyCode: String): String {
        fun esc(s: String): String = "\"${s.replace("\"", "\"\"")}\""
        val header = "Date,Type,Category,Amount ($currencyCode),Payment Method,Merchant,Recurring,Frequency,Notes,Demo"
        val rows = transactions.sortedByDescending { it.dateEpochMillis }.map { tx ->
            listOf(
                FormatUtils.formatDate(tx.dateEpochMillis),
                tx.type,
                esc(tx.category),
                String.format(java.util.Locale.ENGLISH, "%.2f", tx.amount),
                tx.payment.label,
                esc(tx.merchant),
                if (tx.recurring) "Yes" else "No",
                tx.recurringFrequency,
                esc(tx.notes),
                if (tx.demoSeed) "Yes" else "No",
            ).joinToString(",")
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    // --- Statement / UPI CSV Review Import Parser ---

    fun parseCsvForReview(csvText: String): List<PendingImportRow> {
        val lines = csvText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val results = mutableListOf<PendingImportRow>()
        for (line in lines) {
            if (line.lowercase().startsWith("date,")) continue
            val cols = line.split(",").map { it.trim().removeSurrounding("\"") }
            if (cols.size < 4) continue
            val dateMillis = FormatUtils.parseIndianDate(cols[0]) ?: System.currentTimeMillis()
            val amount = cols.getOrNull(3)?.toDoubleOrNull()?.let { kotlin.math.abs(it) } ?: continue
            if (amount <= 0.0) continue
            val type = if (cols.getOrNull(1).equals("INCOME", ignoreCase = true)) {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
            val category = cols.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "Other"
            val payment = PaymentMethod.entries.firstOrNull {
                it.label.equals(cols.getOrNull(4), ignoreCase = true) ||
                    it.name.equals(cols.getOrNull(4), ignoreCase = true)
            } ?: PaymentMethod.UPI
            val merchant = cols.getOrNull(5) ?: "Imported Entry"
            val notes = cols.getOrNull(6) ?: "Reviewed statement import"
            results.add(PendingImportRow(amount, type, category, dateMillis, payment, merchant, notes))
        }
        return results
    }

    fun commitReviewedImports(rows: List<PendingImportRow>, onComplete: () -> Unit) {
        val selected = rows.filter { it.selected }
        if (selected.isEmpty()) {
            postFeedback("Select at least one row to import.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            var imported = 0
            for (row in selected) {
                repository.addTransaction(
                    amount = row.amount,
                    type = row.type.name,
                    category = row.category,
                    dateEpochMillis = row.dateEpochMillis,
                    paymentMethod = row.paymentMethod.name,
                    merchant = row.merchant,
                    notes = row.notes,
                    recurring = false,
                    recurringFrequency = "NONE",
                ).onSuccess { imported++ }
            }
            _isBusy.value = false
            postFeedback("Imported $imported reviewed transaction(s).")
            onComplete()
        }
    }
}
