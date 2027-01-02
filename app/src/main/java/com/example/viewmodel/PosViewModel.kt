package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CigaraRepository
import com.example.data.LocalPosRepository
import com.example.data.NetworkMonitor
import com.example.data.PosDataSource
import com.example.model.AdminBranchAggregator
import com.example.model.AdminBranchSnapshot
import com.example.model.AdminMonitorRange
import com.example.model.BestSellerEntry
import com.example.model.CartItem
import com.example.model.DailyChartPoint
import com.example.model.DailySalesVolumePoint
import com.example.model.DatabaseBackupResult
import com.example.model.DiscountMode
import com.example.model.ExpenseRecord
import com.example.model.FinancialSummary
import com.example.model.Formatters
import com.example.model.MainCashierMember
import com.example.model.MenuCategory
import com.example.model.MenuItem
import com.example.model.OrderType
import com.example.model.PaymentMethod
import com.example.model.ReportPeriod
import com.example.model.SplitPaymentShare
import com.example.model.StoreSettings
import com.example.model.SubscriptionPayment
import com.example.model.SubscriptionStatus
import com.example.model.TenantProfile
import com.example.model.TransactionFeed
import com.example.model.TransactionRecord
import com.example.model.UiState
import com.example.model.VoucherToken
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date
import kotlin.math.ceil

data class CartTotals(
    val subtotal: Long = 0L,
    val discountAmount: Long = 0L,
    val discountLabel: String = "",
    val taxAmount: Long = 0L,
    val totalAmount: Long = 0L,
    val itemCount: Int = 0
)

data class SubscriptionUiSummary(
    val isReady: Boolean = false,
    val status: SubscriptionStatus? = null,
    val serverNowMs: Long = 0L,
    val remainingDays: Long = 0L,
    val isLockedOrExpired: Boolean = false,
    val isHMinus5Warning: Boolean = false
)

enum class DashboardNotificationType {
    PAYMENT_SUCCESS,
    ORDER_ADDED,
    WARNING
}

data class DashboardNotification(
    val id: Long,
    val type: DashboardNotificationType,
    val title: String,
    val message: String,
    val amountLabel: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class PosViewModel(
    private val repository: PosDataSource,
    val currentUserId: String,
    val isAdminAccount: Boolean,
    private val networkMonitor: NetworkMonitor? = null,
    val isLocalPinMode: Boolean = false,
    private val localStoreRepository: LocalPosRepository? = null,
    val isSharedMainStore: Boolean = false
) : ViewModel() {

    private val adminRepository: CigaraRepository? = repository as? CigaraRepository

    private companion object {
        const val TAG = "PosViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val isOnline: StateFlow<Boolean> = (networkMonitor?.isOnlineFlow ?: flowOf(true))
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = networkMonitor?.isOnlineNow() ?: true
        )

    private fun <T> FlowErrorState(
        flow: kotlinx.coroutines.flow.Flow<T>,
        label: String
    ): StateFlow<UiState<T>> = flow
        .map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing $label", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat $label"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val menusState: StateFlow<UiState<List<MenuItem>>> =
        FlowErrorState(repository.observeMenus(currentUserId), "menu")

    private val transactionFeedState: StateFlow<UiState<TransactionFeed>> =
        FlowErrorState(repository.observeTransactionsWithMetadata(currentUserId), "transaksi")

    val transactionsState: StateFlow<UiState<List<TransactionRecord>>> = transactionFeedState
        .map { state ->
            when (state) {
                is UiState.Loading -> UiState.Loading
                is UiState.Error -> UiState.Error(state.message)
                is UiState.Success -> UiState.Success(state.data.transactions)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val pendingTransactionIds: StateFlow<Set<String>> = transactionFeedState
        .map { state -> (state as? UiState.Success)?.data?.pendingWriteIds.orEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptySet()
        )

    val pendingSyncCount: StateFlow<Int> = pendingTransactionIds
        .map { it.size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = 0
        )

    val expensesState: StateFlow<UiState<List<ExpenseRecord>>> =
        FlowErrorState(repository.observeExpenses(currentUserId), "pengeluaran")

    val settingsState: StateFlow<StoreSettings> = repository.observeSettings(currentUserId)
        .map { it ?: StoreSettings(userId = currentUserId) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing settings", error)
            emit(StoreSettings(userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = StoreSettings(userId = currentUserId)
        )

    private val rawSubscription: StateFlow<SubscriptionStatus?> = repository.observeSubscription(currentUserId)
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing subscription", error)
            _statusMessage.value = error.localizedMessage ?: "Gagal memuat lisensi server."
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null
        )

    private val _serverNowMs = MutableStateFlow<Long?>(null)
    val subscriptionSummary: StateFlow<SubscriptionUiSummary> =
        combine(rawSubscription, _serverNowMs) { sub, serverMs ->
            buildSummary(sub, serverMs)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = SubscriptionUiSummary(isReady = false)
        )

    // --- Admin Multi-Tenant Management Streams ---

    val isMainStoreCloudActive: StateFlow<Boolean> = if (isAdminAccount && adminRepository != null) {
        adminRepository.observeMainStoreExists()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = false
            )
    } else {
        MutableStateFlow(false).asStateFlow()
    }

    val mainCashierMembersState: StateFlow<UiState<List<MainCashierMember>>> = if (isAdminAccount && adminRepository != null) {
        FlowErrorState(
            isMainStoreCloudActive.flatMapLatest { active ->
                if (active) adminRepository.observeMainCashierMembers() else flowOf(emptyList())
            },
            "daftar Gmail kasir"
        )
    } else {
        MutableStateFlow<UiState<List<MainCashierMember>>>(UiState.Success(emptyList())).asStateFlow()
    }

    val tenantsState: StateFlow<UiState<List<TenantProfile>>> = if (isAdminAccount && adminRepository != null) {
        val mergedFlow = if (localStoreRepository != null) {
            combine(
                adminRepository.observeAllTenants().catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Error observing remote tenants; keeping local PIN store visible", error)
                    emit(emptyList())
                },
                localStoreRepository.observeTenantProfile(),
                isMainStoreCloudActive
            ) { remote, localProfile, cloudActive ->
                val remoteMain = remote.firstOrNull { it.userId == LocalPosRepository.LOCAL_CASHIER_ID }
                val filteredRemote = remote.filterNot { it.userId == LocalPosRepository.LOCAL_CASHIER_ID }
                val mainEntry = if (cloudActive && remoteMain != null) {
                    remoteMain.copy(
                        ownerEmail = remoteMain.ownerEmail.ifBlank { "Kasir Utama (Cloud Multi-Device)" }
                    )
                } else {
                    localProfile
                }
                (listOf(mainEntry) + filteredRemote)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
        } else {
            adminRepository.observeAllTenants()
        }
        FlowErrorState(mergedFlow, "daftar toko")
    } else {
        MutableStateFlow<UiState<List<TenantProfile>>>(UiState.Success(emptyList())).asStateFlow()
    }

    private val _selectedTenantId = MutableStateFlow<String?>(null)

    val selectedTenant: StateFlow<TenantProfile?> = combine(
        tenantsState,
        _selectedTenantId
    ) { tenantsUi, chosenId ->
        val list = (tenantsUi as? UiState.Success)?.data ?: emptyList()
        list.firstOrNull { it.userId == chosenId }
            ?: list.firstOrNull { it.userId != currentUserId }
            ?: list.firstOrNull()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null
    )

    private val adminTargetUidFlow = selectedTenant.map { it?.userId ?: "" }

    private val rawAdminSubscription = if (isAdminAccount && adminRepository != null) {
        combine(adminTargetUidFlow, isMainStoreCloudActive) { uid, cloudActive -> uid to cloudActive }
            .flatMapLatest { (targetUid, cloudActive) ->
                when {
                    targetUid.isBlank() -> flowOf(null)
                    targetUid == LocalPosRepository.LOCAL_CASHIER_ID && !cloudActive && localStoreRepository != null ->
                        localStoreRepository.observeSubscription(targetUid)
                    else -> adminRepository.observeSubscription(targetUid).catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing admin target subscription", error)
                        emit(null)
                    }
                }
            }
    } else {
        flowOf(null)
    }

    val adminSubscriptionSummary: StateFlow<SubscriptionUiSummary> =
        combine(rawAdminSubscription, _serverNowMs) { sub, serverMs ->
            buildSummary(sub, serverMs)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = SubscriptionUiSummary(isReady = false)
        )

    val adminVouchersState: StateFlow<UiState<List<VoucherToken>>> = if (isAdminAccount && adminRepository != null) {
        FlowErrorState(
            combine(adminTargetUidFlow, isMainStoreCloudActive) { uid, cloudActive -> uid to cloudActive }
                .flatMapLatest { (targetUid, cloudActive) ->
                    when {
                        targetUid.isBlank() -> flowOf(emptyList())
                        targetUid == LocalPosRepository.LOCAL_CASHIER_ID && !cloudActive && localStoreRepository != null ->
                            localStoreRepository.observeVouchers()
                        else -> adminRepository.observeVouchers(targetUid)
                    }
                },
            "voucher toko"
        )
    } else {
        MutableStateFlow<UiState<List<VoucherToken>>>(UiState.Success(emptyList())).asStateFlow()
    }

    val adminPaymentsState: StateFlow<UiState<List<SubscriptionPayment>>> = if (isAdminAccount && adminRepository != null) {
        FlowErrorState(
            combine(adminTargetUidFlow, isMainStoreCloudActive) { uid, cloudActive -> uid to cloudActive }
                .flatMapLatest { (targetUid, cloudActive) ->
                    when {
                        targetUid.isBlank() -> flowOf(emptyList())
                        targetUid == LocalPosRepository.LOCAL_CASHIER_ID && !cloudActive && localStoreRepository != null ->
                            localStoreRepository.observeSubscriptionPayments()
                        else -> adminRepository.observeSubscriptionPayments(targetUid)
                    }
                },
            "riwayat pembayaran"
        )
    } else {
        MutableStateFlow<UiState<List<SubscriptionPayment>>>(UiState.Success(emptyList())).asStateFlow()
    }

    private val _adminMonitorRange = MutableStateFlow(AdminMonitorRange.TODAY)
    val adminMonitorRange: StateFlow<AdminMonitorRange> = _adminMonitorRange.asStateFlow()

    fun setAdminMonitorRange(range: AdminMonitorRange) {
        _adminMonitorRange.value = range
    }

    val adminBranchSnapshot: StateFlow<AdminBranchSnapshot> = if (isAdminAccount && adminRepository != null) {
        combine(
            combine(adminTargetUidFlow, isMainStoreCloudActive) { uid, cloudActive -> uid to cloudActive }
                .flatMapLatest { (targetUid, cloudActive) ->
                    if (targetUid.isBlank()) {
                        flowOf(null)
                    } else {
                        val useLocal = targetUid == LocalPosRepository.LOCAL_CASHIER_ID && !cloudActive && localStoreRepository != null
                        val menusFlow = if (useLocal) {
                            localStoreRepository!!.observeMenus(targetUid)
                        } else {
                            adminRepository.observeMenus(targetUid)
                        }.catch { err ->
                            if (err is CancellationException) throw err
                            Log.w(TAG, "Admin monitor menus error", err)
                            emit(emptyList())
                        }

                        val txFlow = if (useLocal) {
                            localStoreRepository!!.observeTransactionsWithMetadata(targetUid)
                        } else {
                            adminRepository.observeTransactionsWithMetadata(targetUid)
                        }.map { it.transactions }.catch { err ->
                            if (err is CancellationException) throw err
                            Log.w(TAG, "Admin monitor tx error", err)
                            emit(emptyList())
                        }

                        val expFlow = if (useLocal) {
                            localStoreRepository!!.observeExpenses(targetUid)
                        } else {
                            adminRepository.observeExpenses(targetUid)
                        }.catch { err ->
                            if (err is CancellationException) throw err
                            Log.w(TAG, "Admin monitor expenses error", err)
                            emit(emptyList())
                        }

                        combine(menusFlow, txFlow, expFlow) { menus, txs, exps ->
                            Triple(menus, txs, exps)
                        }
                    }
                },
            _adminMonitorRange,
            _serverNowMs
        ) { bundle, range, serverMs ->
            if (bundle == null) {
                AdminBranchSnapshot(isLoaded = false, range = range)
            } else {
                AdminBranchAggregator.buildSnapshot(
                    menus = bundle.first,
                    transactions = bundle.second,
                    expenses = bundle.third,
                    range = range,
                    nowMs = serverMs ?: System.currentTimeMillis()
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AdminBranchSnapshot(isLoaded = false)
        )
    } else {
        MutableStateFlow(AdminBranchSnapshot(isLoaded = false)).asStateFlow()
    }

    private fun buildSummary(sub: SubscriptionStatus?, serverMs: Long?): SubscriptionUiSummary {
        return if (sub == null || serverMs == null) {
            SubscriptionUiSummary(isReady = false)
        } else {
            val expMs = sub.expiredAt?.toDate()?.time ?: 0L
            val diffMs = expMs - serverMs
            val daysLeft = if (diffMs > 0L) ceil(diffMs / 86_400_000.0).toLong() else 0L
            val lockedOrExpired = sub.locked || serverMs >= expMs
            val warningH5 = !lockedOrExpired && daysLeft in 1L..5L
            SubscriptionUiSummary(
                isReady = true,
                status = sub,
                serverNowMs = serverMs,
                remainingDays = daysLeft,
                isLockedOrExpired = lockedOrExpired,
                isHMinus5Warning = warningH5
            )
        }
    }

    // Catalog filters
    private val _selectedCategory = MutableStateFlow(MenuCategory.ALL)
    val selectedCategory: StateFlow<MenuCategory> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Cart state
    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _orderType = MutableStateFlow(OrderType.DINE_IN)
    val orderType: StateFlow<OrderType> = _orderType.asStateFlow()

    private val _tableNumber = MutableStateFlow("Meja 01")
    val tableNumber: StateFlow<String> = _tableNumber.asStateFlow()

    private val _discountMode = MutableStateFlow(DiscountMode.PERCENT)
    val discountMode: StateFlow<DiscountMode> = _discountMode.asStateFlow()

    private val _discountInput = MutableStateFlow("")
    val discountInput: StateFlow<String> = _discountInput.asStateFlow()

    val cartTotals: StateFlow<CartTotals> = combine(
        _cartItems,
        _discountMode,
        _discountInput,
        settingsState
    ) { items, discMode, discRaw, settings ->
        val subtotal = items.sumOf { it.menu.sellingPrice * it.quantity.toLong() }
        val rawNum = discRaw.filter { it.isDigit() }.toLongOrNull() ?: 0L
        val (discountAmt, discountLabel) = when {
            subtotal <= 0L || rawNum <= 0L -> 0L to ""
            discMode == DiscountMode.PERCENT -> {
                val pct = rawNum.coerceIn(0L, 100L)
                (subtotal * pct / 100L) to "${pct}%"
            }
            else -> {
                val amt = rawNum.coerceIn(0L, subtotal)
                amt to Formatters.rupiah(amt)
            }
        }
        val afterDiscount = (subtotal - discountAmt).coerceAtLeast(0L)
        val taxAmt = if (settings.taxEnabled && settings.taxPercent > 0L) {
            afterDiscount * settings.taxPercent / 100L
        } else 0L
        val total = afterDiscount + taxAmt
        CartTotals(
            subtotal = subtotal,
            discountAmount = discountAmt,
            discountLabel = discountLabel,
            taxAmount = taxAmt,
            totalAmount = total,
            itemCount = items.sumOf { it.quantity }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CartTotals()
    )

    // Reports filter
    private val _reportPeriod = MutableStateFlow(ReportPeriod.THIS_MONTH)
    val reportPeriod: StateFlow<ReportPeriod> = _reportPeriod.asStateFlow()

    private val _customDateRange = MutableStateFlow<Pair<Long, Long>?>(null)
    val customDateRange: StateFlow<Pair<Long, Long>?> = _customDateRange.asStateFlow()

    val filteredTransactions: StateFlow<List<TransactionRecord>> = combine(
        transactionsState,
        _reportPeriod,
        _customDateRange,
        _serverNowMs
    ) { txUi, period, customRange, serverMs ->
        val list = (txUi as? UiState.Success)?.data ?: emptyList()
        val nowMs = serverMs ?: System.currentTimeMillis()
        val (startMs, endMs) = computePeriodBounds(period, customRange, nowMs)
        list.filter { tx ->
            val t = tx.createdAt?.toDate()?.time ?: nowMs
            t in startMs..endMs
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    val filteredExpenses: StateFlow<List<ExpenseRecord>> = combine(
        expensesState,
        _reportPeriod,
        _customDateRange,
        _serverNowMs
    ) { expUi, period, customRange, serverMs ->
        val list = (expUi as? UiState.Success)?.data ?: emptyList()
        val nowMs = serverMs ?: System.currentTimeMillis()
        val (startMs, endMs) = computePeriodBounds(period, customRange, nowMs)
        list.filter { exp ->
            val t = exp.createdAt?.toDate()?.time ?: nowMs
            t in startMs..endMs
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    val financialSummary: StateFlow<FinancialSummary> = combine(
        filteredTransactions,
        filteredExpenses
    ) { txs, exps ->
        val grossRevenue = txs.sumOf { it.totalAmount }
        val totalHpp = txs.sumOf { it.totalCost }
        val totalExpenses = exps.sumOf { it.amount }
        val netProfit = grossRevenue - totalHpp - totalExpenses

        val bestMap = mutableMapOf<String, Pair<Long, Long>>()
        txs.forEach { tx ->
            tx.items
                .filterNot { it.menuId.startsWith("split_") }
                .forEach { line ->
                    val cur = bestMap[line.name] ?: (0L to 0L)
                    bestMap[line.name] = (cur.first + line.quantity) to (cur.second + (line.unitPrice * line.quantity))
                }
        }
        val bestSellers = bestMap.entries
            .map { BestSellerEntry(it.key, it.value.first, it.value.second) }
            .sortedByDescending { it.quantitySold }
            .take(5)

        val dayBuckets = linkedMapOf<String, Pair<Long, Long>>()
        txs.sortedBy { it.createdAt?.toDate()?.time ?: 0L }.forEach { tx ->
            val label = Formatters.shortDay(tx.createdAt?.toDate() ?: Date())
            val prev = dayBuckets[label] ?: (0L to 0L)
            dayBuckets[label] = (prev.first + tx.totalAmount) to (prev.second + (tx.totalAmount - tx.totalCost))
        }
        val dailySeries = dayBuckets.entries.map {
            DailyChartPoint(it.key, it.value.first, it.value.second)
        }.takeLast(7)

        FinancialSummary(
            grossRevenue = grossRevenue,
            totalHpp = totalHpp,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            transactionCount = txs.size,
            bestSellers = bestSellers,
            dailySeries = dailySeries
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = FinancialSummary()
    )

    val last7DaysSalesVolume: StateFlow<List<DailySalesVolumePoint>> = combine(
        transactionsState,
        _serverNowMs
    ) { txUi, serverMs ->
        val allTxs = (txUi as? UiState.Success)?.data ?: emptyList()
        val nowMs = serverMs ?: System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }

        val dayBuckets = ArrayList<Triple<Long, Long, Date>>(7)
        for (i in 0..6) {
            val start = cal.timeInMillis
            val date = Date(start)
            val end = start + 86_400_000L - 1L
            dayBuckets.add(Triple(start, end, date))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }

        dayBuckets.map { (startMs, endMs, date) ->
            val dayTxs = allTxs.filter { tx ->
                val t = tx.createdAt?.toDate()?.time ?: nowMs
                t in startMs..endMs
            }
            val itemsSold = dayTxs.sumOf { tx -> tx.items.sumOf { it.quantity } }
            val revenue = dayTxs.sumOf { it.totalAmount }
            DailySalesVolumePoint(
                label = Formatters.shortDay(date),
                fullDateLabel = Formatters.dayWithWeekday(date),
                itemsSold = itemsSold,
                transactionCount = dayTxs.size,
                revenue = revenue
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    // Transient UI events & modals
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _activeReceipt = MutableStateFlow<TransactionRecord?>(null)
    val activeReceipt: StateFlow<TransactionRecord?> = _activeReceipt.asStateFlow()

    private val _activeSplitReceipts = MutableStateFlow<List<TransactionRecord>>(emptyList())
    val activeSplitReceipts: StateFlow<List<TransactionRecord>> = _activeSplitReceipts.asStateFlow()

    private val _activeReceiptPendingSync = MutableStateFlow(false)
    val activeReceiptPendingSync: StateFlow<Boolean> = _activeReceiptPendingSync.asStateFlow()

    private val _dashboardNotification = MutableStateFlow<DashboardNotification?>(null)
    val dashboardNotification: StateFlow<DashboardNotification?> = _dashboardNotification.asStateFlow()

    private var notificationCounter = 0L

    init {
        initializeAndSyncServerClock()
        observeConnectivityForAutoSync()
        if (isAdminAccount && localStoreRepository != null) {
            loadAndMirrorLocalPinStore()
        }
    }

    private fun loadAndMirrorLocalPinStore() {
        val localRepo = localStoreRepository ?: return
        viewModelScope.launch {
            localRepo.ensureLoaded()
        }
    }

    private fun observeConnectivityForAutoSync() {
        viewModelScope.launch {
            isOnline
                .drop(1)
                .distinctUntilChanged()
                .collect { online ->
                    if (online) {
                        syncPendingWritesAndRefresh()
                    }
                }
        }
    }

    fun syncPendingWritesAndRefresh() {
        viewModelScope.launch {
            val hadPending = pendingSyncCount.value > 0
            repository.waitForPendingWrites()
                .onSuccess {
                    if (hadPending) {
                        _statusMessage.value = "Koneksi pulih: transaksi offline berhasil disinkronkan ke server."
                    }
                }
            initializeAndSyncServerClock()
        }
    }

    fun initializeAndSyncServerClock() {
        viewModelScope.launch {
            repository.syncServerTimeAndInitializeStore(currentUserId, isOnline = isOnline.value)
                .onSuccess { serverMs -> _serverNowMs.value = serverMs }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal sinkronisasi server."
                }
        }
    }

    fun refreshServerClock() {
        viewModelScope.launch {
            repository.probeServerTime(currentUserId, isOnline = isOnline.value)
                .onSuccess { serverMs -> _serverNowMs.value = serverMs }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun emitDashboardNotification(
        type: DashboardNotificationType,
        title: String,
        message: String,
        amountLabel: String = ""
    ) {
        notificationCounter += 1L
        _dashboardNotification.value = DashboardNotification(
            id = notificationCounter,
            type = type,
            title = title,
            message = message,
            amountLabel = amountLabel
        )
    }

    fun dismissDashboardNotification(expectedId: Long? = null) {
        val current = _dashboardNotification.value ?: return
        if (expectedId == null || current.id == expectedId) {
            _dashboardNotification.value = null
        }
    }

    fun setCategory(category: MenuCategory) {
        _selectedCategory.value = category
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setOrderType(type: OrderType) {
        _orderType.value = type
    }

    fun setTableNumber(table: String) {
        _tableNumber.value = table
    }

    fun setDiscountMode(mode: DiscountMode) {
        _discountMode.value = mode
    }

    fun setDiscountInput(input: String) {
        _discountInput.value = input.filter { it.isDigit() }
    }

    fun addToCart(menu: MenuItem) {
        if (menu.stock <= 0L || !menu.available) {
            _statusMessage.value = "Stok '${menu.name}' sedang habis."
            return
        }
        var addedQty: Int? = null
        _cartItems.update { list ->
            val idx = list.indexOfFirst { it.menu.id == menu.id }
            if (idx >= 0) {
                val existing = list[idx]
                if (existing.quantity >= menu.stock) {
                    _statusMessage.value = "Jumlah melebihi sisa stok (${menu.stock})."
                    return@update list
                }
                val nextQty = existing.quantity + 1
                addedQty = nextQty
                list.toMutableList().apply {
                    this[idx] = existing.copy(menu = menu, quantity = nextQty)
                }
            } else {
                addedQty = 1
                list + CartItem(menu = menu, quantity = 1)
            }
        }
        addedQty?.let { qty ->
            emitDashboardNotification(
                type = DashboardNotificationType.ORDER_ADDED,
                title = "Order Ditambahkan",
                message = "${menu.name} (${qty}x) masuk keranjang",
                amountLabel = Formatters.rupiah(menu.sellingPrice * qty.toLong())
            )
        }
    }

    fun updateCartQuantity(menuId: String, delta: Int) {
        var incrementedItem: Pair<MenuItem, Int>? = null
        _cartItems.update { list ->
            list.mapNotNull { item ->
                if (item.menu.id != menuId) {
                    item
                } else {
                    val nextQty = item.quantity + delta
                    when {
                        nextQty <= 0 -> null
                        nextQty > item.menu.stock -> {
                            _statusMessage.value = "Stok maksimal untuk '${item.menu.name}' adalah ${item.menu.stock}."
                            item
                        }
                        else -> {
                            if (delta > 0) {
                                incrementedItem = item.menu to nextQty
                            }
                            item.copy(quantity = nextQty)
                        }
                    }
                }
            }
        }
        incrementedItem?.let { (menu, qty) ->
            emitDashboardNotification(
                type = DashboardNotificationType.ORDER_ADDED,
                title = "Order Diperbarui",
                message = "${menu.name} (${qty}x) di keranjang",
                amountLabel = Formatters.rupiah(menu.sellingPrice * qty.toLong())
            )
        }
    }

    fun updateCartItemNote(menuId: String, note: String) {
        _cartItems.update { list ->
            list.map { if (itemMatches(it, menuId)) it.copy(note = note.take(100)) else it }
        }
    }

    private fun itemMatches(item: CartItem, menuId: String) = item.menu.id == menuId

    fun clearCart() {
        _cartItems.value = emptyList()
        _discountInput.value = ""
    }

    fun checkout(paymentMethod: PaymentMethod, cashReceived: Long) {
        val items = _cartItems.value
        val totals = cartTotals.value
        val settings = settingsState.value
        if (items.isEmpty()) return

        if (paymentMethod == PaymentMethod.TUNAI && cashReceived < totals.totalAmount) {
            _statusMessage.value = "Uang tunai kurang dari total bayar."
            return
        }
        val actualReceived = if (paymentMethod == PaymentMethod.TUNAI) cashReceived else totals.totalAmount
        val change = (actualReceived - totals.totalAmount).coerceAtLeast(0L)

        viewModelScope.launch {
            _isBusy.value = true
            repository.checkoutOrder(
                userId = currentUserId,
                cartItems = items,
                orderType = _orderType.value,
                tableNumber = _tableNumber.value,
                paymentMethod = paymentMethod,
                cashierName = settings.cashierName,
                subtotal = totals.subtotal,
                discountAmount = totals.discountAmount,
                discountLabel = totals.discountLabel,
                taxAmount = totals.taxAmount,
                totalAmount = totals.totalAmount,
                cashReceived = actualReceived,
                changeAmount = change,
                isOnline = isOnline.value,
                onQueuedSyncFailure = { err ->
                    _statusMessage.value = "Sinkronisasi transaksi tertunda gagal: ${err.localizedMessage ?: "periksa langganan/stok"}"
                }
            ).onSuccess { outcome ->
                clearCart()
                _activeSplitReceipts.value = emptyList()
                _activeReceiptPendingSync.value = outcome.queuedOffline
                _activeReceipt.value = outcome.record
                val rec = outcome.record
                emitDashboardNotification(
                    type = if (outcome.queuedOffline) DashboardNotificationType.WARNING else DashboardNotificationType.PAYMENT_SUCCESS,
                    title = if (outcome.queuedOffline) "Order Tersimpan Offline" else "Pembayaran Berhasil",
                    message = if (outcome.queuedOffline) {
                        "${rec.receiptNumber} • Otomatis tersinkron saat online"
                    } else {
                        "${rec.receiptNumber} • ${rec.paymentMethod}"
                    },
                    amountLabel = Formatters.rupiah(rec.totalAmount)
                )
                if (!outcome.queuedOffline) {
                    refreshServerClock()
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Transaksi gagal diproses."
                refreshServerClock()
            }
            _isBusy.value = false
        }
    }

    fun checkoutSplitByItem(
        selectedQuantities: Map<String, Int>,
        paymentMethod: PaymentMethod,
        cashReceived: Long
    ) {
        val currentCart = _cartItems.value
        if (currentCart.isEmpty()) return

        val splitItems = currentCart.mapNotNull { item ->
            val q = (selectedQuantities[item.menu.id] ?: 0).coerceIn(0, item.quantity)
            if (q > 0) item.copy(quantity = q) else null
        }
        if (splitItems.isEmpty()) {
            _statusMessage.value = "Pilih minimal 1 item untuk split bill."
            return
        }

        val fullTotals = cartTotals.value
        val splitSubtotal = splitItems.sumOf { it.menu.sellingPrice * it.quantity.toLong() }
        val isPayingAll = splitItems.size == currentCart.size &&
            splitItems.all { s -> currentCart.firstOrNull { it.menu.id == s.menu.id }?.quantity == s.quantity }

        val splitDiscount = when {
            fullTotals.discountAmount <= 0L || fullTotals.subtotal <= 0L -> 0L
            isPayingAll -> fullTotals.discountAmount
            else -> (fullTotals.discountAmount * splitSubtotal) / fullTotals.subtotal
        }
        val afterDisc = (splitSubtotal - splitDiscount).coerceAtLeast(0L)
        val settings = settingsState.value
        val splitTax = if (settings.taxEnabled && settings.taxPercent > 0L) {
            afterDisc * settings.taxPercent / 100L
        } else 0L
        val splitTotal = afterDisc + splitTax

        if (paymentMethod == PaymentMethod.TUNAI && cashReceived < splitTotal) {
            _statusMessage.value = "Uang tunai kurang dari total split item."
            return
        }
        val actualReceived = if (paymentMethod == PaymentMethod.TUNAI) cashReceived else splitTotal
        val change = (actualReceived - splitTotal).coerceAtLeast(0L)
        val splitDiscLabel = if (fullTotals.discountLabel.isNotBlank()) {
            "${fullTotals.discountLabel.take(30)} • Split".take(40)
        } else {
            "Split Item"
        }

        viewModelScope.launch {
            _isBusy.value = true
            repository.checkoutOrder(
                userId = currentUserId,
                cartItems = splitItems,
                orderType = _orderType.value,
                tableNumber = _tableNumber.value,
                paymentMethod = paymentMethod,
                cashierName = settings.cashierName,
                subtotal = splitSubtotal,
                discountAmount = splitDiscount,
                discountLabel = splitDiscLabel,
                taxAmount = splitTax,
                totalAmount = splitTotal,
                cashReceived = actualReceived,
                changeAmount = change,
                isOnline = isOnline.value,
                onQueuedSyncFailure = { err ->
                    _statusMessage.value = "Sinkronisasi split bill tertunda gagal: ${err.localizedMessage ?: "periksa langganan/stok"}"
                }
            ).onSuccess { outcome ->
                val remaining = currentCart.mapNotNull { item ->
                    val paidQty = (selectedQuantities[item.menu.id] ?: 0).coerceIn(0, item.quantity)
                    val leftQty = item.quantity - paidQty
                    if (leftQty > 0) item.copy(quantity = leftQty) else null
                }
                if (remaining.isEmpty()) {
                    clearCart()
                } else {
                    _cartItems.value = remaining
                    if (_discountMode.value == DiscountMode.NOMINAL && splitDiscount > 0L) {
                        val origNominal = _discountInput.value.filter { it.isDigit() }.toLongOrNull() ?: 0L
                        val leftNominal = (origNominal - splitDiscount).coerceAtLeast(0L)
                        _discountInput.value = if (leftNominal > 0L) leftNominal.toString() else ""
                    }
                }
                _activeSplitReceipts.value = emptyList()
                _activeReceiptPendingSync.value = outcome.queuedOffline
                _activeReceipt.value = outcome.record
                val rec = outcome.record
                val remainingCount = remaining.sumOf { it.quantity }
                emitDashboardNotification(
                    type = if (outcome.queuedOffline) DashboardNotificationType.WARNING else DashboardNotificationType.PAYMENT_SUCCESS,
                    title = if (outcome.queuedOffline) "Split Bill Tersimpan Offline" else "Pembayaran Split Item Berhasil",
                    message = if (remainingCount > 0) {
                        "${rec.receiptNumber} • Sisa $remainingCount item di keranjang"
                    } else {
                        "${rec.receiptNumber} • Seluruh pesanan lunas"
                    },
                    amountLabel = Formatters.rupiah(rec.totalAmount)
                )
                if (!outcome.queuedOffline) {
                    refreshServerClock()
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Split bill gagal diproses."
                refreshServerClock()
            }
            _isBusy.value = false
        }
    }

    fun checkoutSplitEqual(shares: List<SplitPaymentShare>) {
        val items = _cartItems.value
        val settings = settingsState.value
        val totals = cartTotals.value
        if (items.isEmpty() || shares.size !in 2..10) return

        val invalidCashShare = shares.firstOrNull {
            it.paymentMethod == PaymentMethod.TUNAI && it.cashReceived < it.totalAmount
        }
        if (invalidCashShare != null) {
            _statusMessage.value = "Tunai untuk Orang ${invalidCashShare.shareIndex} kurang dari tagihan."
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            repository.checkoutSplitShares(
                userId = currentUserId,
                cartItems = items,
                orderType = _orderType.value,
                tableNumber = _tableNumber.value,
                cashierName = settings.cashierName,
                discountLabel = totals.discountLabel,
                shares = shares,
                isOnline = isOnline.value,
                onQueuedSyncFailure = { err ->
                    _statusMessage.value = "Sinkronisasi split bill tertunda gagal: ${err.localizedMessage ?: "periksa langganan/stok"}"
                }
            ).onSuccess { outcome ->
                clearCart()
                _activeSplitReceipts.value = outcome.records
                _activeReceiptPendingSync.value = outcome.queuedOffline
                _activeReceipt.value = outcome.records.firstOrNull()
                val totalPaid = outcome.records.sumOf { it.totalAmount }
                emitDashboardNotification(
                    type = if (outcome.queuedOffline) DashboardNotificationType.WARNING else DashboardNotificationType.PAYMENT_SUCCESS,
                    title = if (outcome.queuedOffline) "Split Bill Tersimpan Offline" else "Pembayaran Split Bill Berhasil",
                    message = "${outcome.records.size} struk split telah diproses",
                    amountLabel = Formatters.rupiah(totalPaid)
                )
                if (!outcome.queuedOffline) {
                    refreshServerClock()
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Split bill gagal diproses."
                refreshServerClock()
            }
            _isBusy.value = false
        }
    }

    fun openReceiptPreview(tx: TransactionRecord) {
        _activeSplitReceipts.value = emptyList()
        _activeReceiptPendingSync.value = tx.id in pendingTransactionIds.value
        _activeReceipt.value = tx
    }

    fun dismissReceiptPreview() {
        _activeReceipt.value = null
        _activeSplitReceipts.value = emptyList()
        _activeReceiptPendingSync.value = false
    }

    fun saveMenuItem(
        existingId: String?,
        name: String,
        category: String,
        costPrice: Long,
        sellingPrice: Long,
        stock: Long,
        imageUri: String,
        available: Boolean,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.upsertMenuItem(
                userId = currentUserId,
                existingId = existingId,
                name = name,
                category = category,
                costPrice = costPrice,
                sellingPrice = sellingPrice,
                stock = stock,
                imageUri = imageUri,
                available = available
            ).onSuccess {
                _statusMessage.value = if (existingId == null) "Menu berhasil ditambahkan." else "Menu diperbarui."
                onDone()
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Gagal menyimpan menu."
            }
            _isBusy.value = false
        }
    }

    fun deleteMenuItem(menuId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteMenuItem(currentUserId, menuId)
                .onSuccess { _statusMessage.value = "Menu dihapus." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal menghapus menu." }
            _isBusy.value = false
        }
    }

    fun addExpense(title: String, category: String, amount: Long, notes: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.addExpense(currentUserId, title, category, amount, notes)
                .onSuccess {
                    _statusMessage.value = "Pengeluaran dicatat."
                    onDone()
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal mencatat pengeluaran." }
            _isBusy.value = false
        }
    }

    fun deleteExpense(expenseId: String) {
        viewModelScope.launch {
            repository.deleteExpense(currentUserId, expenseId)
                .onSuccess { _statusMessage.value = "Pengeluaran dihapus." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal menghapus pengeluaran." }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteTransaction(currentUserId, transactionId)
                .onSuccess { _statusMessage.value = "Riwayat transaksi dihapus." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal menghapus riwayat transaksi." }
            _isBusy.value = false
        }
    }

    fun deleteTransactionsBulk(transactionIds: List<String>) {
        if (transactionIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteTransactionsBulk(currentUserId, transactionIds)
                .onSuccess { deletedCount ->
                    _statusMessage.value = "$deletedCount riwayat transaksi berhasil dihapus."
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Gagal membersihkan riwayat transaksi."
                }
            _isBusy.value = false
        }
    }

    fun setReportPeriod(period: ReportPeriod) {
        _reportPeriod.value = period
    }

    fun setCustomDateRange(startMs: Long, endMs: Long) {
        _customDateRange.value = startMs to endMs
        _reportPeriod.value = ReportPeriod.CUSTOM
    }

    fun updateSettings(
        storeName: String,
        storeAddress: String,
        storePhone: String,
        cashierName: String,
        receiptFooter: String,
        taxEnabled: Boolean,
        taxPercent: Long
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateStoreSettings(
                userId = currentUserId,
                storeName = storeName,
                storeAddress = storeAddress,
                storePhone = storePhone,
                cashierName = cashierName,
                receiptFooter = receiptFooter,
                taxEnabled = taxEnabled,
                taxPercent = taxPercent
            ).onSuccess {
                _statusMessage.value = "Pengaturan toko tersimpan."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Gagal menyimpan pengaturan."
            }
            _isBusy.value = false
        }
    }

    fun updateQrisImage(qrisBase64: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateStoreQrisImage(currentUserId, qrisBase64)
                .onSuccess {
                    _statusMessage.value = if (qrisBase64.isBlank()) {
                        "QRIS pembayaran toko dihapus."
                    } else {
                        "QRIS pembayaran toko tersimpan & siap digunakan saat checkout."
                    }
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Gagal menyimpan gambar QRIS."
                }
            _isBusy.value = false
        }
    }

    // --- SUBSCRIPTION VOUCHER REDEMPTION ---

    fun redeemVoucher(code: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.redeemVoucherCode(currentUserId, code)
                .onSuccess { days ->
                    emitDashboardNotification(
                        type = DashboardNotificationType.PAYMENT_SUCCESS,
                        title = "Voucher Diaktifkan",
                        message = "Masa aktif kasir bertambah +$days hari"
                    )
                    refreshServerClock()
                    onSuccess()
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Kode voucher gagal digunakan."
                }
            _isBusy.value = false
        }
    }

    // --- ADMIN SAAS MANAGEMENT ---

    fun selectTenant(userId: String) {
        _selectedTenantId.value = userId
    }

    private fun resolveTargetUserId(): String? {
        val target = selectedTenant.value?.userId
        if (target.isNullOrBlank()) {
            _statusMessage.value = "Belum ada toko klien yang dipilih."
            return null
        }
        return target
    }

    fun adminExtend(days: Long) {
        val repo = adminRepository ?: return
        val targetUid = resolveTargetUserId() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val isMain = targetUid == LocalPosRepository.LOCAL_CASHIER_ID
            val result = if (isMain && !isMainStoreCloudActive.value && localStoreRepository != null) {
                localStoreRepository.adminExtendDays(days)
            } else {
                repo.adminExtendDays(targetUid, days).also {
                    if (it.isSuccess && isMain) localStoreRepository?.adminExtendDays(days)
                }
            }
            result
                .onSuccess {
                    _statusMessage.value = "Masa aktif ditambah +$days hari."
                    refreshServerClock()
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal memperpanjang masa aktif." }
            _isBusy.value = false
        }
    }

    fun adminSetExpiry(expiryMs: Long) {
        val repo = adminRepository ?: return
        val targetUid = resolveTargetUserId() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val isMain = targetUid == LocalPosRepository.LOCAL_CASHIER_ID
            val result = if (isMain && !isMainStoreCloudActive.value && localStoreRepository != null) {
                localStoreRepository.adminSetExpiryTimestamp(expiryMs)
            } else {
                repo.adminSetExpiryTimestamp(targetUid, expiryMs).also {
                    if (it.isSuccess && isMain) localStoreRepository?.adminSetExpiryTimestamp(expiryMs)
                }
            }
            result
                .onSuccess {
                    _statusMessage.value = "Tanggal jatuh tempo diperbarui."
                    refreshServerClock()
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal mengatur tanggal." }
            _isBusy.value = false
        }
    }

    fun adminSetLocked(locked: Boolean) {
        val repo = adminRepository ?: return
        val targetUid = resolveTargetUserId() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val isMain = targetUid == LocalPosRepository.LOCAL_CASHIER_ID
            val result = if (isMain && !isMainStoreCloudActive.value && localStoreRepository != null) {
                localStoreRepository.adminToggleLock(locked)
            } else {
                repo.adminToggleLock(targetUid, locked).also {
                    if (it.isSuccess && isMain) localStoreRepository?.adminToggleLock(locked)
                }
            }
            result
                .onSuccess {
                    _statusMessage.value = when {
                        isMain && isMainStoreCloudActive.value && locked ->
                            "Kasir Utama dikunci di SELURUH perangkat (Cloud & HP ini)."
                        isMain && locked ->
                            "Kasir PIN Lokal dikunci di HP ini. Aktifkan Cloud Multi-Device untuk mengunci HP lain."
                        locked ->
                            "Akses kasir cabang dikunci paksa (Suspended)."
                        else ->
                            "Akses kasir dibuka kembali."
                    }
                    refreshServerClock()
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal mengubah status kunci." }
            _isBusy.value = false
        }
    }

    fun adminCreateVoucher(customCode: String, durationDays: Long) {
        val repo = adminRepository ?: return
        val targetUid = resolveTargetUserId() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val isMain = targetUid == LocalPosRepository.LOCAL_CASHIER_ID
            val result = if (isMain && !isMainStoreCloudActive.value && localStoreRepository != null) {
                localStoreRepository.adminGenerateVoucher(customCode, durationDays)
            } else {
                repo.adminGenerateVoucher(targetUid, customCode, durationDays)
            }
            result
                .onSuccess { code ->
                    _statusMessage.value = "Kode token '$code' (+$durationDays hari) dibuat!"
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal membuat voucher." }
            _isBusy.value = false
        }
    }

    fun adminUpdateBilling(priceMonthly: Long, priceQuarterly: Long, whatsapp: String, bankInfo: String) {
        val repo = adminRepository ?: return
        val targetUid = resolveTargetUserId() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val isMain = targetUid == LocalPosRepository.LOCAL_CASHIER_ID
            val result = if (isMain && !isMainStoreCloudActive.value && localStoreRepository != null) {
                localStoreRepository.adminUpdateBillingConfig(priceMonthly, priceQuarterly, whatsapp, bankInfo)
            } else {
                repo.adminUpdateBillingConfig(targetUid, priceMonthly, priceQuarterly, whatsapp, bankInfo).also {
                    if (it.isSuccess && isMain) {
                        localStoreRepository?.adminUpdateBillingConfig(priceMonthly, priceQuarterly, whatsapp, bankInfo)
                    }
                }
            }
            result
                .onSuccess { _statusMessage.value = "Konfigurasi harga & WA Admin diperbarui." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Gagal memperbarui konfigurasi." }
            _isBusy.value = false
        }
    }

    fun adminActivateMainStoreCloud(
        pinHash: String,
        pinLength: Int,
        pinEnabled: Boolean,
        pinUpdatedAtMs: Long
    ) {
        val repo = adminRepository ?: return
        val localRepo = localStoreRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val snap = localRepo.snapshotForAdminSync().getOrNull()
            if (snap == null) {
                _statusMessage.value = "Gagal membaca data lokal Kasir Utama."
                _isBusy.value = false
                return@launch
            }
            val menus = localRepo.getLocalMenusSnapshot()
            val txs = localRepo.getLocalTransactionsSnapshot()
            val expenses = localRepo.getLocalExpensesSnapshot()
            repo.adminEnsureMainStoreCloudSeeded(
                settings = snap.second,
                subscription = snap.third,
                localMenus = menus,
                localTransactions = txs,
                localExpenses = expenses,
                pinHash = pinHash,
                pinLength = pinLength,
                pinEnabled = pinEnabled,
                pinUpdatedAtMs = pinUpdatedAtMs
            ).onSuccess {
                _statusMessage.value = "Cloud Kasir Utama aktif! Tambahkan Gmail kasir agar semua HP tersinkron."
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Gagal mengaktifkan Cloud Kasir Utama."
            }
            _isBusy.value = false
        }
    }

    fun adminAddMainCashierEmail(email: String, onSuccess: () -> Unit = {}) {
        val repo = adminRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repo.adminAddMainCashierMember(email)
                .onSuccess {
                    onSuccess()
                    _statusMessage.value = "Gmail '$email' ditambahkan ke Kasir Utama Multi-Device."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal menambahkan Gmail kasir."
                }
            _isBusy.value = false
        }
    }

    fun adminRemoveMainCashierEmail(email: String) {
        val repo = adminRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repo.adminRemoveMainCashierMember(email)
                .onSuccess {
                    _statusMessage.value = "Akses '$email' dicabut dari Kasir Utama."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal menghapus Gmail kasir."
                }
            _isBusy.value = false
        }
    }

    fun adminDeleteTenant(targetUserId: String, storeName: String) {
        val repo = adminRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repo.adminDeleteTenantStore(targetUserId)
                .onSuccess {
                    if (_selectedTenantId.value == targetUserId) {
                        _selectedTenantId.value = null
                    }
                    _statusMessage.value = "Toko '$storeName' berhasil dihapus dari daftar klien."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal menghapus toko klien."
                }
            _isBusy.value = false
        }
    }

    fun exportDatabaseBackup(onReady: (DatabaseBackupResult) -> Unit) {
        val repo = adminRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val tenants = (tenantsState.value as? UiState.Success)?.data.orEmpty()
            val localMenus = if (!isMainStoreCloudActive.value) localStoreRepository?.getLocalMenusSnapshot().orEmpty() else emptyList()
            val localTxs = if (!isMainStoreCloudActive.value) localStoreRepository?.getLocalTransactionsSnapshot().orEmpty() else emptyList()
            repo.exportAllDatabaseBackupCsv(
                tenants = tenants,
                fallbackStoreName = settingsState.value.storeName,
                localMenus = localMenus,
                localTransactions = localTxs
            ).onSuccess { backup ->
                onReady(backup)
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Gagal mengekspor backup database."
            }
            _isBusy.value = false
        }
    }

    fun notifyBackupResult(message: String) {
        _statusMessage.value = message
    }

    fun restoreOpenBillCart(
        label: String,
        orderType: OrderType,
        tableNumber: String,
        discountMode: DiscountMode,
        discountInput: String,
        items: List<CartItem>
    ) {
        _orderType.value = orderType
        _tableNumber.value = tableNumber
        _discountMode.value = discountMode
        _discountInput.value = discountInput
        _cartItems.value = items
        _statusMessage.value = "Open Bill '$label' dimuat ke keranjang."
    }

    fun syncCashierPinToCloud(
        pinHash: String,
        pinLength: Int,
        pinEnabled: Boolean,
        updatedAtMs: Long
    ) {
        val repo = adminRepository ?: return
        if (isLocalPinMode || isAdminAccount) return
        viewModelScope.launch {
            repo.syncCashierPinConfig(
                userId = currentUserId,
                pinHash = pinHash,
                pinLength = pinLength,
                pinEnabled = pinEnabled,
                updatedAtMs = updatedAtMs
            ).onFailure { err ->
                Log.w(TAG, "Failed to sync cashier PIN config to cloud", err)
            }
        }
    }

    fun adminResetSelectedTenantPin(newPin: String) {
        val repo = adminRepository ?: return
        val targetUid = resolveTargetUserId() ?: return
        if (targetUid == LocalPosRepository.LOCAL_CASHIER_ID && !isMainStoreCloudActive.value) return
        viewModelScope.launch {
            _isBusy.value = true
            repo.adminResetStoreCashierPin(targetUid, newPin)
                .onSuccess {
                    val scopeLabel = if (targetUid == LocalPosRepository.LOCAL_CASHIER_ID) {
                        "Kasir Utama (seluruh perangkat)"
                    } else {
                        "kasir cabang"
                    }
                    val label = if (newPin == com.example.data.PinPreferencesManager.DEFAULT_PIN) {
                        "PIN $scopeLabel berhasil direset ke 1234 (tersinkron ke semua perangkat)."
                    } else {
                        "PIN $scopeLabel berhasil diperbarui (tersinkron ke semua perangkat)."
                    }
                    _statusMessage.value = label
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal mereset PIN kasir."
                }
            _isBusy.value = false
        }
    }

    private fun computePeriodBounds(
        period: ReportPeriod,
        customRange: Pair<Long, Long>?,
        nowMs: Long
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return when (period) {
            ReportPeriod.TODAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                start to cal.timeInMillis
            }
            ReportPeriod.THIS_WEEK -> {
                cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                val start = cal.timeInMillis
                start to (nowMs + 86_400_000L)
            }
            ReportPeriod.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                val start = cal.timeInMillis
                start to (nowMs + 86_400_000L)
            }
            ReportPeriod.CUSTOM -> {
                if (customRange != null) {
                    customRange.first to (customRange.second + 86_399_999L)
                } else {
                    0L to Long.MAX_VALUE
                }
            }
        }
    }
}
