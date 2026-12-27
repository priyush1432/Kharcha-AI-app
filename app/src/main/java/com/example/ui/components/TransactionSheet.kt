package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.FormatUtils
import com.example.core.ImageUtils
import com.example.data.model.PaymentMethod
import com.example.data.model.RecurringFrequency
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.repository.ScannedReceipt
import com.example.ui.theme.LocalFintechColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionSheet(
    existing: TransactionRecord? = null,
    initialType: TransactionType = TransactionType.EXPENSE,
    currencySymbol: String = "₹",
    categoriesForType: (TransactionType) -> List<String>,
    onScanReceipt: suspend (Bitmap) -> Result<ScannedReceipt>,
    onDismiss: () -> Unit,
    onSave: (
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
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fintech = LocalFintechColors.current

    var txType by remember { mutableStateOf(existing?.txType ?: initialType) }
    var amountText by remember { mutableStateOf(existing?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    val availableCats = categoriesForType(txType)
    var category by remember(txType) {
        mutableStateOf(
            if (existing != null && availableCats.contains(existing.category)) existing.category
            else availableCats.firstOrNull() ?: "Other"
        )
    }
    var dateText by remember { mutableStateOf(FormatUtils.formatDate(existing?.dateEpochMillis ?: System.currentTimeMillis())) }
    var paymentMethod by remember { mutableStateOf(existing?.payment ?: PaymentMethod.UPI) }
    var merchant by remember { mutableStateOf(existing?.merchant ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var recurring by remember { mutableStateOf(existing?.recurring ?: false) }
    var frequency by remember { mutableStateOf(existing?.recurrence?.takeIf { it != RecurringFrequency.NONE } ?: RecurringFrequency.MONTHLY) }
    var receiptUri by remember { mutableStateOf(existing?.receiptUri) }
    var isScanning by remember { mutableStateOf(false) }
    var scanStatusMsg by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val triggerAiScan: (Uri) -> Unit = { uri ->
        isScanning = true
        scanStatusMsg = null
        errorMessage = null
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                ImageUtils.decodeScaledBitmap(context, uri)
            }
            if (bitmap == null) {
                isScanning = false
                errorMessage = "Could not open receipt image. Please try another photo."
                return@launch
            }
            val result = onScanReceipt(bitmap)
            isScanning = false
            result
                .onSuccess { scanned ->
                    txType = TransactionType.EXPENSE
                    if (scanned.amount > 0.0) {
                        amountText = if (scanned.amount % 1.0 == 0.0) scanned.amount.toLong().toString()
                        else scanned.amount.toString()
                    }
                    if (scanned.merchant.isNotBlank()) merchant = scanned.merchant
                    category = scanned.category
                    dateText = scanned.dateDdMmYyyy
                    paymentMethod = scanned.paymentMethod
                    if (scanned.notes.isNotBlank()) notes = scanned.notes
                    scanStatusMsg = "Auto-filled from receipt! Please review before saving."
                }
                .onFailure {
                    errorMessage = it.localizedMessage ?: "AI receipt scan failed. You can still enter details manually."
                }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            receiptUri = uri.toString()
            triggerAiScan(uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (existing == null) "Add Transaction" else "Edit Transaction",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // AI Receipt Scanner CTA (Zero-permission Android Photo Picker -> Gemini Vision)
            OutlinedButton(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = !isScanning,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scan_receipt_ai_button"),
            ) {
                if (isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Scanning receipt with AI...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Scan receipt",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (receiptUri != null) "Re-scan Receipt with AI" else "Scan Receipt / UPI Screenshot (AI)")
                }
            }

            if (receiptUri != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AsyncImage(
                            model = Uri.parse(receiptUri),
                            contentDescription = "Attached receipt thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Receipt attached",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = scanStatusMsg ?: "Tap Re-scan to auto-fill with Gemini Vision",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (scanStatusMsg != null) fintech.income else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = {
                            receiptUri = null
                            scanStatusMsg = null
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove receipt", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Type Toggle
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TransactionType.entries.forEachIndexed { idx, t ->
                    SegmentedButton(
                        selected = txType == t,
                        onClick = { txType = t },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                    ) {
                        Text(t.label)
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Amount ($currencySymbol)") },
                placeholder = { Text("e.g. 450") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input"),
            )

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it.take(100) },
                label = { Text(if (txType == TransactionType.EXPENSE) "Merchant / Store" else "Source / Employer") },
                placeholder = { Text(if (txType == TransactionType.EXPENSE) "Swiggy, Blinkit, Uber..." else "Salary, Freelance...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_merchant_input"),
            )

            OutlinedTextField(
                value = dateText,
                onValueChange = { dateText = it.take(10) },
                label = { Text("Date (DD/MM/YYYY)") },
                placeholder = { Text("27/12/2026") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableCats.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Payment Method", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            label = { Text(method.label) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(500) },
                label = { Text("Notes (optional)") },
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Recurring toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Recurring Transaction", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                    Text("Track in Upcoming Bills & EMIs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = recurring, onCheckedChange = { recurring = it })
            }

            if (recurring) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(RecurringFrequency.DAILY, RecurringFrequency.WEEKLY, RecurringFrequency.MONTHLY).forEach { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = { frequency = freq },
                            label = { Text(freq.label) },
                        )
                    }
                }
            }

            if (receiptUri == null) {
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Attach receipt", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Attach Receipt Image")
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull()
                    val parsedDate = FormatUtils.parseIndianDate(dateText)
                    when {
                        amount == null || amount <= 0.0 -> errorMessage = "Enter a valid amount greater than 0."
                        parsedDate == null -> errorMessage = "Use DD/MM/YYYY date format (e.g., 27/12/2026)."
                        else -> {
                            errorMessage = null
                            onSave(
                                existing?.id,
                                amount,
                                txType,
                                category,
                                parsedDate,
                                paymentMethod,
                                merchant,
                                notes,
                                recurring,
                                if (recurring) frequency.name else "NONE",
                                receiptUri,
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (txType == TransactionType.INCOME) fintech.income else MaterialTheme.colorScheme.primary,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_tx_button"),
            ) {
                Text(
                    text = if (existing == null) "Save ${txType.label}" else "Update Transaction",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
