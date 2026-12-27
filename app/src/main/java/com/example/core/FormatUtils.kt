package com.example.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object FormatUtils {
    private val indianDateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
    private val shortDateFormat = SimpleDateFormat("dd MMM", Locale.ENGLISH)
    private val monthYearFormat = SimpleDateFormat("MMM yyyy", Locale.ENGLISH)
    private val dayOfWeekFormat = SimpleDateFormat("EEE", Locale.ENGLISH)

    fun currencySymbol(code: String): String = when (code.uppercase(Locale.ENGLISH)) {
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        else -> "₹"
    }

    /** Formats a number using Indian numbering system (12,34,567) for INR or standard grouping otherwise. */
    fun formatMoney(
        amount: Double,
        currencyCode: String = "INR",
        showDecimals: Boolean = false,
        showSign: Boolean = false,
    ): String {
        val symbol = currencySymbol(currencyCode)
        val absVal = abs(amount)
        val prefix = when {
            amount < 0 -> "-"
            showSign && amount > 0 -> "+"
            else -> ""
        }
        val formattedNumber = if (currencyCode.equals("INR", ignoreCase = true)) {
            formatIndianNumber(absVal, showDecimals)
        } else {
            val pattern = if (showDecimals) "#,##0.00" else "#,##0"
            DecimalFormat(pattern).format(absVal)
        }
        return "$prefix$symbol$formattedNumber"
    }

    fun formatCompactMoney(amount: Double, currencyCode: String = "INR"): String {
        val symbol = currencySymbol(currencyCode)
        val absVal = abs(amount)
        val sign = if (amount < 0) "-" else ""
        return if (currencyCode.equals("INR", ignoreCase = true)) {
            when {
                absVal >= 10_000_000 -> String.format(Locale.ENGLISH, "%s%s%.1fCr", sign, symbol, absVal / 10_000_000)
                absVal >= 100_000 -> String.format(Locale.ENGLISH, "%s%s%.1fL", sign, symbol, absVal / 100_000)
                absVal >= 1_000 -> String.format(Locale.ENGLISH, "%s%s%.1fk", sign, symbol, absVal / 1_000)
                else -> String.format(Locale.ENGLISH, "%s%s%.0f", sign, symbol, absVal)
            }
        } else {
            when {
                absVal >= 1_000_000 -> String.format(Locale.ENGLISH, "%s%s%.1fM", sign, symbol, absVal / 1_000_000)
                absVal >= 1_000 -> String.format(Locale.ENGLISH, "%s%s%.1fk", sign, symbol, absVal / 1_000)
                else -> String.format(Locale.ENGLISH, "%s%s%.0f", sign, symbol, absVal)
            }
        }
    }

    private fun formatIndianNumber(value: Double, showDecimals: Boolean): String {
        val rounded = if (showDecimals) {
            String.format(Locale.ENGLISH, "%.2f", value)
        } else {
            String.format(Locale.ENGLISH, "%.0f", value)
        }
        val parts = rounded.split(".")
        val intPart = parts[0]
        val grouped = if (intPart.length <= 3) {
            intPart
        } else {
            val lastThree = intPart.takeLast(3)
            val rest = intPart.dropLast(3)
            val restGrouped = rest.reversed().chunked(2).joinToString(",").reversed()
            "$restGrouped,$lastThree"
        }
        return if (parts.size > 1) "$grouped.${parts[1]}" else grouped
    }

    fun formatDate(epochMillis: Long): String = indianDateFormat.format(Date(epochMillis))

    fun formatShortDate(epochMillis: Long): String = shortDateFormat.format(Date(epochMillis))

    fun formatMonthYear(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return monthYearFormat.format(cal.time)
    }

    fun formatDayOfWeek(epochMillis: Long): String = dayOfWeekFormat.format(Date(epochMillis))

    fun parseIndianDate(text: String): Long? {
        return try {
            indianDateFormat.isLenient = false
            indianDateFormat.parse(text.trim())?.time
        } catch (_: Exception) {
            null
        }
    }

    fun startOfDay(epochMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun isSameMonth(epochMillis: Long, year: Int, monthZeroBased: Int): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == monthZeroBased
    }

    fun isSameYear(epochMillis: Long, year: Int): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return cal.get(Calendar.YEAR) == year
    }
}

object CategoryVisuals {
    val defaultCategories = listOf(
        "Food", "Groceries", "Shopping", "Travel", "Bills", "Rent",
        "Health", "Education", "Entertainment", "Salary", "Other"
    )

    val expenseDefaultCategories = listOf(
        "Food", "Groceries", "Shopping", "Travel", "Bills", "Rent",
        "Health", "Education", "Entertainment", "Other"
    )

    val incomeDefaultCategories = listOf(
        "Salary", "Other"
    )

    fun iconFor(category: String): ImageVector = when (category.lowercase(Locale.ENGLISH)) {
        "food" -> Icons.Rounded.Restaurant
        "groceries" -> Icons.Rounded.LocalGroceryStore
        "shopping" -> Icons.Rounded.ShoppingBag
        "travel" -> Icons.Rounded.DirectionsCar
        "bills" -> Icons.Rounded.ReceiptLong
        "rent" -> Icons.Rounded.Home
        "health" -> Icons.Rounded.HealthAndSafety
        "education" -> Icons.Rounded.School
        "entertainment" -> Icons.Rounded.Movie
        "salary" -> Icons.Rounded.AccountBalance
        "upi" -> Icons.Rounded.Payments
        "credit card" -> Icons.Rounded.CreditCard
        else -> Icons.Rounded.Category
    }

    fun colorFor(category: String, customHex: String? = null): Color {
        if (!customHex.isNullOrBlank()) {
            try {
                return Color(android.graphics.Color.parseColor(customHex))
            } catch (_: Exception) {
                // Fallback to palette
            }
        }
        return when (category.lowercase(Locale.ENGLISH)) {
            "food" -> Color(0xFFF97316)
            "groceries" -> Color(0xFF10B981)
            "shopping" -> Color(0xFFEC4899)
            "travel" -> Color(0xFF0EA5E9)
            "bills" -> Color(0xFFF59E0B)
            "rent" -> Color(0xFF6366F1)
            "health" -> Color(0xFFEF4444)
            "education" -> Color(0xFF8B5CF6)
            "entertainment" -> Color(0xFF14B8A6)
            "salary" -> Color(0xFF22C55E)
            else -> Color(0xFF64748B)
        }
    }
}
