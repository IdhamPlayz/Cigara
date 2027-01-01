package com.example.data

import android.content.Context
import com.example.model.CartItem
import com.example.model.CheckoutOutcome
import com.example.model.ExpenseRecord
import com.example.model.MenuCategory
import com.example.model.MenuItem
import com.example.model.OrderType
import com.example.model.PaymentMethod
import com.example.model.SplitCheckoutOutcome
import com.example.model.SplitPaymentShare
import com.example.model.StoreSettings
import com.example.model.SubscriptionPayment
import com.example.model.SubscriptionStatus
import com.example.model.TenantProfile
import com.example.model.TransactionFeed
import com.example.model.TransactionLineItem
import com.example.model.TransactionRecord
import com.example.model.VoucherToken
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class LocalPosRepository(context: Context) : PosDataSource {

    companion object {
        const val LOCAL_CASHIER_ID = "local_pin_cashier"
        private const val FILE_NAME = "cigara_local_pos_v1.json"

        @Volatile
        private var INSTANCE: LocalPosRepository? = null

        fun getInstance(context: Context): LocalPosRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: LocalPosRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val storageFile = File(context.applicationContext.filesDir, FILE_NAME)
    private val mutex = Mutex()

    private val settingsFlow = MutableStateFlow(StoreSettings(userId = LOCAL_CASHIER_ID))
    private val subscriptionFlow = MutableStateFlow<SubscriptionStatus?>(null)
    private val menusFlow = MutableStateFlow<List<MenuItem>>(emptyList())
    private val transactionsFlow = MutableStateFlow<List<TransactionRecord>>(emptyList())
    private val expensesFlow = MutableStateFlow<List<ExpenseRecord>>(emptyList())
    private val vouchersFlow = MutableStateFlow<List<VoucherToken>>(emptyList())
    private val paymentsFlow = MutableStateFlow<List<SubscriptionPayment>>(emptyList())
    private val usedVoucherCodes = mutableSetOf<String>()

    @Volatile
    private var loaded = false

    @Volatile
    private var lastLoadedModifiedMs: Long = 0L

    fun observeTenantProfile(): Flow<TenantProfile> = combine(
        settingsFlow,
        subscriptionFlow
    ) { settings, sub ->
        TenantProfile(
            id = LOCAL_CASHIER_ID,
            userId = LOCAL_CASHIER_ID,
            ownerEmail = "Kasir Utama (Mode PIN • Lokal)",
            storeName = settings.storeName.ifBlank { "CIGARA - COFFEE AND EATERY" },
            createdAt = settings.createdAt ?: sub?.createdAt,
            updatedAt = maxTimestamp(settings.updatedAt, sub?.updatedAt)
        )
    }

    fun observeVouchers(): Flow<List<VoucherToken>> =
        vouchersFlow.map { list ->
            list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    fun observeSubscriptionPayments(): Flow<List<SubscriptionPayment>> =
        paymentsFlow.map { list ->
            list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    private fun maxTimestamp(a: Timestamp?, b: Timestamp?): Timestamp? {
        return when {
            a == null -> b
            b == null -> a
            a.toDate().time >= b.toDate().time -> a
            else -> b
        }
    }

    fun hasPersistedStore(): Boolean = storageFile.exists()

    suspend fun ensureLoaded(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoadedLocked()
            }
        }
    }

    suspend fun snapshotForAdminSync(): Result<Triple<TenantProfile, StoreSettings, SubscriptionStatus>> =
        withContext(Dispatchers.IO) {
            runCatching {
                mutex.withLock {
                    ensureLoadedLocked()
                    val s = settingsFlow.value
                    val sub = subscriptionFlow.value ?: defaultLocalSubscription()
                    val profile = TenantProfile(
                        id = LOCAL_CASHIER_ID,
                        userId = LOCAL_CASHIER_ID,
                        ownerEmail = "Kasir Utama (Mode PIN • Lokal)",
                        storeName = s.storeName.ifBlank { "CIGARA - COFFEE AND EATERY" },
                        createdAt = s.createdAt ?: sub.createdAt,
                        updatedAt = maxTimestamp(s.updatedAt, sub.updatedAt)
                    )
                    Triple(profile, s, sub)
                }
            }
        }

    suspend fun getLocalMenusSnapshot(): List<MenuItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            menusFlow.value
        }
    }

    suspend fun getLocalTransactionsSnapshot(): List<TransactionRecord> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            transactionsFlow.value
        }
    }

    suspend fun getLocalExpensesSnapshot(): List<ExpenseRecord> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            expensesFlow.value
        }
    }

    suspend fun adminExtendDays(days: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoadedLocked()
                val nowMs = System.currentTimeMillis()
                val nowTs = Timestamp(Date(nowMs))
                val currentSub = subscriptionFlow.value ?: defaultLocalSubscription(nowMs)
                val currentExpMs = currentSub.expiredAt?.toDate()?.time ?: nowMs
                val baseMs = maxOf(nowMs, currentExpMs)
                val newExpiry = Timestamp(Date(baseMs + days * 86_400_000L))
                subscriptionFlow.value = currentSub.copy(
                    planName = "Admin (+$days Hari)",
                    locked = false,
                    expiredAt = newExpiry,
                    lastServerSyncAt = nowTs,
                    updatedAt = nowTs
                )
                val payment = SubscriptionPayment(
                    id = "pay_${UUID.randomUUID().toString().take(10)}",
                    userId = LOCAL_CASHIER_ID,
                    packageLabel = "Perpanjangan Admin (+$days Hari)",
                    method = "Admin Idham Store",
                    amount = 0L,
                    durationDays = days,
                    status = "PAID",
                    referenceCode = "ADM-${nowMs.toString().takeLast(6)}",
                    createdAt = nowTs,
                    updatedAt = nowTs
                )
                paymentsFlow.value = listOf(payment) + paymentsFlow.value
                persistLocked()
            }
        }
    }

    suspend fun adminSetExpiryTimestamp(expiryMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoadedLocked()
                val nowTs = Timestamp.now()
                val currentSub = subscriptionFlow.value ?: defaultLocalSubscription(nowTs.toDate().time)
                subscriptionFlow.value = currentSub.copy(
                    planName = "Atur Tanggal Manual",
                    locked = false,
                    expiredAt = Timestamp(Date(expiryMs)),
                    lastServerSyncAt = nowTs,
                    updatedAt = nowTs
                )
                persistLocked()
            }
        }
    }

    suspend fun adminToggleLock(locked: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoadedLocked()
                val nowTs = Timestamp.now()
                val currentSub = subscriptionFlow.value ?: defaultLocalSubscription(nowTs.toDate().time)
                subscriptionFlow.value = currentSub.copy(
                    locked = locked,
                    lastServerSyncAt = nowTs,
                    updatedAt = nowTs
                )
                persistLocked()
            }
        }
    }

    suspend fun adminGenerateVoucher(customCode: String, durationDays: Long): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeDays = durationDays.coerceIn(1L, 3650L)
                val code = customCode.trim().uppercase(Locale.US).ifBlank {
                    CigaraVoucherCodec.generateToken(safeDays)
                }
                require(code.length in 4..40 && code.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                    "Kode hanya boleh huruf, angka, dan tanda hubung (-)."
                }
                mutex.withLock {
                    ensureLoadedLocked()
                    val nowTs = Timestamp.now()
                    val voucher = VoucherToken(
                        id = code,
                        userId = LOCAL_CASHIER_ID,
                        code = code,
                        durationDays = safeDays,
                        used = false,
                        usedAtMs = 0L,
                        createdAt = nowTs,
                        updatedAt = nowTs
                    )
                    vouchersFlow.value = listOf(voucher) + vouchersFlow.value.filterNot { it.code == code }
                    persistLocked()
                    code
                }
            }
        }

    suspend fun adminUpdateBillingConfig(
        priceMonthly: Long,
        priceQuarterly: Long,
        adminWhatsapp: String,
        adminBankInfo: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedWa = adminWhatsapp.filter { it.isDigit() }.let { digits ->
                when {
                    digits.isBlank() -> "6281282845709"
                    digits.startsWith("0") -> "62" + digits.drop(1)
                    else -> digits
                }
            }.take(30)
            mutex.withLock {
                ensureLoadedLocked()
                val nowTs = Timestamp.now()
                val currentSub = subscriptionFlow.value ?: defaultLocalSubscription(nowTs.toDate().time)
                subscriptionFlow.value = currentSub.copy(
                    priceMonthly = priceMonthly.coerceAtLeast(0L),
                    priceQuarterly = priceQuarterly.coerceAtLeast(0L),
                    adminWhatsapp = normalizedWa,
                    adminBankInfo = adminBankInfo.trim().ifBlank { "SeaBank : 901829066443" }.take(200),
                    updatedAt = nowTs
                )
                persistLocked()
            }
        }
    }

    override fun observeSubscription(userId: String): Flow<SubscriptionStatus?> = subscriptionFlow

    override fun observeSettings(userId: String): Flow<StoreSettings?> = settingsFlow

    override fun observeMenus(userId: String): Flow<List<MenuItem>> =
        menusFlow.map { list -> list.sortedBy { it.name.lowercase(Locale.ROOT) } }

    override fun observeTransactionsWithMetadata(userId: String): Flow<TransactionFeed> =
        transactionsFlow.map { list ->
            TransactionFeed(
                transactions = list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L },
                pendingWriteIds = emptySet(),
                isFromCache = false
            )
        }

    override fun observeExpenses(userId: String): Flow<List<ExpenseRecord>> =
        expensesFlow.map { list ->
            list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    override suspend fun waitForPendingWrites(): Result<Unit> = Result.success(Unit)

    override suspend fun syncServerTimeAndInitializeStore(
        userId: String,
        isOnline: Boolean
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoadedLocked(forceReloadIfDiskChanged = true)
            }
            System.currentTimeMillis()
        }
    }

    override suspend fun probeServerTime(userId: String, isOnline: Boolean): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                mutex.withLock {
                    ensureLoadedLocked(forceReloadIfDiskChanged = true)
                }
                System.currentTimeMillis()
            }
        }

    override suspend fun checkoutOrder(
        userId: String,
        cartItems: List<CartItem>,
        orderType: OrderType,
        tableNumber: String,
        paymentMethod: PaymentMethod,
        cashierName: String,
        subtotal: Long,
        discountAmount: Long,
        discountLabel: String,
        taxAmount: Long,
        totalAmount: Long,
        cashReceived: Long,
        changeAmount: Long,
        isOnline: Boolean,
        onQueuedSyncFailure: ((Throwable) -> Unit)?
    ): Result<CheckoutOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            require(cartItems.isNotEmpty()) { "Keranjang masih kosong." }
            require(cartItems.size <= 50) { "Maksimal 50 jenis item per struk." }

            mutex.withLock {
                ensureLoadedLocked()
                val nowMs = System.currentTimeMillis()
                val currentSub = subscriptionFlow.value
                val expMs = currentSub?.expiredAt?.toDate()?.time ?: 0L
                if (currentSub == null || currentSub.locked || nowMs >= expMs) {
                    throw IllegalStateException("Langganan telah berakhir atau terkunci. Perpanjang di Pengaturan untuk melanjutkan transaksi.")
                }
                val nowTs = Timestamp(Date(nowMs))
                val currentMenus = menusFlow.value.toMutableList()

                for (cartItem in cartItems) {
                    val idx = currentMenus.indexOfFirst { it.id == cartItem.menu.id }
                    if (idx < 0) {
                        throw IllegalStateException("Menu '${cartItem.menu.name}' tidak ditemukan.")
                    }
                    val menu = currentMenus[idx]
                    if (menu.stock < cartItem.quantity) {
                        throw IllegalStateException("Stok '${menu.name}' tidak mencukupi (sisa ${menu.stock}).")
                    }
                    currentMenus[idx] = menu.copy(
                        stock = menu.stock - cartItem.quantity.toLong(),
                        updatedAt = nowTs
                    )
                }

                val receiptNum = "CGR-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(nowMs))
                val cleanCashier = cashierName.ifBlank { "Kasir Utama" }.take(60)
                val cleanTable = if (orderType == OrderType.DINE_IN) tableNumber.take(30) else ""
                val totalCost = cartItems.sumOf { it.menu.costPrice * it.quantity.toLong() }

                val txRecord = TransactionRecord(
                    id = "tx_${UUID.randomUUID().toString().take(12)}",
                    userId = LOCAL_CASHIER_ID,
                    receiptNumber = receiptNum,
                    cashierName = cleanCashier,
                    orderType = orderType.label,
                    tableNumber = cleanTable,
                    paymentMethod = paymentMethod.label,
                    items = cartItems.map { item ->
                        TransactionLineItem(
                            menuId = item.menu.id,
                            name = item.menu.name,
                            quantity = item.quantity.toLong(),
                            unitPrice = item.menu.sellingPrice,
                            unitCost = item.menu.costPrice,
                            note = item.note.take(100)
                        )
                    },
                    subtotal = subtotal,
                    discountAmount = discountAmount,
                    discountLabel = discountLabel.take(40),
                    taxAmount = taxAmount,
                    totalAmount = totalAmount,
                    totalCost = totalCost,
                    cashReceived = cashReceived,
                    changeAmount = changeAmount,
                    createdAt = nowTs
                )

                menusFlow.value = currentMenus
                transactionsFlow.value = listOf(txRecord) + transactionsFlow.value
                persistLocked()
                CheckoutOutcome(record = txRecord, queuedOffline = false)
            }
        }
    }

    override suspend fun checkoutSplitShares(
        userId: String,
        cartItems: List<CartItem>,
        orderType: OrderType,
        tableNumber: String,
        cashierName: String,
        discountLabel: String,
        shares: List<SplitPaymentShare>,
        isOnline: Boolean,
        onQueuedSyncFailure: ((Throwable) -> Unit)?
    ): Result<SplitCheckoutOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            require(cartItems.isNotEmpty()) { "Keranjang masih kosong." }
            require(cartItems.size <= 50) { "Maksimal 50 jenis item per struk." }
            require(shares.size in 2..10) { "Jumlah split bill harus antara 2 sampai 10 bagian." }

            mutex.withLock {
                ensureLoadedLocked()
                val nowMs = System.currentTimeMillis()
                val currentSub = subscriptionFlow.value
                val expMs = currentSub?.expiredAt?.toDate()?.time ?: 0L
                if (currentSub == null || currentSub.locked || nowMs >= expMs) {
                    throw IllegalStateException("Langganan telah berakhir atau terkunci. Perpanjang di Pengaturan untuk melanjutkan transaksi.")
                }
                val nowTs = Timestamp(Date(nowMs))
                val currentMenus = menusFlow.value.toMutableList()

                for (cartItem in cartItems) {
                    val idx = currentMenus.indexOfFirst { it.id == cartItem.menu.id }
                    if (idx < 0) {
                        throw IllegalStateException("Menu '${cartItem.menu.name}' tidak ditemukan.")
                    }
                    val menu = currentMenus[idx]
                    if (menu.stock < cartItem.quantity) {
                        throw IllegalStateException("Stok '${menu.name}' tidak mencukupi (sisa ${menu.stock}).")
                    }
                    currentMenus[idx] = menu.copy(
                        stock = menu.stock - cartItem.quantity.toLong(),
                        updatedAt = nowTs
                    )
                }

                val baseReceipt = "CGR-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(nowMs))
                val cleanCashier = cashierName.ifBlank { "Kasir Utama" }.take(60)
                val itemsSummary = cartItems.joinToString(", ") { "${it.menu.name} x${it.quantity}" }.take(80)
                val splitTag = if (discountLabel.isNotBlank()) "${discountLabel.take(28)} • Split" else "Split Bagi Rata"

                val createdRecords = shares.map { share ->
                    val splitTable = if (orderType == OrderType.DINE_IN && tableNumber.isNotBlank()) {
                        "${tableNumber.take(18)} (${share.shareIndex}/${share.totalShares})".take(30)
                    } else {
                        "Split ${share.shareIndex}/${share.totalShares}"
                    }
                    TransactionRecord(
                        id = "tx_${UUID.randomUUID().toString().take(12)}",
                        userId = LOCAL_CASHIER_ID,
                        receiptNumber = "$baseReceipt-S${share.shareIndex}/${share.totalShares}".take(60),
                        cashierName = cleanCashier,
                        orderType = orderType.label,
                        tableNumber = splitTable,
                        paymentMethod = share.paymentMethod.label,
                        items = listOf(
                            TransactionLineItem(
                                menuId = "split_${share.shareIndex}_of_${share.totalShares}",
                                name = "Split ${share.shareIndex}/${share.totalShares}: $itemsSummary".take(120),
                                quantity = 1L,
                                unitPrice = share.subtotal,
                                unitCost = share.totalCost,
                                note = "Bagi rata ${share.shareIndex} dari ${share.totalShares} orang"
                            )
                        ),
                        subtotal = share.subtotal,
                        discountAmount = share.discountAmount,
                        discountLabel = splitTag.take(40),
                        taxAmount = share.taxAmount,
                        totalAmount = share.totalAmount,
                        totalCost = share.totalCost,
                        cashReceived = share.cashReceived,
                        changeAmount = share.changeAmount,
                        createdAt = nowTs
                    )
                }

                menusFlow.value = currentMenus
                transactionsFlow.value = createdRecords + transactionsFlow.value
                persistLocked()
                SplitCheckoutOutcome(records = createdRecords, queuedOffline = false)
            }
        }
    }

    override suspend fun upsertMenuItem(
        userId: String,
        existingId: String?,
        name: String,
        category: String,
        costPrice: Long,
        sellingPrice: Long,
        stock: Long,
        imageUri: String,
        available: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Nama menu tidak boleh kosong." }
            require(costPrice >= 0L && sellingPrice >= 0L && stock >= 0L) { "Harga dan stok tidak boleh negatif." }

            mutex.withLock {
                ensureLoadedLocked()
                val nowTs = Timestamp.now()
                val current = menusFlow.value.toMutableList()
                if (existingId.isNullOrBlank()) {
                    current.add(
                        MenuItem(
                            id = "menu_${UUID.randomUUID().toString().take(10)}",
                            userId = LOCAL_CASHIER_ID,
                            name = cleanName,
                            category = category,
                            costPrice = costPrice,
                            sellingPrice = sellingPrice,
                            stock = stock,
                            imageUri = imageUri.take(1000),
                            available = available,
                            createdAt = nowTs,
                            updatedAt = nowTs
                        )
                    )
                } else {
                    val idx = current.indexOfFirst { it.id == existingId }
                    if (idx >= 0) {
                        current[idx] = current[idx].copy(
                            name = cleanName,
                            category = category,
                            costPrice = costPrice,
                            sellingPrice = sellingPrice,
                            stock = stock,
                            imageUri = imageUri.take(1000),
                            available = available,
                            updatedAt = nowTs
                        )
                    }
                }
                menusFlow.value = current
                persistLocked()
            }
        }
    }

    override suspend fun deleteMenuItem(userId: String, menuId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                mutex.withLock {
                    ensureLoadedLocked()
                    menusFlow.value = menusFlow.value.filterNot { it.id == menuId }
                    persistLocked()
                }
            }
        }

    override suspend fun deleteTransaction(userId: String, transactionId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                mutex.withLock {
                    ensureLoadedLocked()
                    transactionsFlow.value = transactionsFlow.value.filterNot { it.id == transactionId }
                    persistLocked()
                }
            }
        }

    override suspend fun deleteTransactionsBulk(userId: String, transactionIds: List<String>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val idSet = transactionIds.toSet()
                if (idSet.isEmpty()) return@runCatching 0
                mutex.withLock {
                    ensureLoadedLocked()
                    val before = transactionsFlow.value.size
                    transactionsFlow.value = transactionsFlow.value.filterNot { it.id in idSet }
                    val removed = before - transactionsFlow.value.size
                    persistLocked()
                    removed
                }
            }
        }

    override suspend fun addExpense(
        userId: String,
        title: String,
        category: String,
        amount: Long,
        notes: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Judul pengeluaran wajib diisi." }
            require(amount >= 0L) { "Nominal pengeluaran tidak valid." }

            mutex.withLock {
                ensureLoadedLocked()
                val nowTs = Timestamp.now()
                val expense = ExpenseRecord(
                    id = "exp_${UUID.randomUUID().toString().take(10)}",
                    userId = LOCAL_CASHIER_ID,
                    title = cleanTitle,
                    category = category.ifBlank { "Operasional" }.take(50),
                    amount = amount,
                    notes = notes.trim().take(300),
                    createdAt = nowTs,
                    updatedAt = nowTs
                )
                expensesFlow.value = listOf(expense) + expensesFlow.value
                persistLocked()
            }
        }
    }

    override suspend fun deleteExpense(userId: String, expenseId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                mutex.withLock {
                    ensureLoadedLocked()
                    expensesFlow.value = expensesFlow.value.filterNot { it.id == expenseId }
                    persistLocked()
                }
            }
        }

    override suspend fun updateStoreSettings(
        userId: String,
        storeName: String,
        storeAddress: String,
        storePhone: String,
        cashierName: String,
        receiptFooter: String,
        taxEnabled: Boolean,
        taxPercent: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanStoreName = storeName.trim().take(100)
            require(cleanStoreName.isNotEmpty()) { "Nama toko wajib diisi." }

            mutex.withLock {
                ensureLoadedLocked()
                val nowTs = Timestamp.now()
                settingsFlow.value = settingsFlow.value.copy(
                    userId = LOCAL_CASHIER_ID,
                    storeName = cleanStoreName,
                    storeAddress = storeAddress.trim().take(200),
                    storePhone = storePhone.trim().take(40),
                    cashierName = cashierName.trim().ifEmpty { "Kasir Utama" }.take(60),
                    receiptFooter = receiptFooter.trim().take(250),
                    taxEnabled = taxEnabled,
                    taxPercent = taxPercent.coerceIn(0L, 50L),
                    updatedAt = nowTs
                )
                persistLocked()
            }
        }
    }

    override suspend fun updateStoreQrisImage(
        userId: String,
        qrisBase64: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = qrisBase64.trim()
            require(clean.length <= 250_000) { "Ukuran gambar QRIS melebihi batas penyimpanan." }
            mutex.withLock {
                ensureLoadedLocked()
                settingsFlow.value = settingsFlow.value.copy(
                    userId = LOCAL_CASHIER_ID,
                    qrisImageBase64 = clean,
                    updatedAt = Timestamp.now()
                )
                persistLocked()
            }
        }
    }

    override suspend fun redeemVoucherCode(userId: String, rawCode: String): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val code = rawCode.trim().uppercase(Locale.US)
                require(code.length in 4..40 && code.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                    "Format kode voucher tidak valid."
                }
                mutex.withLock {
                    ensureLoadedLocked()
                    val matchedLocalVoucher = vouchersFlow.value.firstOrNull { it.code == code }
                    if (code in usedVoucherCodes || matchedLocalVoucher?.used == true) {
                        throw IllegalStateException("Kode aktivasi '$code' sudah pernah digunakan.")
                    }
                    val days = matchedLocalVoucher?.durationDays
                        ?: CigaraVoucherCodec.verifyTokenDays(code)
                        ?: throw IllegalStateException("Kode aktivasi '$code' tidak valid. Pastikan kode dibuat dari panel Admin.")

                    val nowMs = System.currentTimeMillis()
                    val currentSub = subscriptionFlow.value ?: defaultLocalSubscription(nowMs)
                    val currentExpMs = currentSub.expiredAt?.toDate()?.time ?: nowMs
                    val baseMs = maxOf(nowMs, currentExpMs)
                    val newExpiry = Timestamp(Date(baseMs + days * 86_400_000L))
                    val nowTs = Timestamp(Date(nowMs))

                    usedVoucherCodes.add(code)
                    if (matchedLocalVoucher != null) {
                        vouchersFlow.value = vouchersFlow.value.map { v ->
                            if (v.code == code) v.copy(used = true, usedAtMs = nowMs, updatedAt = nowTs) else v
                        }
                    }
                    subscriptionFlow.value = currentSub.copy(
                        planName = "Aktivasi Paket (+$days Hari)",
                        locked = false,
                        expiredAt = newExpiry,
                        lastServerSyncAt = nowTs,
                        updatedAt = nowTs
                    )
                    persistLocked()
                    days
                }
            }
        }

    private fun defaultLocalSubscription(nowMs: Long = System.currentTimeMillis()): SubscriptionStatus {
        val nowTs = Timestamp(Date(nowMs))
        return SubscriptionStatus(
            id = "current",
            userId = LOCAL_CASHIER_ID,
            planName = "Trial 7 Hari",
            locked = false,
            expiredAt = Timestamp(Date(nowMs + 7L * 86_400_000L)),
            lastServerSyncAt = nowTs,
            priceMonthly = 150_000L,
            priceQuarterly = 400_000L,
            adminWhatsapp = "6281282845709",
            adminBankInfo = "SeaBank : 901829066443",
            createdAt = nowTs,
            updatedAt = nowTs
        )
    }

    private fun ensureLoadedLocked(forceReloadIfDiskChanged: Boolean = false) {
        val currentModMs = if (storageFile.exists()) storageFile.lastModified() else 0L
        if (loaded && (!forceReloadIfDiskChanged || currentModMs <= lastLoadedModifiedMs)) return
        if (storageFile.exists()) {
            val parsed = runCatching { readFromDisk() }.getOrDefault(false)
            if (parsed) {
                loaded = true
                lastLoadedModifiedMs = storageFile.lastModified()
                return
            }
        }
        if (!loaded) {
            seedDefaultsLocked()
            persistLocked()
            loaded = true
            lastLoadedModifiedMs = storageFile.lastModified()
        }
    }

    private fun seedDefaultsLocked() {
        val nowMs = System.currentTimeMillis()
        val nowTs = Timestamp(Date(nowMs))
        subscriptionFlow.value = defaultLocalSubscription(nowMs)
        settingsFlow.value = StoreSettings(
            id = "store",
            userId = LOCAL_CASHIER_ID,
            storeName = "CIGARA - COFFEE AND EATERY",
            storeAddress = "Jl. Pantai Tropis No. 18, Bali - Indonesia",
            storePhone = "0812-3456-7890",
            cashierName = "Kasir Utama",
            receiptFooter = "Terima kasih telah berkunjung ke Cigara Coffee & Eatery!",
            taxEnabled = true,
            taxPercent = 10L,
            createdAt = nowTs,
            updatedAt = nowTs
        )

        val seedMenus = listOf(
            Triple("menu_kopi_1", "Cigara Signature Latte", MenuCategory.KOPI.label) to Triple(11_000L, 28_000L, 42L),
            Triple("menu_kopi_2", "Es Kopi Susu Aren Coastal", MenuCategory.KOPI.label) to Triple(9_500L, 25_000L, 55L),
            Triple("menu_kopi_3", "Tropical Iced Americano", MenuCategory.KOPI.label) to Triple(7_500L, 22_000L, 48L),
            Triple("menu_nonkopi_1", "Ceremonial Matcha Latte", MenuCategory.NON_KOPI.label) to Triple(13_000L, 30_000L, 26L),
            Triple("menu_nonkopi_2", "Lychee Sunset Breeze Tea", MenuCategory.NON_KOPI.label) to Triple(8_500L, 24_000L, 34L),
            Triple("menu_makan_1", "Nasi Goreng Cigara Spesial", MenuCategory.MAKANAN_BERAT.label) to Triple(18_000L, 42_000L, 20L),
            Triple("menu_makan_2", "Chicken Sambal Matah Bowl", MenuCategory.MAKANAN_BERAT.label) to Triple(19_500L, 45_000L, 18L),
            Triple("menu_camilan_1", "Truffle Parmesan Fries", MenuCategory.CAMILAN.label) to Triple(12_000L, 29_000L, 30L),
            Triple("menu_camilan_2", "French Butter Croissant", MenuCategory.CAMILAN.label) to Triple(11_500L, 26_000L, 16L)
        ).map { (meta, pricing) ->
            MenuItem(
                id = meta.first,
                userId = LOCAL_CASHIER_ID,
                name = meta.second,
                category = meta.third,
                costPrice = pricing.first,
                sellingPrice = pricing.second,
                stock = pricing.third,
                imageUri = "",
                available = true,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }
        menusFlow.value = seedMenus

        expensesFlow.value = listOf(
            ExpenseRecord(
                id = "exp_seed_1",
                userId = LOCAL_CASHIER_ID,
                title = "Es Batu Kristal 20kg",
                category = "Bahan Baku",
                amount = 35_000L,
                notes = "Stok bar harian",
                createdAt = nowTs,
                updatedAt = nowTs
            ),
            ExpenseRecord(
                id = "exp_seed_2",
                userId = LOCAL_CASHIER_ID,
                title = "Gas Elpiji Dapur 12kg",
                category = "Operasional",
                amount = 215_000L,
                notes = "Pengisian dapur eatery",
                createdAt = nowTs,
                updatedAt = nowTs
            )
        )

        transactionsFlow.value = listOf(
            TransactionRecord(
                id = "tx_seed_1",
                userId = LOCAL_CASHIER_ID,
                receiptNumber = "CGR-DEMO-001",
                cashierName = "Kasir Utama",
                orderType = OrderType.DINE_IN.label,
                tableNumber = "Meja 02",
                paymentMethod = PaymentMethod.QRIS.label,
                items = listOf(
                    TransactionLineItem("menu_kopi_1", "Cigara Signature Latte", 2L, 28_000L, 11_000L, "less sugar"),
                    TransactionLineItem("menu_camilan_2", "French Butter Croissant", 1L, 26_000L, 11_500L, "warm up")
                ),
                subtotal = 82_000L,
                discountAmount = 0L,
                discountLabel = "",
                taxAmount = 8_200L,
                totalAmount = 90_200L,
                totalCost = 33_500L,
                cashReceived = 90_200L,
                changeAmount = 0L,
                createdAt = nowTs
            ),
            TransactionRecord(
                id = "tx_seed_2",
                userId = LOCAL_CASHIER_ID,
                receiptNumber = "CGR-DEMO-002",
                cashierName = "Kasir Utama",
                orderType = OrderType.TAKEAWAY.label,
                tableNumber = "",
                paymentMethod = PaymentMethod.TUNAI.label,
                items = listOf(
                    TransactionLineItem("menu_makan_1", "Nasi Goreng Cigara Spesial", 2L, 42_000L, 18_000L, "pedas sedang"),
                    TransactionLineItem("menu_kopi_2", "Es Kopi Susu Aren Coastal", 2L, 25_000L, 9_500L, "extra ice")
                ),
                subtotal = 134_000L,
                discountAmount = 10_000L,
                discountLabel = "Promo Opening",
                taxAmount = 12_400L,
                totalAmount = 136_400L,
                totalCost = 55_000L,
                cashReceived = 150_000L,
                changeAmount = 13_600L,
                createdAt = nowTs
            )
        )
    }

    private fun persistLocked() {
        val root = JSONObject().apply {
            val sub = subscriptionFlow.value ?: defaultLocalSubscription()
            put("subscription", JSONObject().apply {
                put("planName", sub.planName)
                put("locked", sub.locked)
                put("expiredAtMs", sub.expiredAt?.toDate()?.time ?: (System.currentTimeMillis() + 7L * 86_400_000L))
                put("lastServerSyncAtMs", sub.lastServerSyncAt?.toDate()?.time ?: System.currentTimeMillis())
                put("priceMonthly", sub.priceMonthly)
                put("priceQuarterly", sub.priceQuarterly)
                put("adminWhatsapp", sub.adminWhatsapp)
                put("adminBankInfo", sub.adminBankInfo)
                put("createdAtMs", sub.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                put("updatedAtMs", sub.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
            })
            put("usedVoucherCodes", JSONArray().apply {
                usedVoucherCodes.forEach { put(it) }
            })
            put("vouchers", JSONArray().apply {
                vouchersFlow.value.forEach { v ->
                    put(JSONObject().apply {
                        put("code", v.code)
                        put("durationDays", v.durationDays)
                        put("used", v.used)
                        put("usedAtMs", v.usedAtMs)
                        put("createdAtMs", v.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                        put("updatedAtMs", v.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                    })
                }
            })
            put("subscriptionPayments", JSONArray().apply {
                paymentsFlow.value.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("packageLabel", p.packageLabel)
                        put("method", p.method)
                        put("amount", p.amount)
                        put("durationDays", p.durationDays)
                        put("status", p.status)
                        put("referenceCode", p.referenceCode)
                        put("createdAtMs", p.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                        put("updatedAtMs", p.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                    })
                }
            })
            val s = settingsFlow.value
            put("settings", JSONObject().apply {
                put("storeName", s.storeName)
                put("storeAddress", s.storeAddress)
                put("storePhone", s.storePhone)
                put("cashierName", s.cashierName)
                put("receiptFooter", s.receiptFooter)
                put("taxEnabled", s.taxEnabled)
                put("taxPercent", s.taxPercent)
                put("qrisImageBase64", s.qrisImageBase64)
                put("createdAtMs", s.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                put("updatedAtMs", s.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
            })
            put("menus", JSONArray().apply {
                menusFlow.value.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("name", m.name)
                        put("category", m.category)
                        put("costPrice", m.costPrice)
                        put("sellingPrice", m.sellingPrice)
                        put("stock", m.stock)
                        put("imageUri", m.imageUri)
                        put("available", m.available)
                        put("createdAtMs", m.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                        put("updatedAtMs", m.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                    })
                }
            })
            put("expenses", JSONArray().apply {
                expensesFlow.value.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("title", e.title)
                        put("category", e.category)
                        put("amount", e.amount)
                        put("notes", e.notes)
                        put("createdAtMs", e.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                        put("updatedAtMs", e.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                    })
                }
            })
            put("transactions", JSONArray().apply {
                transactionsFlow.value.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("receiptNumber", t.receiptNumber)
                        put("cashierName", t.cashierName)
                        put("orderType", t.orderType)
                        put("tableNumber", t.tableNumber)
                        put("paymentMethod", t.paymentMethod)
                        put("subtotal", t.subtotal)
                        put("discountAmount", t.discountAmount)
                        put("discountLabel", t.discountLabel)
                        put("taxAmount", t.taxAmount)
                        put("totalAmount", t.totalAmount)
                        put("totalCost", t.totalCost)
                        put("cashReceived", t.cashReceived)
                        put("changeAmount", t.changeAmount)
                        put("createdAtMs", t.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                        put("items", JSONArray().apply {
                            t.items.forEach { line ->
                                put(JSONObject().apply {
                                    put("menuId", line.menuId)
                                    put("name", line.name)
                                    put("quantity", line.quantity)
                                    put("unitPrice", line.unitPrice)
                                    put("unitCost", line.unitCost)
                                    put("note", line.note)
                                })
                            }
                        })
                    })
                }
            })
        }

        storageFile.parentFile?.mkdirs()
        val tempFile = File(storageFile.parentFile, "$FILE_NAME.tmp")
        tempFile.writeText(root.toString(), Charsets.UTF_8)
        if (!tempFile.renameTo(storageFile)) {
            storageFile.writeText(root.toString(), Charsets.UTF_8)
            tempFile.delete()
        }
        lastLoadedModifiedMs = storageFile.lastModified()
    }

    private fun readFromDisk(): Boolean {
        val raw = storageFile.readText(Charsets.UTF_8)
        if (raw.isBlank()) return false
        val root = JSONObject(raw)

        val subObj = root.optJSONObject("subscription")
        subscriptionFlow.value = if (subObj != null) {
            SubscriptionStatus(
                id = "current",
                userId = LOCAL_CASHIER_ID,
                planName = subObj.optString("planName", "Trial 7 Hari"),
                locked = subObj.optBoolean("locked", false),
                expiredAt = Timestamp(Date(subObj.optLong("expiredAtMs", System.currentTimeMillis() + 7L * 86_400_000L))),
                lastServerSyncAt = Timestamp(Date(subObj.optLong("lastServerSyncAtMs", System.currentTimeMillis()))),
                priceMonthly = subObj.optLong("priceMonthly", 150_000L),
                priceQuarterly = subObj.optLong("priceQuarterly", 400_000L),
                adminWhatsapp = subObj.optString("adminWhatsapp", "6281282845709")
                    .let { saved ->
                        if (saved.isBlank() || saved == "6281234567890") "6281282845709" else saved
                    },
                adminBankInfo = subObj.optString("adminBankInfo", "SeaBank : 901829066443")
                    .let { saved ->
                        if (saved.isBlank() || saved.startsWith("BCA 8830-1122-9900")) {
                            "SeaBank : 901829066443"
                        } else {
                            saved
                        }
                    },
                createdAt = Timestamp(Date(subObj.optLong("createdAtMs", System.currentTimeMillis()))),
                updatedAt = Timestamp(Date(subObj.optLong("updatedAtMs", System.currentTimeMillis())))
            )
        } else {
            defaultLocalSubscription()
        }

        usedVoucherCodes.clear()
        val usedArr = root.optJSONArray("usedVoucherCodes")
        if (usedArr != null) {
            for (i in 0 until usedArr.length()) {
                val code = usedArr.optString(i)
                if (code.isNotBlank()) usedVoucherCodes.add(code)
            }
        }

        val vouchersArr = root.optJSONArray("vouchers") ?: JSONArray()
        vouchersFlow.value = (0 until vouchersArr.length()).map { i ->
            val o = vouchersArr.getJSONObject(i)
            val code = o.optString("code")
            VoucherToken(
                id = code,
                userId = LOCAL_CASHIER_ID,
                code = code,
                durationDays = o.optLong("durationDays", 30L),
                used = o.optBoolean("used", false),
                usedAtMs = o.optLong("usedAtMs", 0L),
                createdAt = Timestamp(Date(o.optLong("createdAtMs", System.currentTimeMillis()))),
                updatedAt = Timestamp(Date(o.optLong("updatedAtMs", System.currentTimeMillis())))
            )
        }

        val paymentsArr = root.optJSONArray("subscriptionPayments") ?: JSONArray()
        paymentsFlow.value = (0 until paymentsArr.length()).map { i ->
            val o = paymentsArr.getJSONObject(i)
            SubscriptionPayment(
                id = o.optString("id"),
                userId = LOCAL_CASHIER_ID,
                packageLabel = o.optString("packageLabel"),
                method = o.optString("method"),
                amount = o.optLong("amount", 0L),
                durationDays = o.optLong("durationDays", 30L),
                status = o.optString("status", "PAID"),
                referenceCode = o.optString("referenceCode"),
                createdAt = Timestamp(Date(o.optLong("createdAtMs", System.currentTimeMillis()))),
                updatedAt = Timestamp(Date(o.optLong("updatedAtMs", System.currentTimeMillis())))
            )
        }

        val sObj = root.optJSONObject("settings")
        if (sObj != null) {
            settingsFlow.value = StoreSettings(
                id = "store",
                userId = LOCAL_CASHIER_ID,
                storeName = sObj.optString("storeName", "CIGARA - COFFEE AND EATERY"),
                storeAddress = sObj.optString("storeAddress", ""),
                storePhone = sObj.optString("storePhone", ""),
                cashierName = sObj.optString("cashierName", "Kasir Utama"),
                receiptFooter = sObj.optString("receiptFooter", ""),
                taxEnabled = sObj.optBoolean("taxEnabled", true),
                taxPercent = sObj.optLong("taxPercent", 10L),
                qrisImageBase64 = sObj.optString("qrisImageBase64", ""),
                createdAt = Timestamp(Date(sObj.optLong("createdAtMs", System.currentTimeMillis()))),
                updatedAt = Timestamp(Date(sObj.optLong("updatedAtMs", System.currentTimeMillis())))
            )
        }

        val menusArr = root.optJSONArray("menus") ?: JSONArray()
        menusFlow.value = (0 until menusArr.length()).map { i ->
            val o = menusArr.getJSONObject(i)
            MenuItem(
                id = o.optString("id"),
                userId = LOCAL_CASHIER_ID,
                name = o.optString("name"),
                category = o.optString("category", MenuCategory.KOPI.label),
                costPrice = o.optLong("costPrice", 0L),
                sellingPrice = o.optLong("sellingPrice", 0L),
                stock = o.optLong("stock", 0L),
                imageUri = o.optString("imageUri", ""),
                available = o.optBoolean("available", true),
                createdAt = Timestamp(Date(o.optLong("createdAtMs", System.currentTimeMillis()))),
                updatedAt = Timestamp(Date(o.optLong("updatedAtMs", System.currentTimeMillis())))
            )
        }

        val expArr = root.optJSONArray("expenses") ?: JSONArray()
        expensesFlow.value = (0 until expArr.length()).map { i ->
            val o = expArr.getJSONObject(i)
            ExpenseRecord(
                id = o.optString("id"),
                userId = LOCAL_CASHIER_ID,
                title = o.optString("title"),
                category = o.optString("category", "Operasional"),
                amount = o.optLong("amount", 0L),
                notes = o.optString("notes", ""),
                createdAt = Timestamp(Date(o.optLong("createdAtMs", System.currentTimeMillis()))),
                updatedAt = Timestamp(Date(o.optLong("updatedAtMs", System.currentTimeMillis())))
            )
        }

        val txArr = root.optJSONArray("transactions") ?: JSONArray()
        transactionsFlow.value = (0 until txArr.length()).map { i ->
            val o = txArr.getJSONObject(i)
            val linesArr = o.optJSONArray("items") ?: JSONArray()
            val lines = (0 until linesArr.length()).map { j ->
                val l = linesArr.getJSONObject(j)
                TransactionLineItem(
                    menuId = l.optString("menuId"),
                    name = l.optString("name"),
                    quantity = l.optLong("quantity", 1L),
                    unitPrice = l.optLong("unitPrice", 0L),
                    unitCost = l.optLong("unitCost", 0L),
                    note = l.optString("note", "")
                )
            }
            TransactionRecord(
                id = o.optString("id"),
                userId = LOCAL_CASHIER_ID,
                receiptNumber = o.optString("receiptNumber"),
                cashierName = o.optString("cashierName", "Kasir Utama"),
                orderType = o.optString("orderType", OrderType.DINE_IN.label),
                tableNumber = o.optString("tableNumber", ""),
                paymentMethod = o.optString("paymentMethod", PaymentMethod.TUNAI.label),
                items = lines,
                subtotal = o.optLong("subtotal", 0L),
                discountAmount = o.optLong("discountAmount", 0L),
                discountLabel = o.optString("discountLabel", ""),
                taxAmount = o.optLong("taxAmount", 0L),
                totalAmount = o.optLong("totalAmount", 0L),
                totalCost = o.optLong("totalCost", 0L),
                cashReceived = o.optLong("cashReceived", 0L),
                changeAmount = o.optLong("changeAmount", 0L),
                createdAt = Timestamp(Date(o.optLong("createdAtMs", System.currentTimeMillis())))
            )
        }

        return true
    }
}
