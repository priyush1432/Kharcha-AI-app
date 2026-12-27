package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.data.model.CustomCategory
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.TransactionRowItem
import com.example.ui.theme.LocalFintechColors
import com.example.viewmodel.PendingImportRow

private enum class TxSort(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    HIGHEST("Highest Amount"),
    LOWEST("Lowest Amount"),
}

@Composable
fun TransactionsScreen(
    transactions: List<TransactionRecord>,
    customCategories: List<CustomCategory>,
    allCategories: List<String>,
    currencyCode: String,
    onAddClick: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onAddCustomCategory: (name: String, type: String, colorHex: String) -> Unit,
    onDeleteCustomCategory: (String) -> Unit,
    onParseCsvForReview: (String) -> List<PendingImportRow>,
    onCommitReviewedImports: (List<PendingImportRow>, () -> Unit) -> Unit,
) {
    val fintech = LocalFintechColors.current
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(TxSort.NEWEST) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var deleteConfirmTx by remember { mutableStateOf<TransactionRecord?>(null) }

    val customColorMap = remember(customCategories) {
        customCategories.associate { it.name.lowercase() to it.colorHex }
    }

    val filtered = remember(transactions, searchQuery, typeFilter, categoryFilter, sortOrder) {
        transactions
            .filter { tx ->
                (typeFilter == null || tx.txType == typeFilter) &&
                    (categoryFilter == null || tx.category.equals(categoryFilter, ignoreCase = true)) &&
                    (searchQuery.isBlank() ||
                        tx.merchant.contains(searchQuery, ignoreCase = true) ||
                        tx.category.contains(searchQuery, ignoreCase = true) ||
                        tx.notes.contains(searchQuery, ignoreCase = true) ||
                        tx.payment.label.contains(searchQuery, ignoreCase = true))
            }
            .let { list ->
                when (sortOrder) {
                    TxSort.NEWEST -> list.sortedByDescending { it.dateEpochMillis }
                    TxSort.OLDEST -> list.sortedBy { it.dateEpochMillis }
                    TxSort.HIGHEST -> list.sortedByDescending { it.amount }
                    TxSort.LOWEST -> list.sortedBy { it.amount }
                }
            }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search merchant, category, UPI, notes...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_search_input"),
            )

            // Action chips row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { showCategoryDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Category, contentDescription = "Categories", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Categories", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showImportDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = "Import statement", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import CSV", maxLines = 1)
                }
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Rounded.SwapVert, contentDescription = "Sort transactions")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        TxSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label + if (sortOrder == option) " ✓" else "") },
                                onClick = {
                                    sortOrder = option
                                    showSortMenu = false
                                },
                            )
                        }
                    }
                }
            }

            // Filters row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = typeFilter == null && categoryFilter == null,
                    onClick = {
                        typeFilter = null
                        categoryFilter = null
                    },
                    label = { Text("All (${transactions.size})") },
                )
                FilterChip(
                    selected = typeFilter == TransactionType.EXPENSE,
                    onClick = { typeFilter = if (typeFilter == TransactionType.EXPENSE) null else TransactionType.EXPENSE },
                    label = { Text("Expenses") },
                )
                FilterChip(
                    selected = typeFilter == TransactionType.INCOME,
                    onClick = { typeFilter = if (typeFilter == TransactionType.INCOME) null else TransactionType.INCOME },
                    label = { Text("Income") },
                )
                allCategories.forEach { cat ->
                    FilterChip(
                        selected = categoryFilter == cat,
                        onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                        label = { Text(cat) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Rounded.ReceiptLong,
                title = if (transactions.isEmpty()) "No transactions yet" else "No matching transactions",
                subtitle = if (transactions.isEmpty()) {
                    "Tap + to log your first income or expense, or import a bank/UPI CSV statement for review."
                } else {
                    "Try clearing your search or category filters."
                },
                actionLabel = "Add Transaction",
                onAction = onAddClick,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    val sumIn = filtered.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
                    val sumOut = filtered.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${filtered.size} items • ${sortOrder.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "In ${FormatUtils.formatCompactMoney(sumIn, currencyCode)} | Out ${FormatUtils.formatCompactMoney(sumOut, currencyCode)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(filtered, key = { it.id }) { tx ->
                    TransactionRowItem(
                        tx = tx,
                        currencyCode = currencyCode,
                        customColorHex = customColorMap[tx.category.lowercase()],
                        onEdit = { onEditTransaction(tx) },
                        onDelete = { deleteConfirmTx = tx },
                    )
                }
            }
        }
    }

    if (deleteConfirmTx != null) {
        val target = deleteConfirmTx!!
        AlertDialog(
            onDismissRequest = { deleteConfirmTx = null },
            title = { Text("Delete Transaction?") },
            text = {
                Text("Remove ${target.merchant.ifBlank { target.category }} (${FormatUtils.formatMoney(target.amount, currencyCode)}) permanently?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTransaction(target.id)
                        deleteConfirmTx = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTx = null }) { Text("Cancel") }
            },
        )
    }

    if (showCategoryDialog) {
        CustomCategoryDialog(
            customCategories = customCategories,
            onDismiss = { showCategoryDialog = false },
            onAdd = onAddCustomCategory,
            onDelete = onDeleteCustomCategory,
        )
    }

    if (showImportDialog) {
        StatementImportDialog(
            currencyCode = currencyCode,
            onParse = onParseCsvForReview,
            onCommit = { rows ->
                onCommitReviewedImports(rows) { showImportDialog = false }
            },
            onDismiss = { showImportDialog = false },
        )
    }
}

@Composable
private fun CustomCategoryDialog(
    customCategories: List<CustomCategory>,
    onDismiss: () -> Unit,
    onAdd: (name: String, type: String, colorHex: String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("EXPENSE") }
    val palette = listOf("#10B981", "#0EA5E9", "#F59E0B", "#EC4899", "#8B5CF6", "#EF4444")
    var selectedColor by remember { mutableStateOf(palette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Categories") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("New category name") },
                    placeholder = { Text("e.g., Investments, Pets") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("EXPENSE", "INCOME", "BOTH").forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.forEach { hex ->
                        FilterChip(
                            selected = selectedColor == hex,
                            onClick = { selectedColor = hex },
                            label = { Text("●", color = androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex))) },
                        )
                    }
                }
                if (customCategories.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Your custom categories", style = MaterialTheme.typography.labelLarge)
                    customCategories.forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${cat.name} (${cat.type})", style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { onDelete(cat.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove ${cat.name}", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onAdd(name, selectedType, selectedColor)
                        name = ""
                    }
                },
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun StatementImportDialog(
    currencyCode: String,
    onParse: (String) -> List<PendingImportRow>,
    onCommit: (List<PendingImportRow>) -> Unit,
    onDismiss: () -> Unit,
) {
    var csvText by remember { mutableStateOf("") }
    var reviewedRows by remember { mutableStateOf<List<PendingImportRow>?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Bank / UPI Statement") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "KHARCHXAI does not access SMS or bank accounts directly. Paste CSV statement lines below to review before saving.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (reviewedRows == null) {
                    Text(
                        text = "Format: DD/MM/YYYY,EXPENSE|INCOME,Category,Amount,UPI|CASH|DEBIT_CARD,Merchant,Notes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = csvText,
                        onValueChange = { csvText = it },
                        placeholder = {
                            Text("27/12/2026,EXPENSE,Food,320,UPI,Swiggy,Lunch\n26/12/2026,EXPENSE,Travel,180,UPI,Uber,Metro")
                        },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = "Review ${reviewedRows!!.size} parsed item(s):",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    reviewedRows!!.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = row.selected,
                                onCheckedChange = { checked ->
                                    reviewedRows = reviewedRows!!.mapIndexed { i, r ->
                                        if (i == idx) r.copy(selected = checked) else r
                                    }
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${row.merchant} (${row.category})", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${FormatUtils.formatDate(row.dateEpochMillis)} • ${row.type.label} • ${FormatUtils.formatMoney(row.amount, currencyCode)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (reviewedRows == null) {
                Button(
                    onClick = { reviewedRows = onParse(csvText) },
                    enabled = csvText.isNotBlank(),
                ) { Text("Preview Rows") }
            } else {
                Button(
                    onClick = { onCommit(reviewedRows!!) },
                    enabled = reviewedRows!!.any { it.selected },
                ) { Text("Save Selected") }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (reviewedRows != null) reviewedRows = null else onDismiss()
            }) {
                Text(if (reviewedRows != null) "Back" else "Cancel")
            }
        },
    )
}
