package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TransactionType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income");

    companion object {
        fun fromRaw(raw: String): TransactionType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    CASH("Cash"),
    DEBIT_CARD("Debit Card"),
    CREDIT_CARD("Credit Card"),
    BANK_TRANSFER("Bank Transfer");

    companion object {
        fun fromRaw(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class RecurringFrequency(val label: String) {
    NONE("One-time"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly");

    companion object {
        fun fromRaw(raw: String): RecurringFrequency =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class AiLanguage(val label: String) {
    ENGLISH("English"),
    HINGLISH("Hinglish");

    companion object {
        fun fromRaw(raw: String): AiLanguage =
            entries.firstOrNull { it.name == raw } ?: ENGLISH
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val currencyCode: String = "INR",
    val monthlyTotalBudget: Double = 40000.0,
    val budgetAlertsEnabled: Boolean = true,
    val preferredLanguage: String = "ENGLISH",
    val demoDataLoaded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TransactionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val amount: Double = 0.0,
    val type: String = "EXPENSE",
    val category: String = "Other",
    val dateEpochMillis: Long = 0L,
    val paymentMethod: String = "UPI",
    val merchant: String = "",
    val notes: String = "",
    val recurring: Boolean = false,
    val recurringFrequency: String = "NONE",
    val receiptUri: String? = null,
    val demoSeed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val txType: TransactionType get() = TransactionType.fromRaw(type)
    val payment: PaymentMethod get() = PaymentMethod.fromRaw(paymentMethod)
    val recurrence: RecurringFrequency get() = RecurringFrequency.fromRaw(recurringFrequency)
}

@Keep
@IgnoreExtraProperties
data class BudgetRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "",
    val monthlyLimit: Double = 0.0,
    val alertThresholdPercent: Long = 80L,
    val demoSeed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CustomCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = "EXPENSE",
    val colorHex: String = "#10B981",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavingsGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val targetAmount: Double = 0.0,
    val savedAmount: Double = 0.0,
    val targetDateEpochMillis: Long = 0L,
    val notes: String = "",
    val demoSeed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GoalContribution(
    @DocumentId val id: String = "",
    val userId: String = "",
    val goalId: String = "",
    val amount: Double = 0.0,
    val note: String = "",
    val contributedAtEpochMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AiMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val content: String = "",
    val language: String = "ENGLISH",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
