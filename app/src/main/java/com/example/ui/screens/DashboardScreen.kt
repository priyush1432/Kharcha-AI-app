package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CategoryVisuals
import com.example.core.FormatUtils
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.ui.components.BarComparisonPoint
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.ChartLegendItem
import com.example.ui.components.DemoDataBanner
import com.example.ui.components.DonutSlice
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FintechCard
import com.example.ui.components.MonthSwitcherBar
import com.example.ui.components.PairedBarChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.TransactionRowItem
import com.example.ui.components.TrendLineChart
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalFintechColors
import com.example.ui.theme.MoneyLargeStyle
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.MoneySmallStyle
import com.example.viewmodel.BudgetAlertLevel
import com.example.viewmodel.BudgetStatus
import com.example.viewmodel.UpcomingRecurringItem
import java.util.Calendar

@Composable
fun DashboardScreen(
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
    onQuickAdd: (TransactionType) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onLoadDemoData: () -> Unit,
    onClearDemoData: () -> Unit,
    onNavigateTransactions: () -> Unit,
    onNavigateBudgets: () -> Unit,
    onNavigateAnalytics: () -> Unit,
    onNavigateAi: () -> Unit,
    onNavigateGoals: () -> Unit,
) {
    val fintech = LocalFintechColors.current
    val currencyCode = profile?.currencyCode ?: "INR"

    val monthTx = remember(transactions, selectedYear, selectedMonth) {
        transactions.filter { FormatUtils.isSameMonth(it.dateEpochMillis, selectedYear, selectedMonth) }
    }
    val totalIncome = remember(transactions) {
        transactions.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
    }
    val totalExpense = remember(transactions) {
        transactions.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
    }
    val totalBalance = totalIncome - totalExpense

    val monthIncome = remember(monthTx) {
        monthTx.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
    }
    val monthExpense = remember(monthTx) {
        monthTx.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
    }
    val monthSavings = monthIncome - monthExpense

    val todayStart = FormatUtils.startOfDay(System.currentTimeMillis())
    val todaySpend = remember(transactions, todayStart) {
        transactions.filter { it.txType == TransactionType.EXPENSE && it.dateEpochMillis >= todayStart }.sumOf { it.amount }
    }
    val hasDemoData = remember(transactions) { transactions.any { it.demoSeed } }
    val dueNowItems = remember(upcomingRecurring) { upcomingRecurring.filter { it.isDueNow } }

    var spendWindow by remember { mutableStateOf("Daily") }

    val dailyPoints = remember(transactions) {
        val now = System.currentTimeMillis()
        (6 downTo 0).map { daysAgo ->
            val dayStart = FormatUtils.startOfDay(now - daysAgo * 86_400_000L)
            val dayEnd = dayStart + 86_400_000L
            val sum = transactions
                .filter { it.txType == TransactionType.EXPENSE && it.dateEpochMillis in dayStart until dayEnd }
                .sumOf { it.amount }
            BarComparisonPoint(
                label = FormatUtils.formatDayOfWeek(dayStart),
                primary = sum,
            )
        }
    }

    val weeklyPoints = remember(transactions) {
        val now = System.currentTimeMillis()
        (3 downTo 0).map { weekIdx ->
            val end = now - weekIdx * 7 * 86_400_000L
            val start = end - 7 * 86_400_000L
            val sum = transactions
                .filter { it.txType == TransactionType.EXPENSE && it.dateEpochMillis in start..end }
                .sumOf { it.amount }
            BarComparisonPoint(
                label = if (weekIdx == 0) "This wk" else "W-${weekIdx}",
                primary = sum,
            )
        }
    }

    val categorySlices = remember(monthTx) {
        monthTx
            .filter { it.txType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .map { DonutSlice(it.key, it.value, CategoryVisuals.colorFor(it.key)) }
    }

    val monthlyTrend = remember(transactions, selectedYear, selectedMonth) {
        (5 downTo 0).map { offset ->
            val c = Calendar.getInstance().apply {
                set(Calendar.YEAR, selectedYear)
                set(Calendar.MONTH, selectedMonth)
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, -offset)
            }
            val y = c.get(Calendar.YEAR)
            val m = c.get(Calendar.MONTH)
            val sum = transactions
                .filter { it.txType == TransactionType.EXPENSE && FormatUtils.isSameMonth(it.dateEpochMillis, y, m) }
                .sumOf { it.amount }
            Pair(FormatUtils.formatMonthYear(y, m).take(3), sum)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (hasDemoData) {
            item { DemoDataBanner(onClearDemo = onClearDemoData) }
        }

        // Historical Month Switcher
        item {
            MonthSwitcherBar(
                year = selectedYear,
                monthZeroBased = selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                canGoNext = canGoNextMonth,
            )
        }

        // Hero Net Balance Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (fintech.isDark) {
                                listOf(Color(0xFF0E332A), Color(0xFF102238), Color(0xFF0D1B2D))
                            } else {
                                listOf(Color(0xFF047857), Color(0xFF0F766E), Color(0xFF0C4A6E))
                            }
                        )
                    )
                    .padding(20.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "Total Balance",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.78f),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = FormatUtils.formatMoney(totalBalance, currencyCode),
                                style = MoneyLargeStyle,
                                color = Color.White,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = FormatUtils.formatMonthYear(selectedYear, selectedMonth),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HeroMetricTile(
                            label = "Income",
                            value = FormatUtils.formatCompactMoney(monthIncome, currencyCode),
                            icon = Icons.Rounded.ArrowDownward,
                            tint = Color(0xFF6EE7B7),
                            modifier = Modifier.weight(1f),
                        )
                        HeroMetricTile(
                            label = "Expenses",
                            value = FormatUtils.formatCompactMoney(monthExpense, currencyCode),
                            icon = Icons.Rounded.ArrowUpward,
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.weight(1f),
                        )
                        HeroMetricTile(
                            label = "Savings",
                            value = FormatUtils.formatCompactMoney(monthSavings, currencyCode),
                            icon = Icons.Rounded.Savings,
                            tint = Color(0xFFFDE68A),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onQuickAdd(TransactionType.EXPENSE) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color(0xFF042218),
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_add_expense_btn"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add expense", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Expense", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onQuickAdd(TransactionType.INCOME) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_add_income_btn"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add income", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Income", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Due Recurring Bills Auto-Prompt Card
        if (dueNowItems.isNotEmpty()) {
            item {
                val firstDue = dueNowItems.first()
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = fintech.warningContainer,
                    border = BorderStroke(1.dp, fintech.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventRepeat,
                            contentDescription = "Due recurring bill",
                            tint = fintech.warning,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${dueNowItems.size} recurring bill(s) due",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = fintech.warning,
                            )
                            Text(
                                text = "${firstDue.source.merchant.ifBlank { firstDue.source.category }} • ${FormatUtils.formatMoney(firstDue.source.amount, currencyCode)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = fintech.warning,
                            )
                        }
                        TextButton(onClick = { onLogDueRecurring(firstDue) }) {
                            Text("Log Now", fontWeight = FontWeight.Bold, color = fintech.warning)
                        }
                    }
                }
            }
        }

        if (transactions.isEmpty()) {
            item {
                FintechCard {
                    EmptyStatePanel(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "Start tracking with your real numbers",
                        subtitle = "Add your first income or expense, scan a receipt with AI, or explore with clearly labeled demo data.",
                        actionLabel = "Load Labeled Demo Data",
                        onAction = onLoadDemoData,
                    )
                }
            }
        }

        // Quick Shortcut Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickNavChip(
                    label = "Ask AI",
                    icon = Icons.Rounded.AutoAwesome,
                    tint = EmeraldPrimary,
                    onClick = onNavigateAi,
                    modifier = Modifier.weight(1f),
                )
                QuickNavChip(
                    label = "Analytics",
                    icon = Icons.Rounded.ShowChart,
                    tint = fintech.accentBlue,
                    onClick = onNavigateAnalytics,
                    modifier = Modifier.weight(1f),
                )
                QuickNavChip(
                    label = "Goals",
                    icon = Icons.Rounded.Savings,
                    tint = fintech.warning,
                    onClick = onNavigateGoals,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Income vs Expense Overview
        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Income vs Expense",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Today: ${FormatUtils.formatMoney(todaySpend, currencyCode)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                val maxSide = maxOf(monthIncome, monthExpense, 1.0)
                val incRatio = (monthIncome / maxSide).toFloat().coerceIn(0f, 1f)
                val expRatio = (monthExpense / maxSide).toFloat().coerceIn(0f, 1f)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Income", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FormatUtils.formatMoney(monthIncome, currencyCode), style = MoneySmallStyle, color = fintech.income)
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { incRatio },
                    color = fintech.income,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Expenses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FormatUtils.formatMoney(monthExpense, currencyCode), style = MoneySmallStyle, color = fintech.expense)
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { expRatio },
                    color = fintech.expense,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            }
        }

        // Daily & Weekly Spending View (Tappable Tooltips)
        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "$spendWindow Spending",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Tap any label for exact amount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Daily", "Weekly").forEach { mode ->
                            FilterChip(
                                selected = spendWindow == mode,
                                onClick = { spendWindow = mode },
                                label = { Text(mode) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                PairedBarChart(
                    points = if (spendWindow == "Daily") dailyPoints else weeklyPoints,
                    primaryColor = MaterialTheme.colorScheme.primary,
                    secondaryColor = fintech.expense,
                    showSecondary = false,
                    currencyCode = currencyCode,
                )
            }
        }

        // Budget vs Actual Spending Bars
        item {
            FintechCard {
                SectionHeader(
                    title = "Budget vs Actual",
                    actionLabel = "Manage",
                    onAction = onNavigateBudgets,
                )
                Spacer(Modifier.height(12.dp))
                if (budgetStatuses.isEmpty()) {
                    Text(
                        text = "No category budgets yet. Tap Manage to set Food, Travel, or Shopping limits.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        budgetStatuses.take(4).forEach { status ->
                            val barColor = when (status.alertLevel) {
                                BudgetAlertLevel.EXCEEDED -> fintech.expense
                                BudgetAlertLevel.WARNING -> fintech.warning
                                BudgetAlertLevel.SAFE -> fintech.income
                            }
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = status.rule.category,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "${FormatUtils.formatMoney(status.spent, currencyCode)} / ${FormatUtils.formatMoney(status.rule.monthlyLimit, currencyCode)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = barColor,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (status.percentUsed / 100.0).toFloat().coerceIn(0f, 1f) },
                                    color = barColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Category-wise Breakdown Donut (Interactive Legend)
        item {
            FintechCard {
                SectionHeader(
                    title = "Category Breakdown",
                    actionLabel = "Reports",
                    onAction = onNavigateAnalytics,
                )
                Spacer(Modifier.height(14.dp))
                CategoryDonutChart(
                    slices = categorySlices,
                    totalAmount = monthExpense,
                    currencyCode = currencyCode,
                )
            }
        }

        // Monthly Spending Trend (Interactive Line)
        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Monthly Spending Trend",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    ChartLegendItem(color = fintech.expense, label = "6 Months")
                }
                Spacer(Modifier.height(12.dp))
                TrendLineChart(
                    values = monthlyTrend.map { it.second },
                    labels = monthlyTrend.map { it.first },
                    lineColor = MaterialTheme.colorScheme.primary,
                    currencyCode = currencyCode,
                )
            }
        }

        // Recent Transactions for selected month
        item {
            SectionHeader(
                title = "Transactions in ${FormatUtils.formatMonthYear(selectedYear, selectedMonth)}",
                actionLabel = "See All",
                onAction = onNavigateTransactions,
            )
        }

        if (monthTx.isNotEmpty()) {
            items(monthTx.take(5), key = { it.id }) { tx ->
                TransactionRowItem(
                    tx = tx,
                    currencyCode = currencyCode,
                    onEdit = { onEditTransaction(tx) },
                )
            }
        } else {
            item {
                Text(
                    text = "No transactions recorded in this month.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.10f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MoneyMediumStyle,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuickNavChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fintech = LocalFintechColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, fintech.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
