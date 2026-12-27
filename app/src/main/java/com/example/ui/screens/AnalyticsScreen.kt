package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CategoryVisuals
import com.example.core.FormatUtils
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.ui.components.BarComparisonPoint
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.ChartLegendItem
import com.example.ui.components.DonutSlice
import com.example.ui.components.FintechCard
import com.example.ui.components.PairedBarChart
import com.example.ui.components.TrendLineChart
import com.example.ui.theme.LocalFintechColors
import com.example.ui.theme.MoneyMediumStyle
import com.example.ui.theme.MoneySmallStyle
import java.util.Calendar

private enum class AnalyticsRange(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
}

@Composable
fun AnalyticsScreen(
    transactions: List<TransactionRecord>,
    currencyCode: String,
    buildCsvExport: () -> String,
) {
    val context = LocalContext.current
    val fintech = LocalFintechColors.current
    var range by remember { mutableStateOf(AnalyticsRange.MONTHLY) }

    val cal = remember { Calendar.getInstance() }
    val curYear = cal.get(Calendar.YEAR)
    val curMonth = cal.get(Calendar.MONTH)
    val now = System.currentTimeMillis()

    val filtered = remember(transactions, range) {
        when (range) {
            AnalyticsRange.DAILY -> {
                val start = FormatUtils.startOfDay(now)
                transactions.filter { it.dateEpochMillis >= start }
            }
            AnalyticsRange.WEEKLY -> {
                val start = now - 7 * 86_400_000L
                transactions.filter { it.dateEpochMillis >= start }
            }
            AnalyticsRange.MONTHLY -> {
                transactions.filter { FormatUtils.isSameMonth(it.dateEpochMillis, curYear, curMonth) }
            }
            AnalyticsRange.YEARLY -> {
                transactions.filter { FormatUtils.isSameYear(it.dateEpochMillis, curYear) }
            }
        }
    }

    val income = remember(filtered) { filtered.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount } }
    val expense = remember(filtered) { filtered.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount } }
    val savings = income - expense
    val savingsRate = if (income > 0.0) ((savings / income) * 100.0).toInt() else 0

    val categorySlices = remember(filtered) {
        filtered
            .filter { it.txType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .map { DonutSlice(it.key, it.value, CategoryVisuals.colorFor(it.key)) }
    }

    val paymentBreakdown = remember(filtered) {
        filtered
            .filter { it.txType == TransactionType.EXPENSE }
            .groupBy { it.payment.label }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
    }

    val sixMonthPoints = remember(transactions) {
        (5 downTo 0).map { offset ->
            val c = Calendar.getInstance().apply { add(Calendar.MONTH, -offset) }
            val y = c.get(Calendar.YEAR)
            val m = c.get(Calendar.MONTH)
            val list = transactions.filter { FormatUtils.isSameMonth(it.dateEpochMillis, y, m) }
            BarComparisonPoint(
                label = FormatUtils.formatMonthYear(y, m).take(3),
                primary = list.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount },
                secondary = list.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount },
            )
        }
    }

    val prevMonthCal = remember { Calendar.getInstance().apply { add(Calendar.MONTH, -1) } }
    val currentMonthExp = remember(transactions) {
        transactions.filter { it.txType == TransactionType.EXPENSE && FormatUtils.isSameMonth(it.dateEpochMillis, curYear, curMonth) }.sumOf { it.amount }
    }
    val prevMonthExp = remember(transactions) {
        transactions.filter {
            it.txType == TransactionType.EXPENSE &&
                FormatUtils.isSameMonth(it.dateEpochMillis, prevMonthCal.get(Calendar.YEAR), prevMonthCal.get(Calendar.MONTH))
        }.sumOf { it.amount }
    }
    val diffExp = currentMonthExp - prevMonthExp

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Range Selector
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AnalyticsRange.entries.forEachIndexed { idx, r ->
                    SegmentedButton(
                        selected = range == r,
                        onClick = { range = r },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = AnalyticsRange.entries.size),
                    ) {
                        Text(r.label, maxLines = 1)
                    }
                }
            }
        }

        // KPI Summary Row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FintechCard(modifier = Modifier.weight(1f)) {
                    Text("Income", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(FormatUtils.formatCompactMoney(income, currencyCode), style = MoneyMediumStyle, color = fintech.income)
                }
                FintechCard(modifier = Modifier.weight(1f)) {
                    Text("Expenses", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(FormatUtils.formatCompactMoney(expense, currencyCode), style = MoneyMediumStyle, color = fintech.expense)
                }
                FintechCard(modifier = Modifier.weight(1f)) {
                    Text("Rate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$savingsRate%",
                        style = MoneyMediumStyle,
                        color = if (savingsRate >= 0) fintech.income else fintech.expense,
                    )
                }
            }
        }

        // Monthly Comparison Card
        item {
            FintechCard {
                Text("Monthly Comparison", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("This month: ${FormatUtils.formatMoney(currentMonthExp, currencyCode)}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Last month: ${FormatUtils.formatMoney(prevMonthExp, currencyCode)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val higher = diffExp > 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (higher) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                            contentDescription = if (higher) "Spending increased" else "Spending decreased",
                            tint = if (higher) fintech.expense else fintech.income,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${if (higher) "+" else "-"}${FormatUtils.formatCompactMoney(kotlin.math.abs(diffExp), currencyCode)}",
                            style = MoneySmallStyle,
                            color = if (higher) fintech.expense else fintech.income,
                        )
                    }
                }
            }
        }

        // Income vs Expense 6-Month Chart
        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Income vs Expenses", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChartLegendItem(fintech.income, "In")
                        ChartLegendItem(fintech.expense, "Out")
                    }
                }
                Spacer(Modifier.height(12.dp))
                PairedBarChart(
                    points = sixMonthPoints,
                    primaryColor = fintech.income,
                    secondaryColor = fintech.expense,
                    showSecondary = true,
                    currencyCode = currencyCode,
                )
            }
        }

        // Savings Trend
        item {
            FintechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Savings Trend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    ChartLegendItem(fintech.accentBlue, "Net Saved")
                }
                Spacer(Modifier.height(12.dp))
                TrendLineChart(
                    values = sixMonthPoints.map { it.primary - it.secondary },
                    labels = sixMonthPoints.map { it.label },
                    lineColor = fintech.accentBlue,
                    currencyCode = currencyCode,
                )
            }
        }

        // Category Breakdown
        item {
            FintechCard {
                Text("Category-wise Spending (${range.label})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(14.dp))
                CategoryDonutChart(
                    slices = categorySlices,
                    totalAmount = expense,
                    currencyCode = currencyCode,
                )
            }
        }

        // Payment Method Split
        if (paymentBreakdown.isNotEmpty()) {
            item {
                FintechCard {
                    Text("Payment Methods", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        paymentBreakdown.forEach { (method, sum) ->
                            val frac = if (expense > 0.0) (sum / expense).toFloat().coerceIn(0f, 1f) else 0f
                            Column {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(method, style = MaterialTheme.typography.bodyMedium)
                                    Text(FormatUtils.formatMoney(sum, currencyCode), style = MoneySmallStyle)
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = MaterialTheme.colorScheme.secondary,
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

        // Export CSV Button
        item {
            Button(
                onClick = {
                    val csv = buildCsvExport()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_SUBJECT, "KHARCHXAI Transactions Export")
                        putExtra(Intent.EXTRA_TEXT, csv)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Export CSV Report"))
                },
                enabled = transactions.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("export_csv_button"),
            ) {
                Icon(Icons.Rounded.FileDownload, contentDescription = "Export CSV", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export Transaction History (CSV)", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
