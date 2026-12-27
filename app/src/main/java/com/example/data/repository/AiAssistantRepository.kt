package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.core.FormatUtils
import com.example.data.model.AiLanguage
import com.example.data.model.AiMessage
import com.example.data.model.BudgetRule
import com.example.data.model.PaymentMethod
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Calendar

private const val TAG = "KharchxAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ScannedReceipt(
    val amount: Double,
    val merchant: String,
    val category: String,
    val dateDdMmYyyy: String,
    val paymentMethod: PaymentMethod,
    val notes: String,
)

class AiAssistantRepository {
    private val systemPrompt = content {
        text(
            """
            You are KHARCHXAI, a helpful, honest, India-first AI Personal Finance Assistant.
            Rules you must strictly follow:
            1. Use ONLY the user's actual financial snapshot provided in the prompt (plus any attached receipt/bill image). NEVER invent transactions, merchants, dates, or figures.
            2. If the user has no transactions or insufficient data to answer accurately, clearly say so and suggest logging transactions.
            3. Format amounts using Indian numbering and the user's currency symbol (usually ₹).
            4. Keep responses concise, structured with clean bullet points and **bold** key numbers, practical, and easy to understand.
            5. Match the requested language exactly: clear English if ENGLISH, friendly natural Hinglish (Hindi written in Roman script mixed with English) if HINGLISH.
            6. End with a brief one-line reminder that insights are AI-generated guidance, not guaranteed financial advice.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    // Structured JSON schema for Receipt Scanning via Gemini Vision
    private val receiptSchema = Schema.obj(
        properties = mapOf(
            "amount" to Schema.double(description = "Total bill amount paid as a positive number"),
            "merchant" to Schema.string(description = "Store, restaurant, or payee name"),
            "category" to Schema.string(description = "Best matching expense category from the provided list"),
            "dateDdMmYyyy" to Schema.string(description = "Receipt date in DD/MM/YYYY format; empty string if unreadable"),
            "paymentMethod" to Schema.enumeration(
                values = listOf("UPI", "CASH", "DEBIT_CARD", "CREDIT_CARD", "BANK_TRANSFER"),
                description = "Detected payment method, defaulting to UPI if unclear",
            ),
            "notes" to Schema.string(description = "Short 1-line summary of items on the receipt"),
        ),
        optionalProperties = listOf("dateDdMmYyyy", "notes"),
    )

    private fun receiptModelConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = receiptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryReceiptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = receiptModelConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackReceiptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = receiptModelConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun scanReceipt(
        bitmap: Bitmap,
        availableCategories: List<String>,
    ): ScannedReceipt {
        val catList = availableCategories.joinToString(", ")
        val prompt = content {
            image(bitmap)
            text(
                """
                Extract expense transaction details from this receipt or UPI payment screenshot.
                Pick the closest category from: $catList.
                Return the exact final total amount paid (in numbers only). If a date is visible, format as DD/MM/YYYY.
                Do not invent details that are not visible; keep notes short and factual.
                """.trimIndent()
            )
        }
        val jsonText = runWithFallback(primaryReceiptModel, fallbackReceiptModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (jsonText.isBlank()) {
            throw IllegalStateException("AI could not read this receipt image. Please try a clearer photo.")
        }
        val obj = JSONObject(jsonText)
        val rawAmount = obj.optDouble("amount", 0.0)
        val merchant = obj.optString("merchant", "").trim()
        val rawCategory = obj.optString("category", "Other").trim()
        val matchedCat = availableCategories.firstOrNull { it.equals(rawCategory, ignoreCase = true) }
            ?: "Other"
        val dateStr = obj.optString("dateDdMmYyyy", "").trim()
            .takeIf { FormatUtils.parseIndianDate(it) != null }
            ?: FormatUtils.formatDate(System.currentTimeMillis())
        val payMethod = PaymentMethod.fromRaw(obj.optString("paymentMethod", "UPI"))
        val notes = obj.optString("notes", "").trim()

        return ScannedReceipt(
            amount = rawAmount.coerceAtLeast(0.0),
            merchant = merchant,
            category = matchedCat,
            dateDdMmYyyy = dateStr,
            paymentMethod = payMethod,
            notes = notes,
        )
    }

    fun buildFinancialContext(
        transactions: List<TransactionRecord>,
        budgets: List<BudgetRule>,
        goals: List<SavingsGoal>,
        monthlyTotalBudget: Double,
        currencyCode: String,
    ): String {
        if (transactions.isEmpty() && budgets.isEmpty() && goals.isEmpty()) {
            return "NO_USER_DATA: The user has not recorded any transactions, budgets, or savings goals yet."
        }
        val cal = Calendar.getInstance()
        val currentYear = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH)
        val prevCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH)
        val now = System.currentTimeMillis()
        val sevenDaysAgo = now - 7 * 86_400_000L
        val todayStart = FormatUtils.startOfDay(now)

        val currentMonthTx = transactions.filter { FormatUtils.isSameMonth(it.dateEpochMillis, currentYear, currentMonth) }
        val prevMonthTx = transactions.filter { FormatUtils.isSameMonth(it.dateEpochMillis, prevYear, prevMonth) }
        val todaySpend = transactions.filter { it.txType == TransactionType.EXPENSE && it.dateEpochMillis >= todayStart }.sumOf { it.amount }
        val weekSpend = transactions.filter { it.txType == TransactionType.EXPENSE && it.dateEpochMillis >= sevenDaysAgo }.sumOf { it.amount }

        val monthIncome = currentMonthTx.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
        val monthExpense = currentMonthTx.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
        val prevMonthExpense = prevMonthTx.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
        val totalIncomeAll = transactions.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpenseAll = transactions.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }

        val byCategory = currentMonthTx
            .filter { it.txType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }

        val byPayment = currentMonthTx
            .filter { it.txType == TransactionType.EXPENSE }
            .groupBy { it.payment.label }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val hasDemo = transactions.any { it.demoSeed } || budgets.any { it.demoSeed } || goals.any { it.demoSeed }

        return buildString {
            appendLine("=== USER FINANCIAL SNAPSHOT (Currency: $currencyCode) ===")
            if (hasDemo) appendLine("NOTE: Some or all entries below are explicitly labeled Demo Data.")
            appendLine("Month: ${FormatUtils.formatMonthYear(currentYear, currentMonth)}")
            appendLine("Overall Balance (All time): ${FormatUtils.formatMoney(totalIncomeAll - totalExpenseAll, currencyCode)}")
            appendLine("This Month Income: ${FormatUtils.formatMoney(monthIncome, currencyCode)}")
            appendLine("This Month Expenses: ${FormatUtils.formatMoney(monthExpense, currencyCode)}")
            appendLine("This Month Savings: ${FormatUtils.formatMoney(monthIncome - monthExpense, currencyCode)}")
            appendLine("Previous Month Expenses: ${FormatUtils.formatMoney(prevMonthExpense, currencyCode)}")
            appendLine("Today's Spending: ${FormatUtils.formatMoney(todaySpend, currencyCode)}")
            appendLine("Last 7 Days Spending: ${FormatUtils.formatMoney(weekSpend, currencyCode)}")
            appendLine("Monthly Total Budget: ${FormatUtils.formatMoney(monthlyTotalBudget, currencyCode)}")
            appendLine("\nCategory-wise Expense (This Month):")
            if (byCategory.isEmpty()) appendLine("- None")
            byCategory.forEach { (cat, sum) ->
                appendLine("- $cat: ${FormatUtils.formatMoney(sum, currencyCode)}")
            }
            appendLine("\nPayment Methods (This Month Expenses):")
            if (byPayment.isEmpty()) appendLine("- None")
            byPayment.forEach { (method, sum) ->
                appendLine("- $method: ${FormatUtils.formatMoney(sum, currencyCode)}")
            }
            appendLine("\nCategory Budgets:")
            if (budgets.isEmpty()) appendLine("- None configured")
            budgets.forEach { b ->
                val spent = byCategory.firstOrNull { it.key.equals(b.category, ignoreCase = true) }?.value ?: 0.0
                appendLine("- ${b.category}: Spent ${FormatUtils.formatMoney(spent, currencyCode)} / Limit ${FormatUtils.formatMoney(b.monthlyLimit, currencyCode)}")
            }
            appendLine("\nSavings Goals:")
            if (goals.isEmpty()) appendLine("- None configured")
            goals.forEach { g ->
                appendLine("- ${g.name}: Saved ${FormatUtils.formatMoney(g.savedAmount, currencyCode)} / Target ${FormatUtils.formatMoney(g.targetAmount, currencyCode)} (Due ${FormatUtils.formatDate(g.targetDateEpochMillis)})")
            }
            appendLine("\nRecent Transactions (up to 25):")
            transactions.take(25).forEach { tx ->
                appendLine("- ${FormatUtils.formatDate(tx.dateEpochMillis)} | ${tx.type} | ${tx.category} | ${FormatUtils.formatMoney(tx.amount, currencyCode)} | ${tx.payment.label} | ${tx.merchant.ifBlank { "—" }}${if (tx.notes.isNotBlank()) " (${tx.notes})" else ""}")
            }
        }
    }

    fun streamAnswer(
        question: String,
        financialContext: String,
        language: AiLanguage,
        history: List<AiMessage>,
        attachment: Bitmap? = null,
    ): Flow<String> = flow {
        val chatHistory = history.takeLast(8).map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.content)
            }
        }
        val composedPromptText = """
            Reply Language: ${language.name}

            $financialContext

            User Question: $question
        """.trimIndent()

        val messageContent = if (attachment != null) {
            content {
                image(attachment)
                text(composedPromptText)
            }
        } else {
            content {
                text(composedPromptText)
            }
        }

        suspend fun streamFrom(model: GenerativeModel): String {
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(messageContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            return buffer.toString()
        }

        val usedFallback = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                streamFrom(primaryModel)
            }
            false
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to gemini-3.5-flash-lite", e)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary AI model hit transient error; failing over", e)
            true
        }

        if (usedFallback) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamFrom(fallbackModel)
            }
        }
    }
}
