package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.core.BudgetNotificationHelper
import com.example.core.FormatUtils
import com.example.core.ThemePreferences
import com.example.core.configureAppCheck
import com.example.data.model.AiLanguage
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.repository.AiAssistantRepository
import com.example.data.repository.FinanceRepository
import com.example.ui.components.AddEditTransactionSheet
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SavingsGoalsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.KharchxTheme
import com.example.viewmodel.BudgetAlertLevel
import com.example.viewmodel.FinanceViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import java.util.Calendar

enum class AppDestination(
    val title: String,
    val shortLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val showInBottomBar: Boolean,
) {
    DASHBOARD("Dashboard", "Home", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, true),
    TRANSACTIONS("Transactions", "Ledger", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, true),
    BUDGETS("Budgets", "Budgets", Icons.Rounded.PieChart, Icons.Outlined.PieChart, true),
    AI_ASSISTANT("AI Assistant", "AI", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, true),
    SAVINGS_GOALS("Savings Goals", "Goals", Icons.Rounded.Savings, Icons.Outlined.Savings, true),
    ANALYTICS("Analytics & Reports", "Analytics", Icons.Rounded.Analytics, Icons.Outlined.Analytics, false),
    SETTINGS("Settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, false),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must execute before setContent / ViewModels / any Firebase call
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val themePrefs = ThemePreferences(applicationContext)

        setContent {
            val isDark by themePrefs.isDarkMode.collectAsStateWithLifecycle(initialValue = true)
            val scope = rememberCoroutineScope()

            KharchxTheme(darkTheme = isDark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    KharchxRoot(
                        isDarkTheme = isDark,
                        onToggleTheme = { enabled ->
                            scope.launch { themePrefs.setDarkMode(enabled) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun KharchxRoot(
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val vm: FinanceViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        FinanceViewModel(
                            repository = FinanceRepository(db),
                            aiRepository = AiAssistantRepository(),
                            currentUserId = user.uid,
                            initialDisplayName = user.displayName ?: "KHARCHXAI User",
                            initialEmail = user.email,
                        )
                    }
                },
            )
            KharchxAuthenticatedShell(
                viewModel = vm,
                userEmail = user.email,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KharchxAuthenticatedShell(
    viewModel: FinanceViewModel,
    userEmail: String?,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val nowCal = remember { Calendar.getInstance() }
    var selectedYear by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH)) }

    val canGoNextMonth = selectedYear < nowCal.get(Calendar.YEAR) ||
        (selectedYear == nowCal.get(Calendar.YEAR) && selectedMonth < nowCal.get(Calendar.MONTH))

    val shiftMonth: (Int) -> Unit = { delta ->
        val c = Calendar.getInstance().apply {
            set(Calendar.YEAR, selectedYear)
            set(Calendar.MONTH, selectedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        selectedYear = c.get(Calendar.YEAR)
        selectedMonth = c.get(Calendar.MONTH)
    }

    var currentDest by remember { mutableStateOf(AppDestination.DASHBOARD) }
    var showTxSheet by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<TransactionRecord?>(null) }
    var initialTxType by remember { mutableStateOf(TransactionType.EXPENSE) }

    BackHandler(enabled = currentDest != AppDestination.DASHBOARD) {
        currentDest = AppDestination.DASHBOARD
    }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val txState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val budgetsState by viewModel.budgetsState.collectAsStateWithLifecycle()
    val categoriesState by viewModel.customCategoriesState.collectAsStateWithLifecycle()
    val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiMessagesState.collectAsStateWithLifecycle()
    val aiStreamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it.message)
            viewModel.clearFeedback()
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val transactions = (txState as? UiState.Success)?.data.orEmpty()
    val budgets = (budgetsState as? UiState.Success)?.data.orEmpty()
    val customCategories = (categoriesState as? UiState.Success)?.data.orEmpty()
    val goals = (goalsState as? UiState.Success)?.data.orEmpty()
    val aiMessages = (aiState as? UiState.Success)?.data.orEmpty()
    val currencyCode = profile?.currencyCode ?: "INR"

    val budgetStatuses = remember(budgets, transactions, selectedYear, selectedMonth) {
        viewModel.computeBudgetStatuses(budgets, transactions, selectedYear, selectedMonth)
    }
    val currentMonthBudgetStatuses = remember(budgets, transactions) {
        viewModel.computeBudgetStatuses(budgets, transactions)
    }
    val upcomingRecurring = remember(transactions) {
        viewModel.computeUpcomingRecurring(transactions)
    }

    // Fire real Android local notification whenever a current-month budget crosses into WARNING / EXCEEDED
    LaunchedEffect(currentMonthBudgetStatuses, profile?.budgetAlertsEnabled) {
        if (profile?.budgetAlertsEnabled != false) {
            val monthKey = "${nowCal.get(Calendar.YEAR)}-${nowCal.get(Calendar.MONTH)}"
            currentMonthBudgetStatuses.forEach { status ->
                if (status.alertLevel != BudgetAlertLevel.SAFE) {
                    val dedupeKey = "${monthKey}_${status.rule.category.lowercase()}_${status.alertLevel.name}"
                    if (viewModel.shouldFireNotificationOnce(dedupeKey)) {
                        BudgetNotificationHelper.notifyIfCrossed(context, status, currencyCode)
                    }
                }
            }
        }
    }

    val openAddSheet: (TransactionType) -> Unit = { type ->
        editingTx = null
        initialTxType = type
        showTxSheet = true
    }

    val openEditSheet: (TransactionRecord) -> Unit = { tx ->
        editingTx = tx
        initialTxType = tx.txType
        showTxSheet = true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        val drawerContent: @Composable () -> Unit = {
            ModalDrawerSheet {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "KHARCHXAI",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                AppDestination.entries.forEach { dest ->
                    NavigationDrawerItem(
                        label = { Text(dest.title) },
                        selected = currentDest == dest,
                        icon = {
                            Icon(
                                imageVector = if (currentDest == dest) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.title,
                            )
                        },
                        onClick = {
                            currentDest = dest
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }

        val scaffoldBody: @Composable () -> Unit = {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.navigationBars,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                        ),
                        navigationIcon = {
                            if (!useRail) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("nav_drawer_button"),
                                ) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "Open navigation menu")
                                }
                            }
                        },
                        title = {
                            Text(
                                text = if (currentDest == AppDestination.DASHBOARD) "KHARCHXAI" else currentDest.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { currentDest = AppDestination.ANALYTICS },
                                modifier = Modifier.testTag("top_analytics_button"),
                            ) {
                                Icon(
                                    imageVector = if (currentDest == AppDestination.ANALYTICS) Icons.Rounded.Analytics else Icons.Outlined.Analytics,
                                    contentDescription = "Analytics",
                                    tint = if (currentDest == AppDestination.ANALYTICS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { currentDest = AppDestination.SETTINGS },
                                modifier = Modifier.testTag("top_settings_button"),
                            ) {
                                Icon(
                                    imageVector = if (currentDest == AppDestination.SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    tint = if (currentDest == AppDestination.SETTINGS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                },
                floatingActionButton = {
                    if (currentDest == AppDestination.DASHBOARD || currentDest == AppDestination.TRANSACTIONS) {
                        FloatingActionButton(
                            onClick = { openAddSheet(TransactionType.EXPENSE) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("fab_add_transaction"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add transaction")
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            AppDestination.entries.filter { it.showInBottomBar }.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.title,
                                        )
                                    },
                                    label = { Text(dest.shortLabel, maxLines = 1) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            Spacer(Modifier.height(12.dp))
                            AppDestination.entries.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.title,
                                        )
                                    },
                                    label = { Text(dest.shortLabel) },
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        val isInitialLoading = txState is UiState.Loading && currentDest == AppDestination.DASHBOARD
                        if (isInitialLoading) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(36.dp))
                            }
                        } else {
                            when (currentDest) {
                                AppDestination.DASHBOARD -> DashboardScreen(
                                    profile = profile,
                                    transactions = transactions,
                                    budgetStatuses = budgetStatuses,
                                    upcomingRecurring = upcomingRecurring,
                                    selectedYear = selectedYear,
                                    selectedMonth = selectedMonth,
                                    canGoNextMonth = canGoNextMonth,
                                    onPreviousMonth = { shiftMonth(-1) },
                                    onNextMonth = { shiftMonth(1) },
                                    onLogDueRecurring = { viewModel.logDueRecurring(it) },
                                    onQuickAdd = openAddSheet,
                                    onEditTransaction = openEditSheet,
                                    onLoadDemoData = { viewModel.loadDemoData() },
                                    onClearDemoData = { viewModel.clearDemoData() },
                                    onNavigateTransactions = { currentDest = AppDestination.TRANSACTIONS },
                                    onNavigateBudgets = { currentDest = AppDestination.BUDGETS },
                                    onNavigateAnalytics = { currentDest = AppDestination.ANALYTICS },
                                    onNavigateAi = { currentDest = AppDestination.AI_ASSISTANT },
                                    onNavigateGoals = { currentDest = AppDestination.SAVINGS_GOALS },
                                )
                                AppDestination.TRANSACTIONS -> TransactionsScreen(
                                    transactions = transactions,
                                    customCategories = customCategories,
                                    allCategories = viewModel.allCategoryNames(customCategories),
                                    currencyCode = currencyCode,
                                    onAddClick = { openAddSheet(TransactionType.EXPENSE) },
                                    onEditTransaction = openEditSheet,
                                    onDeleteTransaction = { viewModel.deleteTransaction(it) },
                                    onAddCustomCategory = { name, type, hex -> viewModel.addCustomCategory(name, type, hex) },
                                    onDeleteCustomCategory = { viewModel.deleteCustomCategory(it) },
                                    onParseCsvForReview = { viewModel.parseCsvForReview(it) },
                                    onCommitReviewedImports = { rows, done -> viewModel.commitReviewedImports(rows, done) },
                                )
                                AppDestination.BUDGETS -> BudgetsScreen(
                                    profile = profile,
                                    transactions = transactions,
                                    budgetStatuses = budgetStatuses,
                                    upcomingRecurring = upcomingRecurring,
                                    selectedYear = selectedYear,
                                    selectedMonth = selectedMonth,
                                    canGoNextMonth = canGoNextMonth,
                                    onPreviousMonth = { shiftMonth(-1) },
                                    onNextMonth = { shiftMonth(1) },
                                    onLogDueRecurring = { viewModel.logDueRecurring(it) },
                                    allExpenseCategories = viewModel.allCategoryNames(customCategories, TransactionType.EXPENSE),
                                    onSaveMonthlyBudget = { viewModel.saveMonthlyTotalBudget(it) },
                                    onSaveCategoryBudget = { id, cat, limit, threshold ->
                                        viewModel.saveCategoryBudget(id, cat, limit, threshold)
                                    },
                                    onDeleteBudget = { viewModel.deleteBudget(it) },
                                )
                                AppDestination.ANALYTICS -> AnalyticsScreen(
                                    transactions = transactions,
                                    currencyCode = currencyCode,
                                    buildCsvExport = { viewModel.buildCsvExport(transactions, currencyCode) },
                                )
                                AppDestination.AI_ASSISTANT -> AiAssistantScreen(
                                    messages = aiMessages,
                                    streamState = aiStreamState,
                                    preferredLanguage = AiLanguage.fromRaw(profile?.preferredLanguage ?: "ENGLISH"),
                                    hasTransactions = transactions.isNotEmpty(),
                                    onLanguageChange = { viewModel.updatePreferredLanguage(it) },
                                    onAskQuestion = { q, bmp ->
                                        viewModel.askAi(
                                            question = q,
                                            language = AiLanguage.fromRaw(profile?.preferredLanguage ?: "ENGLISH"),
                                            transactions = transactions,
                                            budgets = budgets,
                                            goals = goals,
                                            profile = profile,
                                            history = aiMessages,
                                            attachment = bmp,
                                        )
                                    },
                                    onClearHistory = { viewModel.clearAiHistory() },
                                    onQuickAddExpense = { openAddSheet(TransactionType.EXPENSE) },
                                    onQuickOpenBudgets = { currentDest = AppDestination.BUDGETS },
                                    onQuickOpenGoals = { currentDest = AppDestination.SAVINGS_GOALS },
                                )
                                AppDestination.SAVINGS_GOALS -> SavingsGoalsScreen(
                                    goals = goals,
                                    currencyCode = currencyCode,
                                    observeContributions = { viewModel.observeGoalContributions(it) },
                                    onAddGoal = { name, target, saved, dateMillis, notes ->
                                        viewModel.addGoal(name, target, saved, dateMillis, notes)
                                    },
                                    onAddContribution = { goalId, amount, note ->
                                        viewModel.addContribution(goalId, amount, note)
                                    },
                                    onDeleteGoal = { viewModel.deleteGoal(it) },
                                )
                                AppDestination.SETTINGS -> SettingsScreen(
                                    profile = profile,
                                    userEmail = userEmail,
                                    isDarkTheme = isDarkTheme,
                                    hasDemoData = transactions.any { it.demoSeed } || budgets.any { it.demoSeed } || goals.any { it.demoSeed },
                                    onToggleTheme = onToggleTheme,
                                    onUpdateName = { viewModel.updateDisplayName(it) },
                                    onUpdateCurrency = { viewModel.updateCurrency(it) },
                                    onToggleBudgetAlerts = { viewModel.updateBudgetAlerts(it) },
                                    onLoadDemoData = { viewModel.loadDemoData() },
                                    onClearDemoData = { viewModel.clearDemoData() },
                                    buildCsvExport = { viewModel.buildCsvExport(transactions, currencyCode) },
                                    onSignOut = {
                                        signOutUser(credentialManager, scope)
                                    },
                                    onDeleteAccountData = {
                                        viewModel.deleteAllDataAndSignOut {
                                            signOutUser(credentialManager, scope)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (useRail) {
            scaffoldBody()
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = drawerContent,
                content = scaffoldBody,
            )
        }
    }

    if (showTxSheet) {
        AddEditTransactionSheet(
            existing = editingTx,
            initialType = initialTxType,
            currencySymbol = FormatUtils.currencySymbol(currencyCode),
            categoriesForType = { viewModel.allCategoryNames(customCategories, it) },
            onScanReceipt = { bitmap -> viewModel.scanReceiptWithAi(bitmap, customCategories) },
            onDismiss = { showTxSheet = false },
            onSave = { existingId, amount, type, cat, dateMillis, payment, merchant, notes, recurring, freq, receiptUri ->
                viewModel.saveTransaction(
                    existingId = existingId,
                    amount = amount,
                    type = type,
                    category = cat,
                    dateEpochMillis = dateMillis,
                    paymentMethod = payment,
                    merchant = merchant,
                    notes = notes,
                    recurring = recurring,
                    recurringFrequency = freq,
                    receiptUri = receiptUri,
                    onSuccess = { showTxSheet = false },
                )
            },
        )
    }
}
