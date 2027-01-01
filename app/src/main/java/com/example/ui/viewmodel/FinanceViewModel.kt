package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.entity.*
import com.example.data.repository.FinanceRepository
import com.example.data.repository.BackupRepository
import android.net.Uri
import com.example.service.PushNotificationHelper
import com.example.service.PlannedPaymentScheduler
import com.example.service.UserBankHelper
import com.example.service.UserFinancePreferences
import com.example.service.AppThemeMode
import com.example.service.gemini.*
import com.example.ui.util.CurrencyHelper
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import com.example.ui.screens.analytics.AnalyticsPeriodType
import com.example.ui.screens.analytics.PeriodComparisonData
import com.example.ui.screens.analytics.PeriodComparisonHelper

data class CategorySpending(
    val category: CategoryEntity,
    val totalAmount: Double,
    val percentage: Float
)

data class BudgetProgress(
    val budget: BudgetEntity,
    val category: CategoryEntity?,
    val spent: Double,
    val limit: Double,
    val percent: Float,
    val isOverBudget: Boolean
)

data class FinanceUiState(
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val plannedTransactions: List<PlannedTransactionEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val goals: List<GoalEntity> = emptyList(),
    val debts: List<DebtEntity> = emptyList(),
    val pendingNotifications: List<PendingNotificationEntity> = emptyList(),
    val baseCurrency: String = "RUB",
    val totalBalance: Double = 0.0,
    val monthlyIncome: Double = 0.0,
    val monthlyExpense: Double = 0.0,
    val categorySpendings: List<CategorySpending> = emptyList(),
    val budgetProgresses: List<BudgetProgress> = emptyList(),
    val totalOwedToMe: Double = 0.0,
    val totalIOwe: Double = 0.0,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val isAiConfigured: Boolean = false,
    val userGeminiApiKey: String = "",
    val geminiApiKeyMasked: String = "",
    val aiMessages: List<AiMessage> = emptyList(),
    val aiInputText: String = "",
    val aiState: AiState = AiState.Idle,
    val payday: Int = 10,
    val paydayPeriodLabel: String = "",
    val daysUntilPayday: Int = 0,
    val dayOfCycle: Int = 1,
    val totalDaysInCycle: Int = 30,
    val bankOfTheMonth: String = "VTB",
    val isPushNotificationsEnabled: Boolean = true,
    val isBankPushInterceptEnabled: Boolean = true,
    val isZenmoneyPushInterceptEnabled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val isFirstLaunch: Boolean = false,
    val spamKeywords: Set<String> = emptySet(),
    val isReceiptApiKeyConfigured: Boolean = false,
    val receiptApiKey: String = "",
    val receiptApiKeyMasked: String = "",
    val receiptTransactionIds: Set<Long> = emptySet()
)

@Suppress("UNCHECKED_CAST")

fun <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, R> combine10(
    flow1: Flow<T1>, flow2: Flow<T2>, flow3: Flow<T3>, flow4: Flow<T4>, flow5: Flow<T5>,
    flow6: Flow<T6>, flow7: Flow<T7>, flow8: Flow<T8>, flow9: Flow<T9>, flow10: Flow<T10>,
    transform: suspend (T1, T2, T3, T4, T5, T6, T7, T8, T9, T10) -> R
): Flow<R> = kotlinx.coroutines.flow.combine(
    flow1, flow2, flow3, flow4, flow5, flow6, flow7, flow8, flow9, flow10
) { args: Array<*> ->
    transform(
        args[0] as T1, args[1] as T2, args[2] as T3, args[3] as T4, args[4] as T5,
        args[5] as T6, args[6] as T7, args[7] as T8, args[8] as T9, args[9] as T10
    )
}

fun <T1, T2, T3, T4, T5, T6, T7, T8, T9, R> combine9(
    flow1: Flow<T1>,
    flow2: Flow<T2>,
    flow3: Flow<T3>,
    flow4: Flow<T4>,
    flow5: Flow<T5>,
    flow6: Flow<T6>,
    flow7: Flow<T7>,
    flow8: Flow<T8>,
    flow9: Flow<T9>,
    transform: suspend (T1, T2, T3, T4, T5, T6, T7, T8, T9) -> R
): Flow<R> = kotlinx.coroutines.flow.combine(
    flow1, flow2, flow3, flow4, flow5, flow6, flow7, flow8, flow9
) { args: Array<*> ->
    transform(
        args[0] as T1,
        args[1] as T2,
        args[2] as T3,
        args[3] as T4,
        args[4] as T5,
        args[5] as T6,
        args[6] as T7,
        args[7] as T8,
        args[8] as T9
    )
}

data class AppConfig(
    val baseCurrency: String,
    val payday: Int,
    val bankOfTheMonth: String,
    val isPushNotificationsEnabled: Boolean,
    val isBankPushInterceptEnabled: Boolean,
    val isZenmoneyPushInterceptEnabled: Boolean,
    val themeMode: AppThemeMode,
    val spamKeywords: Set<String> = emptySet()
)

class FinanceViewModel(application: Application) : AndroidViewModel(application) {
    val backupRepository: BackupRepository
    private val repository: FinanceRepository

    val geminiPrefs = GeminiPreferenceManager(application)
    val geminiService = GeminiService(geminiPrefs)
    val userFinancePrefs = UserFinancePreferences(application)
    val receiptPreferenceManager = com.example.service.receipt.ReceiptPreferenceManager(application)
    val receiptFileManager = com.example.service.receipt.ReceiptFileManager(application)

    private val _receiptApiKey = MutableStateFlow(receiptPreferenceManager.getApiKey())
    val receiptApiKey: StateFlow<String> = _receiptApiKey.asStateFlow()

    private val _baseCurrency = MutableStateFlow("RUB")
    val baseCurrency: StateFlow<String> = _baseCurrency.asStateFlow()

    private val _payday = MutableStateFlow(userFinancePrefs.getPaydayDay())
    val payday: StateFlow<Int> = _payday.asStateFlow()

    private val _bankOfTheMonth = MutableStateFlow(userFinancePrefs.getBankOfTheMonth())
    val bankOfTheMonth: StateFlow<String> = _bankOfTheMonth.asStateFlow()

    private val _isPushNotificationsEnabled = MutableStateFlow(userFinancePrefs.isPushNotificationsEnabled())
    val isPushNotificationsEnabled: StateFlow<Boolean> = _isPushNotificationsEnabled.asStateFlow()

    private val _isBankPushInterceptEnabled = MutableStateFlow(userFinancePrefs.isBankPushInterceptEnabled())
    private val _isZenmoneyPushInterceptEnabled = MutableStateFlow(userFinancePrefs.isZenmoneyPushInterceptEnabled())

    private val _themeMode = MutableStateFlow(userFinancePrefs.getThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _spamKeywords = MutableStateFlow(userFinancePrefs.getSpamKeywords())
    val spamKeywords: StateFlow<Set<String>> = _spamKeywords.asStateFlow()

    private val appConfigFlow = combine(
        _baseCurrency,
        _payday,
        _bankOfTheMonth,
        combine(
            _isPushNotificationsEnabled,
            _isBankPushInterceptEnabled,
            _isZenmoneyPushInterceptEnabled,
            _themeMode,
            _spamKeywords
        ) { pushEnabled, bankIntercept, zenmoneyIntercept, theme, spam ->
            listOf(pushEnabled, bankIntercept, zenmoneyIntercept, theme, spam)
        }
    ) { curr, payday, bank, extras ->
        AppConfig(
            baseCurrency = curr,
            payday = payday,
            bankOfTheMonth = bank,
            isPushNotificationsEnabled = extras[0] as Boolean,
            isBankPushInterceptEnabled = extras[1] as Boolean,
            isZenmoneyPushInterceptEnabled = extras[2] as Boolean,
            themeMode = extras[3] as AppThemeMode,
            spamKeywords = extras[4] as Set<String>
        )
    }

    private val _statusMessage = MutableStateFlow<String?>(null)

    private val _aiMessages = MutableStateFlow<List<AiMessage>>(emptyList())
    private val _aiInputText = MutableStateFlow("")
    private val _aiState = MutableStateFlow<AiState>(AiState.Idle)
    private val _userApiKey = MutableStateFlow(geminiPrefs.getUserApiKey())
    private val _isAiConfigured = MutableStateFlow(geminiPrefs.isApiKeyConfigured())

    private val _isEveningSummaryEnabled = MutableStateFlow(userFinancePrefs.isEveningSummaryEnabled())
    val isEveningSummaryEnabledFlow: StateFlow<Boolean> = _isEveningSummaryEnabled.asStateFlow()

    private val _eveningSummaryTime = MutableStateFlow(userFinancePrefs.getEveningSummaryTime())
    val eveningSummaryTimeFlow: StateFlow<String> = _eveningSummaryTime.asStateFlow()

    init {
        val database = AppDatabase.getDatabase(application, viewModelScope)
        repository = FinanceRepository(database)
        backupRepository = BackupRepository(
            application,
            database,
            database.accountDao(),
            database.categoryDao(),
            database.transactionDao(),
            database.budgetDao(),
            database.goalDao(),
            database.debtDao(),
            database.plannedTransactionDao(),
            userFinancePrefs,
            database.receiptDao(),
            receiptFileManager
        )
        
        // Restore evening summary schedule if enabled
        if (_isEveningSummaryEnabled.value) {
            com.example.service.EveningSummaryScheduler.schedule(getApplication(), _eveningSummaryTime.value, forceUpdate = false)
        }

        // Restore saved Gemini chat history
        viewModelScope.launch {
            repository.allAiMessages.collect { messages ->
                _aiMessages.value = messages
            }
        }
    }

    private val baseFinanceFlow = combine10(
        repository.allAccounts,
        repository.allCategories,
        repository.allTransactions,
        repository.allPlannedTransactions,
        repository.allBudgets,
        repository.allGoals,
        repository.allDebts,
        repository.unprocessedNotifications,
        appConfigFlow,
        _statusMessage
    ) { accounts, categories, transactions, plannedTransactions, budgets, goals, debts, pendingNotifications, config, status ->
        // 1. Total Balance in base currency
        val activeAccounts = accounts.filter { !it.isArchived && it.includeInTotal }
        val totalBalance = activeAccounts.sumOf { acc ->
            CurrencyHelper.convert(acc.balance, acc.currency, config.baseCurrency)
        }

        // 2. Financial cycle based on Payday (starts on payday, ends day before next payday)
        val paydayPeriod = userFinancePrefs.calculatePaydayPeriod(config.payday)
        val thisMonthTransactions = transactions.filter {
            it.timestamp >= paydayPeriod.startTime && it.timestamp <= paydayPeriod.endTime && !it.excludeFromStats
        }

        val monthlyIncome = thisMonthTransactions.sumOf { tx ->
            val acc = accounts.find { it.id == tx.accountId }
            val toAcc = accounts.find { it.id == tx.toAccountId }
            val accInAnalytics = acc?.includeInAnalytics ?: true
            val toAccInAnalytics = toAcc?.includeInAnalytics ?: true
            
            val convertedAmount = CurrencyHelper.convert(tx.amount, acc?.currency ?: config.baseCurrency, config.baseCurrency)

            if (tx.type == "INCOME" && accInAnalytics) {
                convertedAmount
            } else if (tx.type == "TRANSFER" && !accInAnalytics && toAccInAnalytics) {
                convertedAmount
            } else {
                0.0
            }
        }

        val monthlyExpense = thisMonthTransactions.sumOf { tx ->
            val acc = accounts.find { it.id == tx.accountId }
            val toAcc = accounts.find { it.id == tx.toAccountId }
            val accInAnalytics = acc?.includeInAnalytics ?: true
            val toAccInAnalytics = toAcc?.includeInAnalytics ?: true
            
            val convertedAmount = CurrencyHelper.convert(tx.amount, acc?.currency ?: config.baseCurrency, config.baseCurrency)

            if (tx.type == "EXPENSE" && accInAnalytics) {
                convertedAmount
            } else if (tx.type == "TRANSFER" && accInAnalytics && !toAccInAnalytics) {
                convertedAmount
            } else {
                0.0
            }
        }

        // 3. Category spending breakdown
        val expenseTx = thisMonthTransactions.filter { tx ->
            val acc = accounts.find { it.id == tx.accountId }
            val toAcc = accounts.find { it.id == tx.toAccountId }
            val accInAnalytics = acc?.includeInAnalytics ?: true
            val toAccInAnalytics = toAcc?.includeInAnalytics ?: true

            val isExpense = tx.type == "EXPENSE" && accInAnalytics
            val isTransferOut = tx.type == "TRANSFER" && accInAnalytics && !toAccInAnalytics
            isExpense || isTransferOut
        }
        val catMap = categories.associateBy { it.id }
        val spendingByCat = mutableMapOf<String, Double>()
        expenseTx.forEach { tx ->
            val acc = accounts.find { it.id == tx.accountId }
            val toAcc = accounts.find { it.id == tx.toAccountId }
            val accInAnalytics = acc?.includeInAnalytics ?: true
            val toAccInAnalytics = toAcc?.includeInAnalytics ?: true
            val isTransferOut = tx.type == "TRANSFER" && accInAnalytics && !toAccInAnalytics

            val curr = acc?.currency ?: config.baseCurrency
            val convertedAmount = CurrencyHelper.convert(tx.amount, curr, config.baseCurrency)

            val key = when {
                tx.debtId != null -> "debt_${tx.debtId}"
                tx.categoryId != null -> "cat_${tx.categoryId}"
                isTransferOut -> "transfer_out"
                else -> "uncategorized"
            }
            spendingByCat[key] = (spendingByCat[key] ?: 0.0) + convertedAmount
        }

        val debtsMap = debts.associateBy { it.id }
        val categorySpendings = spendingByCat.mapNotNull { (key, amount) ->
            val cat = when {
                key.startsWith("debt_") -> {
                    val debtId = key.removePrefix("debt_").toLongOrNull()
                    val debt = debtsMap[debtId]
                    val debtName = debt?.personName ?: "Неизвестный долг"
                    CategoryEntity(
                        id = -(debtId ?: 1L) - 100000L,
                        name = "Долг: $debtName",
                        iconName = "money_off",
                        colorHex = "#F44336",
                        type = "EXPENSE"
                    )
                }
                key.startsWith("cat_") -> {
                    val catId = key.removePrefix("cat_").toLongOrNull() ?: -1L
                    catMap[catId] ?: CategoryEntity(id = -1L, name = "Без категории", iconName = "more_horiz", colorHex = "#94A3B8", type = "EXPENSE")
                }
                key == "transfer_out" -> {
                    CategoryEntity(id = -2L, name = "Переводы", iconName = "swap_horiz", colorHex = "#9E9E9E", type = "EXPENSE")
                }
                else -> {
                    CategoryEntity(id = -3L, name = "Без категории", iconName = "more_horiz", colorHex = "#94A3B8", type = "EXPENSE")
                }
            }
            val pct = if (monthlyExpense > 0) (amount / monthlyExpense).toFloat() else 0f
            CategorySpending(cat, amount, pct)
        }.sortedByDescending { it.totalAmount }

        // 4. Budget progresses (for current payday period)
        val activeBudgets = budgets.filter { it.periodMonth == paydayPeriod.periodKey }
        val budgetProgresses = activeBudgets.map { budget ->
            val category = budget.categoryId?.let { catMap[it] }
            val spent = if (budget.categoryId == null) {
                monthlyExpense
            } else {
                spendingByCat["cat_${budget.categoryId}"] ?: 0.0
            }
            val percent = if (budget.limitAmount > 0) (spent / budget.limitAmount).toFloat() else 0f
            BudgetProgress(
                budget = budget,
                category = category,
                spent = spent,
                limit = budget.limitAmount,
                percent = percent,
                isOverBudget = spent > budget.limitAmount
            )
        }

        // 5. Debts summary
        val activeDebts = debts.filter { !it.isSettled }
        val totalOwedToMe = activeDebts.filter { it.isOwedToMe }.sumOf { it.amount }
        val totalIOwe = activeDebts.filter { !it.isOwedToMe }.sumOf { it.amount }

        FinanceUiState(
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            plannedTransactions = plannedTransactions,
            budgets = budgets,
            goals = goals,
            debts = debts,
            pendingNotifications = pendingNotifications,
            baseCurrency = config.baseCurrency,
            totalBalance = totalBalance,
            monthlyIncome = monthlyIncome,
            monthlyExpense = monthlyExpense,
            categorySpendings = categorySpendings,
            budgetProgresses = budgetProgresses,
            totalOwedToMe = totalOwedToMe,
            totalIOwe = totalIOwe,
            statusMessage = status,
            payday = config.payday,
            paydayPeriodLabel = paydayPeriod.periodLabel,
            daysUntilPayday = paydayPeriod.daysUntilPayday,
            dayOfCycle = paydayPeriod.dayOfCycle,
            totalDaysInCycle = paydayPeriod.totalDaysInCycle,
            bankOfTheMonth = config.bankOfTheMonth,
            isPushNotificationsEnabled = config.isPushNotificationsEnabled,
            isBankPushInterceptEnabled = config.isBankPushInterceptEnabled,
            isZenmoneyPushInterceptEnabled = config.isZenmoneyPushInterceptEnabled,
            themeMode = config.themeMode,
            spamKeywords = config.spamKeywords
        )
    }

    private val _isFirstLaunch = MutableStateFlow(userFinancePrefs.isFirstLaunch())

    val uiState: StateFlow<FinanceUiState> = combine(
        baseFinanceFlow,
        _aiMessages,
        _aiState,
        _isAiConfigured,
        _userApiKey,
        _isFirstLaunch,
        _aiInputText,
        _receiptApiKey,
        repository.receiptTransactionIds
    ) { params ->
        val baseState = params[0] as FinanceUiState
        val messages = params[1] as List<AiMessage>
        val aiState = params[2] as AiState
        val isAiConfigured = params[3] as Boolean
        val userKey = params[4] as String
        val isFirstLaunch = params[5] as Boolean
        val aiInputText = params[6] as String
        val receiptKey = params[7] as String
        @Suppress("UNCHECKED_CAST")
        val receiptTxIds = params[8] as Set<Long>
        baseState.copy(
            aiMessages = messages,
            aiState = aiState,
            isAiConfigured = isAiConfigured,
            userGeminiApiKey = userKey,
            geminiApiKeyMasked = geminiPrefs.getMaskedApiKey(),
            isFirstLaunch = isFirstLaunch,
            aiInputText = aiInputText,
            isReceiptApiKeyConfigured = receiptKey.isNotBlank(),
            receiptApiKey = receiptKey,
            receiptApiKeyMasked = receiptPreferenceManager.getMaskedApiKey(),
            receiptTransactionIds = receiptTxIds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FinanceUiState(isLoading = true)
    )

    private val _historyPeriodType = MutableStateFlow(
        com.example.ui.screens.transactions.HistoryPeriodType.fromString(userFinancePrefs.getHistoryPeriodType())
    )
    val historyPeriodType: StateFlow<com.example.ui.screens.transactions.HistoryPeriodType> = _historyPeriodType.asStateFlow()

    private val _historyCustomRange = MutableStateFlow(userFinancePrefs.getHistoryCustomRange())
    val historyCustomRange: StateFlow<Pair<Long, Long>> = _historyCustomRange.asStateFlow()

    private val _historyLimit = MutableStateFlow(50)
    val historyLimit: StateFlow<Int> = _historyLimit.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val historySummary: StateFlow<com.example.data.dao.PeriodSummaryResult> = combine(
        _historyPeriodType,
        _historyCustomRange
    ) { type, customRange ->
        when (type) {
            com.example.ui.screens.transactions.HistoryPeriodType.WEEK -> {
                val (start, end) = com.example.ui.screens.transactions.HistoryPeriodHelper.getWeekRange()
                Pair(start as Long?, end as Long?)
            }
            com.example.ui.screens.transactions.HistoryPeriodType.MONTH -> {
                val (start, end) = com.example.ui.screens.transactions.HistoryPeriodHelper.getMonthRange()
                Pair(start as Long?, end as Long?)
            }
            com.example.ui.screens.transactions.HistoryPeriodType.ALL_TIME -> Pair(null, null)
            com.example.ui.screens.transactions.HistoryPeriodType.CUSTOM -> {
                val (start, end) = com.example.ui.screens.transactions.HistoryPeriodHelper.normalizeCustomRange(customRange.first, customRange.second)
                Pair(start as Long?, end as Long?)
            }
        }
    }.flatMapLatest { (start, end) ->
        repository.getPeriodSummary(start, end)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = com.example.data.dao.PeriodSummaryResult(0, 0.0)
    )

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val historyTransactions: StateFlow<List<TransactionEntity>> = combine(
        _historyPeriodType,
        _historyCustomRange
    ) { type, customRange ->
        val bounds = when (type) {
            com.example.ui.screens.transactions.HistoryPeriodType.WEEK -> {
                val (start, end) = com.example.ui.screens.transactions.HistoryPeriodHelper.getWeekRange()
                Pair(start as Long?, end as Long?)
            }
            com.example.ui.screens.transactions.HistoryPeriodType.MONTH -> {
                val (start, end) = com.example.ui.screens.transactions.HistoryPeriodHelper.getMonthRange()
                Pair(start as Long?, end as Long?)
            }
            com.example.ui.screens.transactions.HistoryPeriodType.ALL_TIME -> Pair(null, null)
            com.example.ui.screens.transactions.HistoryPeriodType.CUSTOM -> {
                val (start, end) = com.example.ui.screens.transactions.HistoryPeriodHelper.normalizeCustomRange(customRange.first, customRange.second)
                Pair(start as Long?, end as Long?)
            }
        }
        Pair(bounds.first, bounds.second)
    }.flatMapLatest { (start, end) ->
        repository.getHistoryTransactions(start, end)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun setHistoryPeriodType(type: com.example.ui.screens.transactions.HistoryPeriodType) {
        _historyPeriodType.value = type
        userFinancePrefs.setHistoryPeriodType(type.name)
    }

    fun setHistoryCustomRange(startTime: Long, endTime: Long) {
        val normalized = com.example.ui.screens.transactions.HistoryPeriodHelper.normalizeCustomRange(startTime, endTime)
        _historyCustomRange.value = normalized
        userFinancePrefs.setHistoryCustomRange(normalized.first, normalized.second)
        _historyPeriodType.value = com.example.ui.screens.transactions.HistoryPeriodType.CUSTOM
        userFinancePrefs.setHistoryPeriodType(com.example.ui.screens.transactions.HistoryPeriodType.CUSTOM.name)
    }

    fun loadMoreHistoryTransactions() {
        // No-op: all transactions for selected period are loaded dynamically
        _historyLimit.update { it + 50 }
    }

    fun setThemeMode(mode: AppThemeMode) {
        userFinancePrefs.setThemeMode(mode)
        _themeMode.value = mode
    }

    fun setBaseCurrency(currency: String) {
        _baseCurrency.value = currency
    }

    fun addTransaction(
        type: String,
        amount: Double,
        accountId: Long,
        toAccountId: Long? = null,
        categoryId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        note: String = "",
        tag: String = "",
        excludeFromStats: Boolean = false,
        goalId: Long? = null,
        debtId: Long? = null,
        fromGoalId: Long? = null,
        toGoalId: Long? = null
    ) {
        viewModelScope.launch {
            repository.addTransaction(
                TransactionEntity(
                    type = type,
                    amount = amount,
                    accountId = accountId,
                    toAccountId = toAccountId,
                    categoryId = categoryId,
                    timestamp = timestamp,
                    note = note,
                    tag = tag,
                    excludeFromStats = excludeFromStats,
                    goalId = goalId,
                    debtId = debtId,
                    fromGoalId = fromGoalId,
                    toGoalId = toGoalId
                )
            )
            _statusMessage.value = "Операция успешно добавлена"
        }
    }

    fun deleteTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            repository.deleteTransaction(transaction)
            _statusMessage.value = "Операция удалена"
        }
    }

    fun updateTransaction(
        oldTransaction: TransactionEntity,
        newTransaction: TransactionEntity
    ) {
        viewModelScope.launch {
            repository.updateTransaction(oldTransaction, newTransaction)
            _statusMessage.value = "Операция успешно обновлена"
        }
    }


    val receiptQrService: com.example.service.receipt.ReceiptQrService by lazy {
        com.example.service.receipt.ReceiptQrService(repository)
    }

    fun saveReceiptApiKey(apiKey: String) {
        receiptPreferenceManager.saveApiKey(apiKey)
        _receiptApiKey.value = receiptPreferenceManager.getApiKey()
        _statusMessage.value = "Ключ «Проверка чека» сохранён"
    }

    fun clearReceiptApiKey() {
        receiptPreferenceManager.clearApiKey()
        _receiptApiKey.value = ""
        _statusMessage.value = "Ключ «Проверка чека» удалён"
    }

    private val _receiptQrLoading = kotlinx.coroutines.flow.MutableStateFlow(false)
    val receiptQrLoading: kotlinx.coroutines.flow.StateFlow<Boolean> = _receiptQrLoading.asStateFlow()

    private val _receiptQrError = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val receiptQrError: kotlinx.coroutines.flow.StateFlow<String?> = _receiptQrError.asStateFlow()

    fun clearReceiptQrError() {
        _receiptQrError.value = null
    }

    fun getReceiptForTransaction(transactionId: Long): kotlinx.coroutines.flow.Flow<com.example.data.entity.ReceiptWithItems?> {
        return repository.getReceiptByTransactionId(transactionId)
    }

    fun attachReceiptPhoto(transactionId: Long, photoPath: String) {
        viewModelScope.launch {
            val existing = repository.getReceiptEntityByTransactionId(transactionId)
            if (existing != null) {
                repository.updateReceipt(existing.copy(imagePath = photoPath))
            } else {
                repository.insertReceipt(
                    com.example.data.entity.ReceiptEntity(
                        transactionId = transactionId,
                        imagePath = photoPath
                    )
                )
            }
            _statusMessage.value = "Фото чека сохранено"
        }
    }

    fun deleteReceiptPhoto(transactionId: Long) {
        viewModelScope.launch {
            repository.deleteReceiptPhoto(transactionId)
            _statusMessage.value = "Фото чека удалено"
        }
    }

    fun fetchAndAttachReceiptQr(
        transactionId: Long,
        qrRaw: String,
        onResult: ((Boolean, String?) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _receiptQrLoading.value = true
            _receiptQrError.value = null
            val apiKey = receiptPreferenceManager.getApiKey()
            val result = receiptQrService.processAndSaveReceiptQr(transactionId, qrRaw, apiKey)
            _receiptQrLoading.value = false
            result.onSuccess {
                _statusMessage.value = "Данные чека успешно получены из ФНС"
                onResult?.invoke(true, null)
            }.onFailure { err ->
                val msg = err.message ?: "Ошибка получения данных чека"
                _receiptQrError.value = msg
                _statusMessage.value = msg
                onResult?.invoke(false, msg)
            }
        }
    }

    fun deleteReceiptQrData(transactionId: Long) {
        viewModelScope.launch {
            repository.deleteReceiptQrData(transactionId)
            _statusMessage.value = "Данные QR-чека удалены"
        }
    }

    fun isEveningSummaryEnabled(): Boolean {
        return _isEveningSummaryEnabled.value
    }

    fun setEveningSummaryEnabled(enabled: Boolean) {
        userFinancePrefs.setEveningSummaryEnabled(enabled)
        _isEveningSummaryEnabled.value = enabled
        if (enabled) {
            com.example.service.EveningSummaryScheduler.schedule(getApplication(), _eveningSummaryTime.value, forceUpdate = true)
        } else {
            com.example.service.EveningSummaryScheduler.cancel(getApplication())
        }
    }

    fun getEveningSummaryTime(): String {
        return _eveningSummaryTime.value
    }

    fun setEveningSummaryTime(time: String) {
        userFinancePrefs.setEveningSummaryTime(time)
        _eveningSummaryTime.value = time
        if (_isEveningSummaryEnabled.value) {
            com.example.service.EveningSummaryScheduler.schedule(getApplication(), time, forceUpdate = true)
        }
    }

    fun setPushNotificationsEnabled(enabled: Boolean) {
        userFinancePrefs.setPushNotificationsEnabled(enabled)
        _isPushNotificationsEnabled.value = enabled
        _statusMessage.value = if (enabled) "Пуш-уведомления включены" else "Пуш-уведомления отключены"
    }

    fun setBankPushInterceptEnabled(enabled: Boolean) {
        userFinancePrefs.setBankPushInterceptEnabled(enabled)
        _isBankPushInterceptEnabled.value = enabled
    }

    fun setZenmoneyPushInterceptEnabled(enabled: Boolean) {
        userFinancePrefs.setZenmoneyPushInterceptEnabled(enabled)
        _isZenmoneyPushInterceptEnabled.value = enabled
    }

    fun sendTestPushNotification() {
        PushNotificationHelper.sendTestReminder(getApplication())
        _statusMessage.value = "Тестовое пуш-уведомление отправлено"
    }

    fun sendTestEveningSummary() {
        PushNotificationHelper.sendTestEveningSummary(getApplication())
        _statusMessage.value = "Тестовая вечерняя сводка отправлена"
    }

    fun addAccount(
        name: String,
        type: String,
        initialBalance: Double,
        currency: String,
        colorHex: String,
        iconName: String,
        includeInTotal: Boolean,
        includeInAnalytics: Boolean
    ) {
        viewModelScope.launch {
            repository.insertAccount(
                AccountEntity(
                    name = name,
                    type = type,
                    balance = initialBalance,
                    currency = currency,
                    colorHex = colorHex,
                    iconName = iconName,
                    includeInTotal = includeInTotal,
                    includeInAnalytics = includeInAnalytics
                )
            )
            _statusMessage.value = "Счёт «$name» создан"
        }
    }

    fun updateAccount(account: AccountEntity) {
        viewModelScope.launch {
            repository.updateAccount(account)
            _statusMessage.value = "Счёт обновлён"
        }
    }

    fun archiveAccount(account: AccountEntity) {
        viewModelScope.launch {
            repository.updateAccount(account.copy(isArchived = !account.isArchived))
            _statusMessage.value = if (!account.isArchived) "Счёт архивирован" else "Счёт восстановлен"
        }
    }

    fun deleteAccount(account: AccountEntity) {
        viewModelScope.launch {
            repository.deleteAccount(account)
            _statusMessage.value = "Счёт удалён"
        }
    }

    fun updateAccountsOrder(reorderedAccounts: List<AccountEntity>) {
        viewModelScope.launch {
            val updatedAccounts = reorderedAccounts.mapIndexed { index, account ->
                account.copy(orderIndex = index)
            }
            repository.updateAccounts(updatedAccounts)
        }
    }

    fun updateCategory(category: com.example.data.entity.CategoryEntity) {
        viewModelScope.launch {
            repository.updateCategory(category)
        }
    }

    fun deleteCategory(category: com.example.data.entity.CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
        }
    }

    fun addCategory(name: String, type: String, iconName: String, colorHex: String) {
        viewModelScope.launch {
            repository.insertCategory(
                CategoryEntity(
                    name = name,
                    type = type,
                    iconName = iconName,
                    colorHex = colorHex
                )
            )
            _statusMessage.value = "Категория «$name» добавлена"
        }
    }

    fun addBudget(categoryId: Long?, limitAmount: Double, periodKey: String = "") {
        viewModelScope.launch {
            val key = periodKey.ifEmpty {
                val config = appConfigFlow.first()
                userFinancePrefs.calculatePaydayPeriod(config.payday).periodKey
            }
            val existing = uiState.value.budgets.find { it.categoryId == categoryId && it.periodMonth == key }
            if (existing != null) {
                repository.insertBudget(existing.copy(limitAmount = limitAmount))
            } else {
                repository.insertBudget(
                    BudgetEntity(
                        categoryId = categoryId,
                        limitAmount = limitAmount,
                        periodMonth = key
                    )
                )
            }
            _statusMessage.value = "Лимит бюджета установлен"
        }
    }

    fun deleteBudget(budget: BudgetEntity) {
        viewModelScope.launch {
            repository.deleteBudget(budget)
            _statusMessage.value = "Бюджет удален"
        }
    }

    fun addGoal(name: String, targetAmount: Double, currentAmount: Double = 0.0, colorHex: String, iconName: String) {
        viewModelScope.launch {
            repository.insertGoal(
                GoalEntity(
                    name = name,
                    targetAmount = targetAmount,
                    currentAmount = currentAmount,
                    colorHex = colorHex,
                    iconName = iconName
                )
            )
            _statusMessage.value = "Цель «$name» создана"
        }
    }

    fun contributeToGoal(goalId: Long, amount: Double, accountId: Long) {
        viewModelScope.launch {
            val goal = repository.getGoalById(goalId)
            val goalName = goal?.name ?: "Копилка"
            repository.addTransaction(
                TransactionEntity(
                    type = "TRANSFER",
                    amount = amount,
                    accountId = accountId,
                    toAccountId = null,
                    goalId = goalId,
                    toGoalId = goalId,
                    timestamp = System.currentTimeMillis(),
                    note = "Пополнение: $goalName",
                    tag = "копилка,цель",
                    excludeFromStats = true
                )
            )
            _statusMessage.value = "В копилку «$goalName» внесено ${CurrencyHelper.formatAmount(amount, "RUB")}"
        }
    }

    fun updateGoal(goal: GoalEntity) {
        viewModelScope.launch {
            repository.updateGoal(goal)
            _statusMessage.value = "Копилка обновлена"
        }
    }

    fun deleteGoal(goal: GoalEntity) {
        viewModelScope.launch {
            repository.deleteGoal(goal)
            _statusMessage.value = "Цель удалена"
        }
    }

    fun updateDebt(debt: DebtEntity) {
        viewModelScope.launch {
            repository.updateDebt(debt)
            _statusMessage.value = "Долг обновлен"
        }
    }

    fun addDebt(personName: String, amount: Double, isOwedToMe: Boolean, note: String) {
        viewModelScope.launch {
            repository.insertDebt(
                DebtEntity(
                    personName = personName,
                    amount = amount,
                    isOwedToMe = isOwedToMe,
                    note = note,
                    isSettled = false
                )
            )
            _statusMessage.value = "Запись о долге сохранена"
        }
    }

    fun toggleDebtSettled(debt: DebtEntity) {
        viewModelScope.launch {
            repository.updateDebt(debt.copy(isSettled = !debt.isSettled))
            _statusMessage.value = if (!debt.isSettled) "Долг закрыт" else "Долг возобновлен"
        }
    }

    fun deleteDebt(debt: DebtEntity) {
        viewModelScope.launch {
            repository.deleteDebt(debt)
            _statusMessage.value = "Долг удален"
        }
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    // Pending Notifications management
    fun confirmPendingNotification(
        notification: PendingNotificationEntity,
        accountId: Long,
        categoryId: Long?,
        toAccountId: Long? = null,
        goalId: Long? = null,
        type: String = notification.type,
        note: String? = null
    ) {
        viewModelScope.launch {
            val isZenmoney = notification.packageName == "ru.zenmoney.androidsub" || notification.packageName == "ru.zenmoney.android"
            val finalNote = if (!note.isNullOrBlank()) {
                note.trim()
            } else {
                var autoNote = "${notification.bankName}: ${notification.merchantOrSender}"
                if (isZenmoney) {
                    val cat = notification.rawText.substringBefore(":")
                    if (cat.isNotBlank() && cat != notification.rawText) {
                        autoNote = cat.trim()
                    }
                }
                autoNote
            }
            
            repository.addTransaction(
                TransactionEntity(
                    type = type,
                    amount = notification.amount,
                    accountId = accountId,
                    toAccountId = if (type == "TRANSFER") toAccountId else null,
                    categoryId = if (type != "TRANSFER") categoryId else null,
                    goalId = if (type == "TRANSFER") goalId else null,
                    toGoalId = if (type == "TRANSFER") goalId else null,
                    timestamp = notification.timestamp,
                    note = finalNote,
                    tag = if (isZenmoney) "дзен-мани" else "банк-авто",
                    excludeFromStats = false
                )
            )
            repository.markNotificationProcessed(notification.id)
            _statusMessage.value = "Операция подтверждена и добавлена"
        }
    }

    fun dismissPendingNotification(notification: PendingNotificationEntity) {
        viewModelScope.launch {
            repository.markNotificationProcessed(notification.id)
            _statusMessage.value = "Уведомление пропущено"
        }
    }

    fun deletePendingNotification(notification: PendingNotificationEntity) {
        viewModelScope.launch {
            repository.deletePendingNotification(notification)
        }
    }

    fun addSpamKeyword(keyword: String) {
        userFinancePrefs.addSpamKeyword(keyword)
        _spamKeywords.value = userFinancePrefs.getSpamKeywords()
        _statusMessage.value = "Фраза «$keyword» добавлена в спам-фильтр"
    }

    fun removeSpamKeyword(keyword: String) {
        userFinancePrefs.removeSpamKeyword(keyword)
        _spamKeywords.value = userFinancePrefs.getSpamKeywords()
        _statusMessage.value = "Фраза удалена из спам-фильтра"
    }

    fun addSpamKeywordAndDismiss(notification: PendingNotificationEntity, keyword: String) {
        addSpamKeyword(keyword)
        dismissPendingNotification(notification)
    }

    fun parseAndProcessManualText(text: String) {
        viewModelScope.launch {
            val userStopWords = userFinancePrefs.getSpamKeywords()
            val parsedList = com.example.service.BankNotificationParser.parseNotification(
                text = text,
                userStopWords = userStopWords
            )
            if (parsedList.isEmpty()) {
                _statusMessage.value = "Не удалось распознать операцию или сообщение отфильтровано как реклама"
                return@launch
            }

            val accounts = repository.activeAccounts.firstOrNull() ?: emptyList()
            val categories = repository.allCategories.firstOrNull() ?: emptyList()

            for (parsed in parsedList) {
                val matchedAccount = accounts.find { acc ->
                    (parsed.cardLast4 != null && acc.name.contains(parsed.cardLast4)) ||
                            acc.name.contains(parsed.bankName, ignoreCase = true) ||
                            (acc.currency == parsed.currency && !acc.isArchived)
                } ?: accounts.firstOrNull()

                val matchedCatId = com.example.service.BankNotificationParser.matchCategoryId(
                    categories,
                    parsed.matchedCategoryKeyword
                )

                val pending = PendingNotificationEntity(
                    packageName = "manual.input",
                    bankName = parsed.bankName,
                    rawText = text,
                    type = parsed.type,
                    amount = parsed.amount,
                    currency = parsed.currency,
                    merchantOrSender = parsed.merchant,
                    cardLast4 = parsed.cardLast4,
                    suggestedAccountId = matchedAccount?.id,
                    suggestedCategoryId = matchedCatId
                )
                repository.insertPendingNotification(pending)
            }

            _statusMessage.value = if (parsedList.size == 1) {
                val first = parsedList.first()
                "Распознано: ${first.amount} ${first.currency} (${first.merchant})"
            } else {
                "Распознано операций: ${parsedList.size}"
            }
        }
    }

    fun clearAllData(keepAccountStructure: Boolean = true) {
        viewModelScope.launch {
            repository.clearAllData(keepAccountStructure)
            PlannedPaymentScheduler.cancelAllReminders(getApplication<Application>())
            _statusMessage.value = if (keepAccountStructure) {
                "Все операции очищены, балансы счетов обнулены"
            } else {
                "Все данные и счета полностью очищены"
            }
        }
    }

    fun resetToDemoData() {
        viewModelScope.launch {
            repository.resetData()
            _statusMessage.value = "Базовые данные восстановлены"
        }
    }

    // --- Gemini AI Assistant Actions ---

    fun saveGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        geminiPrefs.saveApiKey(trimmed)
        _userApiKey.value = trimmed
        _isAiConfigured.value = geminiPrefs.isApiKeyConfigured()
        _statusMessage.value = if (trimmed.isNotBlank()) "Ключ Gemini API сохранен" else "Ключ Gemini API удален"
    }

    fun clearGeminiApiKey() {
        geminiPrefs.clearApiKey()
        _userApiKey.value = ""
        _isAiConfigured.value = geminiPrefs.isApiKeyConfigured()
        _statusMessage.value = "Ключ Gemini API удален"
    }

    fun testGeminiApiKey(apiKey: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val result = geminiService.testApiKey(apiKey)
            if (result.isSuccess) {
                onResult(true, result.getOrNull() ?: "Ключ успешно проверен и работает!")
            } else {
                onResult(false, result.exceptionOrNull()?.message ?: "Не удалось проверить ключ")
            }
        }
    }

    fun clearAiChat() {
        _aiMessages.value = emptyList()
        _aiState.value = AiState.Idle
        viewModelScope.launch {
            repository.clearAiMessages()
        }
    }

    fun updateAiInputText(text: String) {
        _aiInputText.value = text
    }

    fun setPayday(day: Int) {
        val validDay = day.coerceIn(1, 31)
        userFinancePrefs.setPaydayDay(validDay)
        _payday.value = validDay
        _statusMessage.value = "День зарплаты установлен на $validDay-е число"
    }

    fun setBankOfTheMonth(bank: String) {
        userFinancePrefs.setBankOfTheMonth(bank)
        _bankOfTheMonth.value = bank
        _statusMessage.value = if (bank == UserFinancePreferences.BANK_YANDEX) {
            "Яндекс Банк выбран основным банком месяца (кэшбэк)"
        } else {
            "ВТБ установлен основным банком"
        }
    }

    fun executeMe2MeTransfer(
        fromAccountId: Long,
        toAccountId: Long,
        amount: Double,
        note: String = "Перевод между своими счетами"
    ) {
        if (fromAccountId == toAccountId) {
            _statusMessage.value = "Счета списания и зачисления должны различаться"
            return
        }
        if (amount <= 0) {
            _statusMessage.value = "Сумма перевода должна быть больше нуля"
            return
        }
        viewModelScope.launch {
            repository.addTransaction(
                TransactionEntity(
                    type = "TRANSFER",
                    amount = amount,
                    accountId = fromAccountId,
                    toAccountId = toAccountId,
                    timestamp = System.currentTimeMillis(),
                    note = note.ifBlank { "Перевод между своими счетами" },
                    tag = "me2me,перевод",
                    excludeFromStats = false
                )
            )
            _statusMessage.value = "Перевод успешно выполнен"
        }
    }

    fun executeIncomeDistribution(
        sourceAccountId: Long,
        allocations: List<com.example.ui.components.AllocationItemData>,
        notePrefix: String = "Распределение средств"
    ) {
        viewModelScope.launch {
            var count = 0
            val now = System.currentTimeMillis()
            allocations.filter { it.amount > 0 }.forEach { alloc ->
                when (alloc.type) {
                    com.example.ui.components.AllocationTargetType.ACCOUNT -> {
                        if (alloc.targetId != sourceAccountId) {
                            repository.addTransaction(
                                TransactionEntity(
                                    type = "TRANSFER",
                                    amount = alloc.amount,
                                    accountId = sourceAccountId,
                                    toAccountId = alloc.targetId,
                                    timestamp = now + (count * 200),
                                    note = "$notePrefix",
                                    tag = "распределение,шлюз,me2me",
                                    excludeFromStats = false
                                )
                            )
                            count++
                        }
                    }
                    com.example.ui.components.AllocationTargetType.CATEGORY -> {
                        repository.addTransaction(
                            TransactionEntity(
                                type = "EXPENSE",
                                amount = alloc.amount,
                                accountId = sourceAccountId,
                                categoryId = alloc.targetId,
                                timestamp = now + (count * 200),
                                note = "$notePrefix",
                                tag = "распределение,шлюз,категория",
                                excludeFromStats = false
                            )
                        )
                        count++
                    }
                    com.example.ui.components.AllocationTargetType.GOAL -> {
                        val goal = repository.getGoalById(alloc.targetId)
                        val goalName = goal?.name ?: "Копилка"
                        repository.addTransaction(
                            TransactionEntity(
                                type = "TRANSFER",
                                amount = alloc.amount,
                                accountId = sourceAccountId,
                                toAccountId = null,
                                goalId = alloc.targetId,
                                timestamp = now + (count * 200),
                                note = "$notePrefix (Копилка: $goalName)",
                                tag = "распределение,шлюз,копилка",
                                excludeFromStats = true
                            )
                        )
                        count++
                    }
                    com.example.ui.components.AllocationTargetType.DEBT -> {
                        repository.addTransaction(
                            TransactionEntity(
                                type = "EXPENSE",
                                amount = alloc.amount,
                                accountId = sourceAccountId,
                                debtId = alloc.targetId,
                                timestamp = now + (count * 200),
                                note = "$notePrefix (Погашение долга/кредита)",
                                tag = "распределение,шлюз,долг",
                                excludeFromStats = false
                            )
                        )
                        count++
                    }
                }
            }
            _statusMessage.value = "Успешно создано $count операций распределения"
        }
    }

    fun applyUserBankStructure() {
        viewModelScope.launch {
            val db = AppDatabase.getDatabase(getApplication(), viewModelScope)
            AppDatabase.applyUserBankStructure(db)
            _statusMessage.value = "Активирована структура ваших банков (ВТБ, Т-Банк, Озон, Альфа, Яндекс)"
        }
    }

    fun askGemini(promptType: AiPromptType, userQuestion: String? = null) {
        if (!geminiPrefs.isApiKeyConfigured()) {
            _aiState.value = AiState.Error("Ключ Gemini API не настроен. Перейдите в Настройки и введите ваш ключ.", isApiKeyMissing = true)
            return
        }

        val questionLabel = if (!userQuestion.isNullOrBlank()) {
            userQuestion
        } else {
            "${promptType.iconEmoji} ${promptType.title}"
        }

        val userMessage = AiMessage(
            sender = MessageSender.USER,
            text = questionLabel,
            promptType = promptType
        )

        val previousMessages = _aiMessages.value
        _aiMessages.value = previousMessages + userMessage
        _aiState.value = AiState.Loading

        viewModelScope.launch {
            repository.saveAiMessage(userMessage)
            executeGeminiRequest(promptType, userQuestion, previousMessages)
        }
    }

    fun retryLastAiRequest() {
        val lastMessage = _aiMessages.value.lastOrNull()
        if (lastMessage == null || lastMessage.sender != MessageSender.USER) {
            _statusMessage.value = "Нет сообщения для повтора"
            return
        }

        if (!geminiPrefs.isApiKeyConfigured()) {
            _aiState.value = AiState.Error("Ключ Gemini API не настроен. Перейдите в Настройки и введите ваш ключ.", isApiKeyMissing = true)
            return
        }

        val previousMessages = _aiMessages.value.dropLast(1)
        _aiState.value = AiState.Loading

        viewModelScope.launch {
            val userQuestion = if (lastMessage.promptType == AiPromptType.CUSTOM) lastMessage.text else null
            val promptType = lastMessage.promptType ?: AiPromptType.CUSTOM
            executeGeminiRequest(promptType, userQuestion, previousMessages)
        }
    }

    private suspend fun executeGeminiRequest(
        promptType: AiPromptType,
        userQuestion: String?,
        previousMessages: List<AiMessage>
    ) {
        val currentState = uiState.value
        val result = geminiService.askAssistant(
            promptType = promptType,
            userQuestion = userQuestion,
            accounts = currentState.accounts,
            categories = currentState.categories,
            transactions = currentState.transactions,
            budgets = currentState.budgetProgresses,
            goals = currentState.goals,
            debts = currentState.debts,
            baseCurrency = currentState.baseCurrency,
            monthlyIncome = currentState.monthlyIncome,
            monthlyExpense = currentState.monthlyExpense,
            categorySpendings = currentState.categorySpendings,
            // GeminiService adds the current user turn itself.
            conversationHistory = previousMessages,
            payday = currentState.payday,
            paydayPeriodLabel = currentState.paydayPeriodLabel,
            daysUntilPayday = currentState.daysUntilPayday,
            bankOfTheMonth = currentState.bankOfTheMonth
        )

        if (result.isSuccess) {
            val answer = result.getOrNull() ?: ""
            val assistantMessage = AiMessage(
                sender = MessageSender.ASSISTANT,
                text = answer,
                promptType = promptType
            )
            _aiMessages.value = _aiMessages.value + assistantMessage
            repository.saveAiMessage(assistantMessage)
            _aiState.value = AiState.Success(answer)
        } else {
            val errorMsg = result.exceptionOrNull()?.message ?: "Произошла ошибка при обращении к Gemini"
            val isKeyMissing = errorMsg.contains("не настроен", ignoreCase = true)
            _aiState.value = AiState.Error(errorMsg, isApiKeyMissing = isKeyMissing)
        }
    }
    // Planned Transactions
    fun addPlannedTransaction(transaction: PlannedTransactionEntity) {
        viewModelScope.launch {
            val id = repository.insertPlannedTransaction(transaction)
            if (transaction.reminderType != "NONE") {
                com.example.service.PlannedPaymentScheduler.scheduleReminder(getApplication(), transaction.copy(id = id))
            }
        }
    }

    fun updatePlannedTransaction(transaction: PlannedTransactionEntity) {
        viewModelScope.launch {
            repository.updatePlannedTransaction(transaction)
            if (transaction.reminderType != "NONE") {
                com.example.service.PlannedPaymentScheduler.scheduleReminder(getApplication(), transaction)
            } else {
                com.example.service.PlannedPaymentScheduler.cancelReminder(getApplication(), transaction.id)
            }
        }
    }

    fun deletePlannedTransaction(transaction: PlannedTransactionEntity) {
        viewModelScope.launch {
            repository.deletePlannedTransaction(transaction)
            com.example.service.PlannedPaymentScheduler.cancelReminder(getApplication(), transaction.id)
        }
    }


    // --- Backup & Restore ---
    fun exportBackupLocal(uri: Uri) {
        viewModelScope.launch {
            try {
                backupRepository.exportLocal(uri)
                _statusMessage.value = "Локальный бэкап успешно сохранен"
            } catch (e: Exception) {
                _statusMessage.value = "Ошибка при экспорте: ${e.message}"
            }
        }
    }

    fun importBackupLocal(uri: Uri) {
        viewModelScope.launch {
            try {
                backupRepository.importLocal(uri)
                _statusMessage.value = "Данные успешно восстановлены из файла"
            } catch (e: Exception) {
                _statusMessage.value = "Ошибка при импорте: ${e.message}"
            }
        }
    }

    fun exportBackupCloud(token: String) {
        viewModelScope.launch {
            try {
                _statusMessage.value = "Сохраняем данные в Яндекс.Диск..."
                backupRepository.exportCloud(token)
                _statusMessage.value = "Бэкап успешно сохранен в Яндекс.Диск"
            } catch (e: Exception) {
                _statusMessage.value = "Ошибка облачного экспорта: ${e.message}"
            }
        }
    }

    fun importBackupCloud(token: String) {
        viewModelScope.launch {
            try {
                _statusMessage.value = "Загружаем данные из Яндекс.Диска..."
                backupRepository.importCloud(token)
                _statusMessage.value = "Данные из облака успешно восстановлены"
            } catch (e: Exception) {
                _statusMessage.value = "Ошибка облачного импорта: ${e.message}"
            }
        }
    }

    fun completeFirstLaunch() {
        userFinancePrefs.setFirstLaunchCompleted()
        _isFirstLaunch.value = false
    }

    fun calculatePeriodComparison(
        periodType: AnalyticsPeriodType,
        now: Long = System.currentTimeMillis()
    ): PeriodComparisonData {
        val state = uiState.value
        val activePayday = userFinancePrefs.calculatePaydayPeriod(state.payday, now)
        return PeriodComparisonHelper.calculate(
            periodType = periodType,
            transactions = state.transactions,
            accounts = state.accounts,
            categoriesMap = state.categories.associateBy { it.id },
            debtsMap = state.debts.associateBy { it.id },
            baseCurrency = state.baseCurrency,
            activePaydayPeriod = activePayday,
            targetPayday = state.payday,
            preferences = userFinancePrefs,
            now = now
        )
    }
}