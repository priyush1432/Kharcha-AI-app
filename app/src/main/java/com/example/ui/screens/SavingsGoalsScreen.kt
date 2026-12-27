package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.data.model.GoalContribution
import com.example.data.model.SavingsGoal
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FintechCard
import com.example.ui.theme.LocalFintechColors
import com.example.ui.theme.MoneyLargeStyle
import com.example.ui.theme.MoneySmallStyle
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
fun SavingsGoalsScreen(
    goals: List<SavingsGoal>,
    currencyCode: String,
    observeContributions: (String) -> Flow<List<GoalContribution>>,
    onAddGoal: (name: String, target: Double, initialSaved: Double, targetDateMillis: Long, notes: String) -> Unit,
    onAddContribution: (goalId: String, amount: Double, note: String) -> Unit,
    onDeleteGoal: (String) -> Unit,
) {
    val fintech = LocalFintechColors.current
    val currencySymbol = FormatUtils.currencySymbol(currencyCode)
    val totalSaved = remember(goals) { goals.sumOf { it.savedAmount } }
    val totalTarget = remember(goals) { goals.sumOf { it.targetAmount } }

    var showCreateDialog by remember { mutableStateOf(false) }
    var contributeTarget by remember { mutableStateOf<SavingsGoal?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FintechCard {
                Text("Total Saved Across Goals", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(FormatUtils.formatMoney(totalSaved, currencyCode), style = MoneyLargeStyle, color = fintech.income)
                Spacer(Modifier.height(8.dp))
                val overallPct = if (totalTarget > 0.0) (totalSaved / totalTarget) * 100.0 else 0.0
                LinearProgressIndicator(
                    progress = { (overallPct / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = fintech.income,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Target: ${FormatUtils.formatMoney(totalTarget, currencyCode)} (${overallPct.roundToInt()}% reached)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_goal_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create goal", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Savings Goal")
                }
            }
        }

        if (goals.isEmpty()) {
            item {
                FintechCard {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Savings,
                        title = "No savings goals yet",
                        subtitle = "Set a target for an Emergency Fund, Goa Trip, Laptop, or Education and track every contribution.",
                        actionLabel = "Add First Goal",
                        onAction = { showCreateDialog = true },
                    )
                }
            }
        } else {
            items(goals, key = { it.id }) { goal ->
                val pct = if (goal.targetAmount > 0.0) (goal.savedAmount / goal.targetAmount) * 100.0 else 0.0
                val remaining = (goal.targetAmount - goal.savedAmount).coerceAtLeast(0.0)
                val contribs by observeContributions(goal.id).collectAsStateWithLifecycle(initialValue = emptyList())

                FintechCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = goal.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Target date: ${FormatUtils.formatDate(goal.targetDateEpochMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteGoal(goal.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete goal", tint = fintech.expense, modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (pct / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = if (pct >= 100.0) fintech.income else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${FormatUtils.formatMoney(goal.savedAmount, currencyCode)} saved",
                            style = MoneySmallStyle,
                            color = fintech.income,
                        )
                        Text(
                            "${FormatUtils.formatMoney(remaining, currencyCode)} left (${pct.roundToInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (goal.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(goal.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (contribs.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Recent contributions", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        contribs.take(3).forEach { c ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "${FormatUtils.formatShortDate(c.contributedAtEpochMillis)} • ${c.note.ifBlank { "Deposit" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text("+${FormatUtils.formatMoney(c.amount, currencyCode)}", style = MaterialTheme.typography.labelMedium, color = fintech.income)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { contributeTarget = goal },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add contribution", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Contribution")
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateGoalDialog(
            currencySymbol = currencySymbol,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, target, saved, dateMillis, notes ->
                onAddGoal(name, target, saved, dateMillis, notes)
                showCreateDialog = false
            },
        )
    }

    if (contributeTarget != null) {
        val g = contributeTarget!!
        var amtText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { contributeTarget = null },
            title = { Text("Contribute to ${g.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { amtText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Amount ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(200) },
                        label = { Text("Note (optional)") },
                        placeholder = { Text("Salary transfer, Bonus...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = amtText.toDoubleOrNull()
                    if (v != null && v > 0.0) {
                        onAddContribution(g.id, v, note)
                        contributeTarget = null
                    }
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { contributeTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CreateGoalDialog(
    currencySymbol: String,
    onDismiss: () -> Unit,
    onCreate: (String, Double, Double, Long, String) -> Unit,
) {
    val defaultTargetDate = remember {
        Calendar.getInstance().apply { add(Calendar.MONTH, 6) }.timeInMillis
    }
    var name by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    var initialText by remember { mutableStateOf("0") }
    var dateText by remember { mutableStateOf(FormatUtils.formatDate(defaultTargetDate)) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Savings Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Goal Name") },
                    placeholder = { Text("Emergency Fund, Laptop, Trip...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Target Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = initialText,
                    onValueChange = { initialText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Already Saved ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it.take(10) },
                    label = { Text("Target Date (DD/MM/YYYY)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(400) },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val target = targetText.toDoubleOrNull()
                val saved = initialText.toDoubleOrNull() ?: 0.0
                val dateMillis = FormatUtils.parseIndianDate(dateText)
                when {
                    name.isBlank() -> errorMsg = "Enter a goal name."
                    target == null || target <= 0.0 -> errorMsg = "Enter a valid positive target."
                    dateMillis == null -> errorMsg = "Use DD/MM/YYYY date format."
                    else -> onCreate(name, target, saved, dateMillis, notes)
                }
            }) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
