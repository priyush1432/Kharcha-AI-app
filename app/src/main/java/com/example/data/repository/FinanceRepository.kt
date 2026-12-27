package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AiMessage
import com.example.data.model.BudgetRule
import com.example.data.model.CustomCategory
import com.example.data.model.GoalContribution
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionRecord
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar

class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your finances.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun txCol(uid: String) = userDoc(uid).collection("transactions")
    private fun budgetCol(uid: String) = userDoc(uid).collection("budgets")
    private fun categoryCol(uid: String) = userDoc(uid).collection("categories")
    private fun goalCol(uid: String) = userDoc(uid).collection("goals")
    private fun aiCol(uid: String) = userDoc(uid).collection("ai_messages")

    private fun <T> Flow<T>.handleStreamError(uid: String, op: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    // --- Real-time observations ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleStreamError(userId, OperationType.GET, path)
        )
    }

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow {
        val path = "users/$userId/transactions"
        emitAll(
            txCol(userId)
                .orderBy("dateEpochMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleStreamError(userId, OperationType.LIST, path)
        )
    }

    fun observeBudgets(userId: String): Flow<List<BudgetRule>> = flow {
        val path = "users/$userId/budgets"
        emitAll(
            budgetCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BudgetRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.category.lowercase() }
                }
                .handleStreamError(userId, OperationType.LIST, path)
        )
    }

    fun observeCustomCategories(userId: String): Flow<List<CustomCategory>> = flow {
        val path = "users/$userId/categories"
        emitAll(
            categoryCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .handleStreamError(userId, OperationType.LIST, path)
        )
    }

    fun observeGoals(userId: String): Flow<List<SavingsGoal>> = flow {
        val path = "users/$userId/goals"
        emitAll(
            goalCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SavingsGoal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.targetDateEpochMillis }
                }
                .handleStreamError(userId, OperationType.LIST, path)
        )
    }

    fun observeContributions(userId: String, goalId: String): Flow<List<GoalContribution>> = flow {
        val path = "users/$userId/goals/$goalId/contributions"
        emitAll(
            goalCol(userId).document(goalId).collection("contributions")
                .orderBy("contributedAtEpochMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GoalContribution::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleStreamError(userId, OperationType.LIST, path)
        )
    }

    fun observeAiMessages(userId: String): Flow<List<AiMessage>> = flow {
        val path = "users/$userId/ai_messages"
        emitAll(
            aiCol(userId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AiMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleStreamError(userId, OperationType.LIST, path)
        )
    }

    // --- Profile CRUD ---

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val cleanName = displayName.trim().ifBlank { "KHARCHXAI User" }.take(80)
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", cleanName)
                    if (!email.isNullOrBlank()) put("email", email.trim().take(160))
                    put("currencyCode", "INR")
                    put("monthlyTotalBudget", 40000.0)
                    put("budgetAlertsEnabled", true)
                    put("preferredLanguage", "ENGLISH")
                    put("demoDataLoaded", false)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String? = null,
        currencyCode: String? = null,
        monthlyTotalBudget: Double? = null,
        budgetAlertsEnabled: Boolean? = null,
        preferredLanguage: String? = null,
        demoDataLoaded: Boolean? = null,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val updates = buildMap<String, Any> {
                displayName?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let { put("displayName", it) }
                currencyCode?.takeIf { it in listOf("INR", "USD", "EUR", "GBP") }?.let { put("currencyCode", it) }
                monthlyTotalBudget?.let {
                    require(it >= 0.0 && it <= 1_000_000_000.0) { "Invalid monthly budget" }
                    put("monthlyTotalBudget", it)
                }
                budgetAlertsEnabled?.let { put("budgetAlertsEnabled", it) }
                preferredLanguage?.takeIf { it in listOf("ENGLISH", "HINGLISH") }?.let { put("preferredLanguage", it) }
                demoDataLoaded?.let { put("demoDataLoaded", it) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Transaction CRUD ---

    suspend fun addTransaction(
        amount: Double,
        type: String,
        category: String,
        dateEpochMillis: Long,
        paymentMethod: String,
        merchant: String,
        notes: String,
        recurring: Boolean,
        recurringFrequency: String,
        receiptUri: String? = null,
        demoSeed: Boolean = false,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            require(amount > 0.0 && amount <= 1_000_000_000.0) { "Amount must be greater than zero." }
            val cleanCategory = category.trim().take(40)
            require(cleanCategory.isNotEmpty()) { "Category is required." }
            val ref = txCol(uid).document()
            path = ref.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("amount", amount)
                put("type", if (type == "INCOME") "INCOME" else "EXPENSE")
                put("category", cleanCategory)
                put("dateEpochMillis", dateEpochMillis.coerceIn(0L, 4_102_444_800_000L))
                put("paymentMethod", paymentMethod)
                put("merchant", merchant.trim().take(100))
                put("notes", notes.trim().take(500))
                put("recurring", recurring)
                put("recurringFrequency", if (recurring) recurringFrequency.ifBlank { "MONTHLY" } else "NONE")
                if (!receiptUri.isNullOrBlank()) put("receiptUri", receiptUri.trim().take(500))
                put("demoSeed", demoSeed)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(
        txId: String,
        amount: Double,
        type: String,
        category: String,
        dateEpochMillis: Long,
        paymentMethod: String,
        merchant: String,
        notes: String,
        recurring: Boolean,
        recurringFrequency: String,
        receiptUri: String? = null,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$txId"
        return try {
            val uid = requireUserId()
            require(txId.isNotBlank()) { "Transaction ID missing." }
            require(amount > 0.0 && amount <= 1_000_000_000.0) { "Amount must be greater than zero." }
            val cleanCategory = category.trim().take(40)
            require(cleanCategory.isNotEmpty()) { "Category is required." }
            val ref = txCol(uid).document(txId)
            path = ref.path
            val updates = buildMap<String, Any> {
                put("amount", amount)
                put("type", if (type == "INCOME") "INCOME" else "EXPENSE")
                put("category", cleanCategory)
                put("dateEpochMillis", dateEpochMillis.coerceIn(0L, 4_102_444_800_000L))
                put("paymentMethod", paymentMethod)
                put("merchant", merchant.trim().take(100))
                put("notes", notes.trim().take(500))
                put("recurring", recurring)
                put("recurringFrequency", if (recurring) recurringFrequency.ifBlank { "MONTHLY" } else "NONE")
                if (!receiptUri.isNullOrBlank()) put("receiptUri", receiptUri.trim().take(500))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(txId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$txId"
        return try {
            val uid = requireUserId()
            val ref = txCol(uid).document(txId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Budgets CRUD ---

    suspend fun saveBudget(
        existingId: String?,
        category: String,
        monthlyLimit: Double,
        alertThresholdPercent: Long,
        demoSeed: Boolean = false,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/budgets"
        return try {
            val uid = requireUserId()
            val cleanCategory = category.trim().take(40)
            require(cleanCategory.isNotEmpty()) { "Category is required." }
            require(monthlyLimit > 0.0 && monthlyLimit <= 1_000_000_000.0) { "Limit must be positive." }
            val safeThreshold = alertThresholdPercent.coerceIn(50L, 100L)

            if (!existingId.isNullOrBlank()) {
                val ref = budgetCol(uid).document(existingId)
                path = ref.path
                ref.update(
                    mapOf(
                        "category" to cleanCategory,
                        "monthlyLimit" to monthlyLimit,
                        "alertThresholdPercent" to safeThreshold,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val ref = budgetCol(uid).document()
                path = ref.path
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "category" to cleanCategory,
                        "monthlyLimit" to monthlyLimit,
                        "alertThresholdPercent" to safeThreshold,
                        "demoSeed" to demoSeed,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(budgetId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/budgets/$budgetId"
        return try {
            val uid = requireUserId()
            val ref = budgetCol(uid).document(budgetId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Custom Categories ---

    suspend fun addCustomCategory(name: String, type: String, colorHex: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/categories"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(32)
            require(cleanName.isNotEmpty()) { "Category name is required." }
            val safeType = if (type in listOf("EXPENSE", "INCOME", "BOTH")) type else "EXPENSE"
            val safeHex = if (Regex("^#[0-9a-fA-F]{6,8}$").matches(colorHex)) colorHex else "#10B981"
            val ref = categoryCol(uid).document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "type" to safeType,
                    "colorHex" to safeHex,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomCategory(categoryId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/categories/$categoryId"
        return try {
            val uid = requireUserId()
            val ref = categoryCol(uid).document(categoryId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Savings Goals & Contributions ---

    suspend fun addGoal(
        name: String,
        targetAmount: Double,
        initialSaved: Double,
        targetDateEpochMillis: Long,
        notes: String,
        demoSeed: Boolean = false,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/goals"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Goal name is required." }
            require(targetAmount > 0.0 && targetAmount <= 1_000_000_000.0) { "Target amount must be positive." }
            val ref = goalCol(uid).document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "targetAmount" to targetAmount,
                    "savedAmount" to initialSaved.coerceIn(0.0, 1_000_000_000.0),
                    "targetDateEpochMillis" to targetDateEpochMillis.coerceIn(0L, 4_102_444_800_000L),
                    "notes" to notes.trim().take(400),
                    "demoSeed" to demoSeed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addContribution(
        goalId: String,
        amount: Double,
        note: String,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/goals/$goalId"
        return try {
            val uid = requireUserId()
            require(goalId.isNotBlank()) { "Goal ID missing." }
            require(amount > 0.0 && amount <= 1_000_000_000.0) { "Contribution must be positive." }
            val goalRef = goalCol(uid).document(goalId)
            val contribRef = goalRef.collection("contributions").document()
            path = contribRef.path
            val batch = db.batch()
            batch.set(
                contribRef,
                mapOf(
                    "userId" to uid,
                    "goalId" to goalId,
                    "amount" to amount,
                    "note" to note.trim().take(200),
                    "contributedAtEpochMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                goalRef,
                mapOf(
                    "savedAmount" to FieldValue.increment(amount),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGoal(goalId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/goals/$goalId"
        return try {
            val uid = requireUserId()
            val goalRef = goalCol(uid).document(goalId)
            path = goalRef.path
            val contribs = goalRef.collection("contributions").get().await()
            val batch = db.batch()
            contribs.documents.forEach { batch.delete(it.reference) }
            batch.delete(goalRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- AI Messages ---

    suspend fun saveAiMessage(role: String, content: String, language: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/ai_messages"
        return try {
            val uid = requireUserId()
            val ref = aiCol(uid).document()
            path = ref.path
            val safeContent = content.trim().take(16000)
            if (safeContent.isEmpty()) return Result.success(Unit)
            ref.set(
                mapOf(
                    "userId" to uid,
                    "role" to if (role == "model") "model" else "user",
                    "content" to safeContent,
                    "language" to if (language == "HINGLISH") "HINGLISH" else "ENGLISH",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAiHistory(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/ai_messages"
        return try {
            val uid = requireUserId()
            val snap = aiCol(uid).get().await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Explicitly Labeled Demo Data Seeder / Remover ---

    suspend fun loadLabeledDemoData(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cal = Calendar.getInstance()
            val now = System.currentTimeMillis()
            fun daysAgo(days: Int): Long = now - days * 86_400_000L

            val batch = db.batch()

            val demoTx = listOf(
                Triple(75000.0, "INCOME", "Salary") to Triple("BANK_TRANSFER", "TechCorp India Pvt Ltd", "Monthly salary credit (Demo)"),
                Triple(18000.0, "EXPENSE", "Rent") to Triple("BANK_TRANSFER", "Prestige Residency", "Monthly apartment rent (Demo)"),
                Triple(3200.0, "EXPENSE", "Food") to Triple("UPI", "Swiggy", "Weekend dinners & coffee (Demo)"),
                Triple(2850.0, "EXPENSE", "Food") to Triple("UPI", "Zomato", "Weekday lunches (Demo)"),
                Triple(2450.0, "EXPENSE", "Food") to Triple("CREDIT_CARD", "Blue Tokai & Third Wave", "Cafe hangouts (Demo)"),
                Triple(4100.0, "EXPENSE", "Groceries") to Triple("UPI", "Blinkit", "Vegetables, milk, pantry (Demo)"),
                Triple(2300.0, "EXPENSE", "Groceries") to Triple("DEBIT_CARD", "DMart Ready", "Monthly staples (Demo)"),
                Triple(1850.0, "EXPENSE", "Travel") to Triple("UPI", "Uber & Metro", "Office commute & airport drop (Demo)"),
                Triple(2600.0, "EXPENSE", "Bills") to Triple("UPI", "BESCOM & JioFiber", "Electricity & broadband (Demo)"),
                Triple(3499.0, "EXPENSE", "Shopping") to Triple("CREDIT_CARD", "Myntra", "Workwear shirt & shoes (Demo)"),
                Triple(899.0, "EXPENSE", "Entertainment") to Triple("CREDIT_CARD", "BookMyShow & OTT", "Movie tickets & streaming (Demo)"),
                Triple(1200.0, "EXPENSE", "Health") to Triple("CASH", "Apollo Pharmacy", "Vitamins & checkup (Demo)"),
                Triple(12000.0, "INCOME", "Other") to Triple("UPI", "Freelance Design", "UI sprint payout (Demo)"),
            )

            demoTx.forEachIndexed { idx, (left, right) ->
                val ref = txCol(uid).document()
                val dayOffset = (idx * 2).coerceAtMost(24)
                val isRecurring = left.third in listOf("Salary", "Rent", "Bills")
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "amount" to left.first,
                        "type" to left.second,
                        "category" to left.third,
                        "dateEpochMillis" to daysAgo(dayOffset),
                        "paymentMethod" to right.first,
                        "merchant" to right.second,
                        "notes" to right.third,
                        "recurring" to isRecurring,
                        "recurringFrequency" to if (isRecurring) "MONTHLY" else "NONE",
                        "demoSeed" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            // Previous month demo items for monthly comparison chart
            val prevMonthCal = Calendar.getInstance().apply {
                add(Calendar.MONTH, -1)
                set(Calendar.DAY_OF_MONTH, 15)
            }
            val prevMillis = prevMonthCal.timeInMillis
            val prevItems = listOf(
                Triple(72000.0, "INCOME", "Salary") to "TechCorp India Pvt Ltd",
                Triple(18000.0, "EXPENSE", "Rent") to "Prestige Residency",
                Triple(5900.0, "EXPENSE", "Food") to "Swiggy & Cafes",
                Triple(5200.0, "EXPENSE", "Groceries") to "BigBasket",
                Triple(3100.0, "EXPENSE", "Travel") to "Uber India",
                Triple(2900.0, "EXPENSE", "Bills") to "Utilities",
            )
            prevItems.forEachIndexed { idx, (left, merchant) ->
                val ref = txCol(uid).document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "amount" to left.first,
                        "type" to left.second,
                        "category" to left.third,
                        "dateEpochMillis" to (prevMillis - idx * 86_400_000L),
                        "paymentMethod" to "UPI",
                        "merchant" to merchant,
                        "notes" to "Previous month entry (Demo)",
                        "recurring" to false,
                        "recurringFrequency" to "NONE",
                        "demoSeed" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            // Demo Budgets demonstrating Red (Food overspend), Orange (Groceries near limit), Green (Travel under budget)
            val demoBudgets = listOf(
                Triple("Food", 7000.0, 80L),
                Triple("Groceries", 7500.0, 80L),
                Triple("Travel", 5000.0, 80L),
                Triple("Shopping", 4000.0, 80L),
                Triple("Bills", 4000.0, 80L),
            )
            demoBudgets.forEach { (cat, limit, threshold) ->
                batch.set(
                    budgetCol(uid).document(),
                    mapOf(
                        "userId" to uid,
                        "category" to cat,
                        "monthlyLimit" to limit,
                        "alertThresholdPercent" to threshold,
                        "demoSeed" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            // Demo Savings Goals
            val threeMonthsOut = Calendar.getInstance().apply { add(Calendar.MONTH, 3) }.timeInMillis
            val sixMonthsOut = Calendar.getInstance().apply { add(Calendar.MONTH, 6) }.timeInMillis
            val demoGoals = listOf(
                Triple("Emergency Fund", 150000.0, 68000.0) to Pair(sixMonthsOut, "6 months living expenses (Demo)"),
                Triple("Goa Trip", 35000.0, 19500.0) to Pair(threeMonthsOut, "Flights & stay (Demo)"),
            )
            demoGoals.forEach { (left, right) ->
                batch.set(
                    goalCol(uid).document(),
                    mapOf(
                        "userId" to uid,
                        "name" to left.first,
                        "targetAmount" to left.second,
                        "savedAmount" to left.third,
                        "targetDateEpochMillis" to right.first,
                        "notes" to right.second,
                        "demoSeed" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            batch.update(
                userDoc(uid),
                mapOf(
                    "monthlyTotalBudget" to 45000.0,
                    "demoDataLoaded" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearDemoData(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val txSnap = txCol(uid).whereEqualTo("demoSeed", true).get().await()
            val bSnap = budgetCol(uid).whereEqualTo("demoSeed", true).get().await()
            val gSnap = goalCol(uid).whereEqualTo("demoSeed", true).get().await()

            val batch = db.batch()
            txSnap.documents.forEach { batch.delete(it.reference) }
            bSnap.documents.forEach { batch.delete(it.reference) }
            gSnap.documents.forEach { batch.delete(it.reference) }
            batch.update(
                userDoc(uid),
                mapOf(
                    "demoDataLoaded" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Full Account Data Deletion ---

    suspend fun deleteAllUserData(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cols = listOf(txCol(uid), budgetCol(uid), categoryCol(uid), aiCol(uid))
            for (col in cols) {
                val snap = col.get().await()
                if (!snap.isEmpty) {
                    val batch = db.batch()
                    snap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            val goalsSnap = goalCol(uid).get().await()
            for (goalDoc in goalsSnap.documents) {
                val contribs = goalDoc.reference.collection("contributions").get().await()
                val batch = db.batch()
                contribs.documents.forEach { batch.delete(it.reference) }
                batch.delete(goalDoc.reference)
                batch.commit().await()
            }
            userDoc(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
