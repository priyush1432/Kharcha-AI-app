package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.data.model.BudgetRule
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FintechCard
import com.example.ui.components.MonthSwitcherBar
import com.example.ui.theme.LocalFintechColors
import com.example.ui.theme.MoneyLargeStyle
import com.example.ui.theme.MoneySmallStyle
import com.example.viewmodel.BudgetAlertLevel
import com.example.viewmodel.BudgetStatus
import com.example.viewmodel.UpcomingRecurringItem
import kotlin.math.roundToInt

@Composable
fun BudgetsScreen(
    profile: UserProfile?,
    transactions: List<TransactionRecord>,
    budgetStatuses: List<BudgetStatus>,
    upcomingRecurring: List<UpcomingRecurringItem>,
    selectedYear: Int,
    selectedMonth: Int,
    canGoNextMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onLogDueRecurring: (UpcomingRecurringItem) -> Unit,
    allExpenseCategories: List<String>,
    onSaveMonthlyBudget: (Double) -> Unit,
    onSaveCategoryBudget: (existingId: String?, category: String, limit: Double, threshold: Long) -> Unit,
    onDeleteBudget: (String) -> Unit,
) {
    val fintech = LocalFintechColors.current
    val currencyCode = profile?.currencyCode ?: "INR"
    val currencySymbol = FormatUtils.currencySymbol(currencyCode)
    val monthlyBudgetLimit = profile?.monthlyTotalBudget ?: 40000.0

    val monthSpent = remember(transactions, selectedYear, selectedMonth) {
        transactions
            .filter {
                it.txType == TransactionType.EXPENSE &&
                    FormatUtils.isSameMonth(it.dateEpochMillis, selectedYear, selectedMonth)
            }
            .sumOf { it.amount }
    }
    val totalPct = if (monthlyBudgetLimit > 0.0) (monthSpent / monthlyBudgetLimit) * 100.0 else 0.0
    val totalLevel = when {
        totalPct > 100.0 -> BudgetAlertLevel.EXCEEDED
        totalPct >= 80.0 -> BudgetAlertLevel.WARNING
        else -> BudgetAlertLevel.SAFE
    }
    val totalColor = when (totalLevel) {
        BudgetAlertLevel.EXCEEDED -> fintech.expense
        BudgetAlertLevel.WARNING -> fintech.warning
        BudgetAlertLevel.SAFE -> fintech.income
    }

    val alertItems = budgetStatuses.filter { it.alertLevel != BudgetAlertLevel.SAFE }

    var showTotalBudgetDialog by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<BudgetRule?>(null) }
    var showCategoryBudgetDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            MonthSwitcherBar(
                year = selectedYear,
                monthZeroBased = selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                canGoNext = canGoNextMonth,
            )
        }

        if (alertItems.isNotEmpty() && (profile?.budgetAlertsEnabled != false)) {
            item {
                val hasOver = alertItems.any { it.alertLevel == BudgetAlertLevel.EXCEEDED }
                val bg = if (hasOver) fintech.expenseContainer else fintech.warningContainer
                val fg = if (hasOver) fintech.expense else fintech.warning
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = bg,
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = "Budget alert",
                            tint = fg,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (hasOver) "Budget Limit Exceeded!" else "Approaching Budget Limit",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = fg,
                            )
                            Text(
                                text = alertItems.joinToString(" • ") {
                                    "${it.rule.category}: ${it.percentUsed.roundToInt()}%"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = fg,
                            )
                        }
                    }
                }
            }
        }

        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Monthly Total Budget",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = { showTotalBudgetDialog = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit monthly budget")
                    }
                }
                Text(
                    text = FormatUtils.formatMoney(monthlyBudgetLimit, currencyCode),
                    style = MoneyLargeStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (totalPct / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = totalColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(FormatUtils.formatMoney(monthSpent, currencyCode), style = MoneySmallStyle, color = totalColor)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Used", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${totalPct.roundToInt()}%", style = MoneySmallStyle, color = totalColor)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val rem = monthlyBudgetLimit - monthSpent
                        Text(
                            if (rem >= 0) "Remaining" else "Over by",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(FormatUtils.formatMoney(kotlin.math.abs(rem), currencyCode), style = MoneySmallStyle)
                    }
                }
            }
        }

        // Upcoming Recurring Bills & EMIs Schedule
        if (upcomingRecurring.isNotEmpty()) {
            item {
                FintechCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.EventRepeat,
                            contentDescription = "Upcoming recurring bills",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Recurring Bills & EMIs",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        upcomingRecurring.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = item.source.merchant.ifBlank { item.source.category },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        if (item.isDueNow) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "DUE",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = fintech.warning,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(fintech.warningContainer)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${item.source.recurrence.label} • Next: ${FormatUtils.formatDate(item.nextDueEpochMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = FormatUtils.formatMoney(item.source.amount, currencyCode),
                                    style = MoneySmallStyle,
                                    color = if (item.source.txType == TransactionType.INCOME) fintech.income else fintech.expense,
                                )
                                Spacer(Modifier.width(6.dp))
                                TextButton(onClick = { onLogDueRecurring(item) }) {
                                    Text("Log", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Category Budgets",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedButton(
                    onClick = {
                        editingBudget = null
                        showCategoryBudgetDialog = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("add_budget_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add budget", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Set Budget")
                }
            }
        }

        if (budgetStatuses.isEmpty()) {
            item {
                FintechCard {
                    EmptyStatePanel(
                        icon = Icons.Rounded.PieChart,
                        title = "No category budgets configured",
                        subtitle = "Set monthly limits for Food, Travel, Groceries, or Shopping to get color-coded alerts.",
                        actionLabel = "Add First Budget",
                        onAction = {
                            editingBudget = null
                            showCategoryBudgetDialog = true
                        },
                    )
                }
            }
        } else {
            items(budgetStatuses, key = { it.rule.id }) { status ->
                val color = when (status.alertLevel) {
                    BudgetAlertLevel.EXCEEDED -> fintech.expense
                    BudgetAlertLevel.WARNING -> fintech.warning
                    BudgetAlertLevel.SAFE -> fintech.income
                }
                val bgTint = when (status.alertLevel) {
                    BudgetAlertLevel.EXCEEDED -> fintech.expenseContainer
                    BudgetAlertLevel.WARNING -> fintech.warningContainer
                    BudgetAlertLevel.SAFE -> fintech.incomeContainer
                }
                val statusLabel = when (status.alertLevel) {
                    BudgetAlertLevel.EXCEEDED -> "Overspent"
                    BudgetAlertLevel.WARNING -> "Near limit"
                    BudgetAlertLevel.SAFE -> "On track"
                }
                val statusIcon = when (status.alertLevel) {
                    BudgetAlertLevel.EXCEEDED -> Icons.Rounded.Warning
                    BudgetAlertLevel.WARNING -> Icons.Rounded.NotificationsActive
                    BudgetAlertLevel.SAFE -> Icons.Rounded.CheckCircle
                }

                FintechCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = status.rule.category,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bgTint)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(statusIcon, contentDescription = statusLabel, tint = color, modifier = Modifier.size(12.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = color,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Alert at ${status.rule.alertThresholdPercent}% used",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = {
                            editingBudget = status.rule
                            showCategoryBudgetDialog = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit ${status.rule.category} budget", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteBudget(status.rule.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${status.rule.category} budget", tint = fintech.expense, modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (status.percentUsed / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${FormatUtils.formatMoney(status.spent, currencyCode)} of ${FormatUtils.formatMoney(status.rule.monthlyLimit, currencyCode)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (status.remaining >= 0) {
                                "${FormatUtils.formatMoney(status.remaining, currencyCode)} left (${status.percentUsed.roundToInt()}%)"
                            } else {
                                "Over by ${FormatUtils.formatMoney(kotlin.math.abs(status.remaining), currencyCode)} (${status.percentUsed.roundToInt()}%)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = color,
                        )
                    }
                }
            }
        }
    }

    if (showTotalBudgetDialog) {
        var limitText by remember { mutableStateOf(monthlyBudgetLimit.toLong().toString()) }
        AlertDialog(
            onDismissRequest = { showTotalBudgetDialog = false },
            title = { Text("Monthly Total Budget") },
            text = {
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Limit ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val v = limitText.toDoubleOrNull()
                    if (v != null && v >= 0.0) {
                        onSaveMonthlyBudget(v)
                        showTotalBudgetDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTotalBudgetDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showCategoryBudgetDialog) {
        CategoryBudgetDialog(
            existing = editingBudget,
            categories = allExpenseCategories,
            currencySymbol = currencySymbol,
            onDismiss = { showCategoryBudgetDialog = false },
            onSave = { cat, limit, threshold ->
                onSaveCategoryBudget(editingBudget?.id, cat, limit, threshold)
                showCategoryBudgetDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryBudgetDialog(
    existing: BudgetRule?,
    categories: List<String>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (String, Double, Long) -> Unit,
) {
    var category by remember { mutableStateOf(existing?.category ?: categories.firstOrNull() ?: "Food") }
    var limitText by remember { mutableStateOf(existing?.monthlyLimit?.toLong()?.toString() ?: "7000") }
    var threshold by remember { mutableFloatStateOf((existing?.alertThresholdPercent ?: 80L).toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Set Category Budget" else "Edit Budget") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.take(10).forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
                        )
                    }
                }
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Monthly Limit ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column {
                    Text(
                        text = "Alert threshold: ${threshold.roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        value = threshold,
                        onValueChange = { threshold = it },
                        valueRange = 50f..100f,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val v = limitText.toDoubleOrNull()
                if (v != null && v > 0.0) onSave(category, v, threshold.roundToInt().toLong())
            }) { Text("Save Budget") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
