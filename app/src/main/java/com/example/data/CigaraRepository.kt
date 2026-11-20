package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.model.CartItem
import com.example.model.ExpenseRecord
import com.example.model.MenuCategory
import com.example.model.MenuItem
import com.example.model.OrderType
import com.example.model.PaymentMethod
import com.example.model.StoreSettings
import com.example.model.SubscriptionPayment
import com.example.model.SubscriptionStatus
import com.example.model.TransactionRecord
import com.example.model.VoucherToken
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class CigaraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val syncMutex = Mutex()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    fun observeSubscription(userId: String): Flow<SubscriptionStatus?> = flow {
        val docRef = userRoot(userId).collection("subscription").document("current")
        emitAll(
            docRef.snapshots()
                .map { it.toObject(SubscriptionStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.GET, docRef.path, userId) }
        )
    }

    fun observeSettings(userId: String): Flow<StoreSettings?> = flow {
        val docRef = userRoot(userId).collection("settings").document("store")
        emitAll(
            docRef.snapshots()
                .map { it.toObject(StoreSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.GET, docRef.path, userId) }
        )
    }

    fun observeMenus(userId: String): Flow<List<MenuItem>> = flow {
        val colRef = userRoot(userId).collection("menus")
        emitAll(
            colRef.orderBy("name", Query.Direction.ASCENDING).snapshots()
                .map { snap -> snap.toObjects(MenuItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, userId) }
        )
    }

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow {
        val colRef = userRoot(userId).collection("transactions")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING).snapshots()
                .map { snap -> snap.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, userId) }
        )
    }

    fun observeExpenses(userId: String): Flow<List<ExpenseRecord>> = flow {
        val colRef = userRoot(userId).collection("expenses")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING).snapshots()
                .map { snap -> snap.toObjects(ExpenseRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, userId) }
        )
    }

    fun observeVouchers(userId: String): Flow<List<VoucherToken>> = flow {
        val colRef = userRoot(userId).collection("vouchers")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING).snapshots()
                .map { snap -> snap.toObjects(VoucherToken::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, userId) }
        )
    }

    fun observeSubscriptionPayments(userId: String): Flow<List<SubscriptionPayment>> = flow {
        val colRef = userRoot(userId).collection("subscription_payments")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING).snapshots()
                .map { snap -> snap.toObjects(SubscriptionPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, userId) }
        )
    }

    private fun handleStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    /**
     * Probes authoritative Firestore server timestamp (immune to device clock tampering)
     * and seeds initial Cigara POS trial + demo catalog if first launch.
     */
    suspend fun syncServerTimeAndInitializeStore(userId: String): Result<Long> = syncMutex.withLock {
        val subRef = userRoot(userId).collection("subscription").document("current")
        val settingsRef = userRoot(userId).collection("settings").document("store")
        return@withLock try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna tidak cocok." }

            // 1. Ensure settings exists first so we always have a server-timestamp anchor
            val settingsSnap = settingsRef.get(Source.SERVER).await()
            if (!settingsSnap.exists()) {
                val defaultSettings = mapOf(
                    "userId" to uid,
                    "storeName" to "CIGARA - COFFEE AND EATERY",
                    "storeAddress" to "Jl. Pantai Tropis No. 18, Bali - Indonesia",
                    "storePhone" to "0812-3456-7890",
                    "cashierName" to (auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Kasir Utama"),
                    "receiptFooter" to "Terima kasih telah berkunjung ke Cigara Coffee & Eatery!",
                    "taxEnabled" to true,
                    "taxPercent" to 10L,
                    "superAdminPin" to "202688",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                settingsRef.set(defaultSettings).await()
            } else {
                settingsRef.update(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()
            }

            val freshSettings = settingsRef.get(Source.SERVER).await()
            val serverNowMs = freshSettings.getTimestamp("updatedAt")?.toDate()?.time
                ?: System.currentTimeMillis()

            // 2. Ensure subscription exists with 7-day trial anchored strictly to server time
            val subSnap = subRef.get(Source.SERVER).await()
            if (!subSnap.exists()) {
                val trialExpiry = Timestamp(Date(serverNowMs + 7L * 86_400_000L))
                val initialSub = mapOf(
                    "userId" to uid,
                    "planName" to "Trial 7 Hari",
                    "locked" to false,
                    "expiredAt" to trialExpiry,
                    "lastServerSyncAt" to FieldValue.serverTimestamp(),
                    "priceMonthly" to 150_000L,
                    "priceQuarterly" to 400_000L,
                    "adminWhatsapp" to "6281234567890",
                    "adminBankInfo" to "BCA 8830-1122-9900 a.n. Cigara Tech",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                subRef.set(initialSub).await()
            } else {
                subRef.update(
                    mapOf(
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val freshSub = subRef.get(Source.SERVER).await()
            val authoritativeNowMs = freshSub.getTimestamp("lastServerSyncAt")?.toDate()?.time
                ?: serverNowMs

            // 3. Seed initial demo menu, transactions, expenses, and starter voucher if empty
            seedInitialDataIfEmpty(uid)

            Result.success(authoritativeNowMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, subRef.path)
            Result.failure(e)
        }
    }

    suspend fun probeServerTime(userId: String): Result<Long> = syncMutex.withLock {
        val subRef = userRoot(userId).collection("subscription").document("current")
        return@withLock try {
            val uid = requireUserId()
            check(uid == userId)
            val existingSnap = subRef.get(Source.SERVER).await()
            if (!existingSnap.exists()) {
                return@withLock initializeInsideLock(uid)
            }
            subRef.update(
                mapOf(
                    "lastServerSyncAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val snap = subRef.get(Source.SERVER).await()
            val serverMs = snap.getTimestamp("lastServerSyncAt")?.toDate()?.time
                ?: throw IllegalStateException("Gagal memverifikasi waktu server.")
            Result.success(serverMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, subRef.path)
            Result.failure(e)
        }
    }

    private suspend fun initializeInsideLock(uid: String): Result<Long> {
        val subRef = userRoot(uid).collection("subscription").document("current")
        val settingsRef = userRoot(uid).collection("settings").document("store")
        val settingsSnap = settingsRef.get(Source.SERVER).await()
        if (!settingsSnap.exists()) {
            val defaultSettings = mapOf(
                "userId" to uid,
                "storeName" to "CIGARA - COFFEE AND EATERY",
                "storeAddress" to "Jl. Pantai Tropis No. 18, Bali - Indonesia",
                "storePhone" to "0812-3456-7890",
                "cashierName" to (auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Kasir Utama"),
                "receiptFooter" to "Terima kasih telah berkunjung ke Cigara Coffee & Eatery!",
                "taxEnabled" to true,
                "taxPercent" to 10L,
                "superAdminPin" to "202688",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            settingsRef.set(defaultSettings).await()
        }
        val freshSettings = settingsRef.get(Source.SERVER).await()
        val serverNowMs = freshSettings.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
        val trialExpiry = Timestamp(Date(serverNowMs + 7L * 86_400_000L))
        subRef.set(
            mapOf(
                "userId" to uid,
                "planName" to "Trial 7 Hari",
                "locked" to false,
                "expiredAt" to trialExpiry,
                "lastServerSyncAt" to FieldValue.serverTimestamp(),
                "priceMonthly" to 150_000L,
                "priceQuarterly" to 400_000L,
                "adminWhatsapp" to "6281234567890",
                "adminBankInfo" to "BCA 8830-1122-9900 a.n. Cigara Tech",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        val freshSub = subRef.get(Source.SERVER).await()
        seedInitialDataIfEmpty(uid)
        return Result.success(freshSub.getTimestamp("lastServerSyncAt")?.toDate()?.time ?: serverNowMs)
    }

    private suspend fun seedInitialDataIfEmpty(uid: String) {
        val menusCol = userRoot(uid).collection("menus")
        val existingMenus = menusCol.limit(1).get(Source.SERVER).await()
        if (!existingMenus.isEmpty) return

        val batch = db.batch()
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
        )

        seedMenus.forEach { (meta, pricing) ->
            val (docId, name, category) = meta
            val (cost, price, stock) = pricing
            batch.set(
                menusCol.document(docId),
                mapOf(
                    "userId" to uid,
                    "name" to name,
                    "category" to category,
                    "costPrice" to cost,
                    "sellingPrice" to price,
                    "stock" to stock,
                    "imageUri" to "",
                    "available" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        // Seed starter voucher CGR-2026-PRO
        batch.set(
            userRoot(uid).collection("vouchers").document("CGR-2026-PRO"),
            mapOf(
                "userId" to uid,
                "code" to "CGR-2026-PRO",
                "durationDays" to 30L,
                "used" to false,
                "usedAtMs" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        // Seed initial payment log
        batch.set(
            userRoot(uid).collection("subscription_payments").document("pay_trial_init"),
            mapOf(
                "userId" to uid,
                "packageLabel" to "Masa Percobaan Gratis (7 Hari)",
                "method" to "Aktivasi Sistem",
                "amount" to 0L,
                "durationDays" to 7L,
                "status" to "PAID",
                "referenceCode" to "TRIAL-INIT",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        // Seed 2 operational expenses
        val expensesCol = userRoot(uid).collection("expenses")
        batch.set(
            expensesCol.document("exp_seed_1"),
            mapOf(
                "userId" to uid,
                "title" to "Es Batu Kristal 20kg",
                "category" to "Bahan Baku",
                "amount" to 35_000L,
                "notes" to "Stok bar harian",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            expensesCol.document("exp_seed_2"),
            mapOf(
                "userId" to uid,
                "title" to "Gas Elpiji Dapur 12kg",
                "category" to "Operasional",
                "amount" to 215_000L,
                "notes" to "Pengisian dapur eatery",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        batch.commit().await()

        // Seed sample transactions in a second batch after subscription is committed
        val txCol = userRoot(uid).collection("transactions")
        val txBatch = db.batch()
        txBatch.set(
            txCol.document("tx_seed_1"),
            mapOf(
                "userId" to uid,
                "receiptNumber" to "CGR-DEMO-001",
                "cashierName" to "Kasir Utama",
                "orderType" to OrderType.DINE_IN.label,
                "tableNumber" to "Meja 02",
                "paymentMethod" to PaymentMethod.QRIS.label,
                "items" to listOf(
                    mapOf(
                        "menuId" to "menu_kopi_1",
                        "name" to "Cigara Signature Latte",
                        "quantity" to 2L,
                        "unitPrice" to 28_000L,
                        "unitCost" to 11_000L,
                        "note" to "less sugar"
                    ),
                    mapOf(
                        "menuId" to "menu_camilan_2",
                        "name" to "French Butter Croissant",
                        "quantity" to 1L,
                        "unitPrice" to 26_000L,
                        "unitCost" to 11_500L,
                        "note" to "warm up"
                    )
                ),
                "subtotal" to 82_000L,
                "discountAmount" to 0L,
                "discountLabel" to "",
                "taxAmount" to 8_200L,
                "totalAmount" to 90_200L,
                "totalCost" to 33_500L,
                "cashReceived" to 90_200L,
                "changeAmount" to 0L,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        txBatch.set(
            txCol.document("tx_seed_2"),
            mapOf(
                "userId" to uid,
                "receiptNumber" to "CGR-DEMO-002",
                "cashierName" to "Kasir Utama",
                "orderType" to OrderType.TAKEAWAY.label,
                "tableNumber" to "",
                "paymentMethod" to PaymentMethod.TUNAI.label,
                "items" to listOf(
                    mapOf(
                        "menuId" to "menu_makan_1",
                        "name" to "Nasi Goreng Cigara Spesial",
                        "quantity" to 2L,
                        "unitPrice" to 42_000L,
                        "unitCost" to 18_000L,
                        "note" to "pedas sedang"
                    ),
                    mapOf(
                        "menuId" to "menu_kopi_2",
                        "name" to "Es Kopi Susu Aren Coastal",
                        "quantity" to 2L,
                        "unitPrice" to 25_000L,
                        "unitCost" to 9_500L,
                        "note" to "extra ice"
                    )
                ),
                "subtotal" to 134_000L,
                "discountAmount" to 10_000L,
                "discountLabel" to "Promo Opening",
                "taxAmount" to 12_400L,
                "totalAmount" to 136_400L,
                "totalCost" to 55_000L,
                "cashReceived" to 150_000L,
                "changeAmount" to 13_600L,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        txBatch.commit().await()
    }

    suspend fun checkoutOrder(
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
        changeAmount: Long
    ): Result<TransactionRecord> {
        val txCol = userRoot(userId).collection("transactions")
        val subRef = userRoot(userId).collection("subscription").document("current")
        val txDocRef = txCol.document()
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(cartItems.isNotEmpty()) { "Keranjang masih kosong." }
            require(cartItems.size <= 50) { "Maksimal 50 jenis item per struk." }

            // Refresh server sync timestamp before checkout
            val serverMs = probeServerTime(uid).getOrThrow()
            val receiptNum = "CGR-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(serverMs))
            val totalCost = cartItems.sumOf { it.menu.costPrice * it.quantity.toLong() }

            val lineMaps = cartItems.map { item ->
                mapOf(
                    "menuId" to item.menu.id,
                    "name" to item.menu.name,
                    "quantity" to item.quantity.toLong(),
                    "unitPrice" to item.menu.sellingPrice,
                    "unitCost" to item.menu.costPrice,
                    "note" to item.note.take(100)
                )
            }

            db.runTransaction { transaction ->
                val subSnap = transaction.get(subRef)
                val locked = subSnap.getBoolean("locked") ?: true
                val expiredAt = subSnap.getTimestamp("expiredAt")?.toDate()?.time ?: 0L
                if (locked || serverMs >= expiredAt) {
                    throw IllegalStateException("Langganan telah berakhir atau terkunci. Perpanjang untuk melanjutkan transaksi.")
                }

                // Verify and decrement stock for each menu item
                val menuUpdates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Long>>()
                for (item in cartItems) {
                    val mRef = userRoot(uid).collection("menus").document(item.menu.id)
                    val mSnap = transaction.get(mRef)
                    val currentStock = mSnap.getLong("stock") ?: 0L
                    if (currentStock < item.quantity) {
                        throw IllegalStateException("Stok '${item.menu.name}' tidak mencukupi (sisa $currentStock).")
                    }
                    menuUpdates.add(mRef to (currentStock - item.quantity.toLong()))
                }

                menuUpdates.forEach { (ref, newStock) ->
                    transaction.update(
                        ref,
                        mapOf(
                            "stock" to newStock,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val payload = mapOf(
                    "userId" to uid,
                    "receiptNumber" to receiptNum,
                    "cashierName" to cashierName.ifBlank { "Kasir Utama" }.take(60),
                    "orderType" to orderType.label,
                    "tableNumber" to if (orderType == OrderType.DINE_IN) tableNumber.take(30) else "",
                    "paymentMethod" to paymentMethod.label,
                    "items" to lineMaps,
                    "subtotal" to subtotal,
                    "discountAmount" to discountAmount,
                    "discountLabel" to discountLabel.take(40),
                    "taxAmount" to taxAmount,
                    "totalAmount" to totalAmount,
                    "totalCost" to totalCost,
                    "cashReceived" to cashReceived,
                    "changeAmount" to changeAmount,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                transaction.set(txDocRef, payload)
            }.await()

            val createdSnap = txDocRef.get(Source.SERVER).await()
            val record = createdSnap.toObject(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: TransactionRecord(
                    id = txDocRef.id,
                    userId = uid,
                    receiptNumber = receiptNum,
                    cashierName = cashierName,
                    orderType = orderType.label,
                    tableNumber = tableNumber,
                    paymentMethod = paymentMethod.label,
                    subtotal = subtotal,
                    discountAmount = discountAmount,
                    discountLabel = discountLabel,
                    taxAmount = taxAmount,
                    totalAmount = totalAmount,
                    totalCost = totalCost,
                    cashReceived = cashReceived,
                    changeAmount = changeAmount,
                    createdAt = Timestamp(Date(serverMs))
                )
            Result.success(record)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, txDocRef.path)
            Result.failure(e)
        }
    }

    suspend fun upsertMenuItem(
        userId: String,
        existingId: String?,
        name: String,
        category: String,
        costPrice: Long,
        sellingPrice: Long,
        stock: Long,
        imageUri: String,
        available: Boolean
    ): Result<Unit> {
        val col = userRoot(userId).collection("menus")
        val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Nama menu tidak boleh kosong." }
            require(costPrice >= 0L && sellingPrice >= 0L && stock >= 0L) { "Harga dan stok tidak boleh negatif." }

            if (existingId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "category" to category,
                        "costPrice" to costPrice,
                        "sellingPrice" to sellingPrice,
                        "stock" to stock,
                        "imageUri" to imageUri.take(1000),
                        "available" to available,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "category" to category,
                        "costPrice" to costPrice,
                        "sellingPrice" to sellingPrice,
                        "stock" to stock,
                        "imageUri" to imageUri.take(1000),
                        "available" to available,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMenuItem(userId: String, menuId: String): Result<Unit> {
        val docRef = userRoot(userId).collection("menus").document(menuId)
        return try {
            val uid = requireUserId()
            check(uid == userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addExpense(
        userId: String,
        title: String,
        category: String,
        amount: Long,
        notes: String
    ): Result<Unit> {
        val docRef = userRoot(userId).collection("expenses").document()
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Judul pengeluaran wajib diisi." }
            require(amount >= 0L) { "Nominal pengeluaran tidak valid." }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "category" to category.ifBlank { "Operasional" }.take(50),
                    "amount" to amount,
                    "notes" to notes.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(userId: String, expenseId: String): Result<Unit> {
        val docRef = userRoot(userId).collection("expenses").document(expenseId)
        return try {
            val uid = requireUserId()
            check(uid == userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateStoreSettings(
        userId: String,
        storeName: String,
        storeAddress: String,
        storePhone: String,
        cashierName: String,
        receiptFooter: String,
        taxEnabled: Boolean,
        taxPercent: Long
    ): Result<Unit> {
        val docRef = userRoot(userId).collection("settings").document("store")
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(storeName.trim().isNotEmpty()) { "Nama toko wajib diisi." }
            docRef.update(
                mapOf(
                    "storeName" to storeName.trim().take(100),
                    "storeAddress" to storeAddress.trim().take(200),
                    "storePhone" to storePhone.trim().take(40),
                    "cashierName" to cashierName.trim().ifEmpty { "Kasir Utama" }.take(60),
                    "receiptFooter" to receiptFooter.trim().take(250),
                    "taxEnabled" to taxEnabled,
                    "taxPercent" to taxPercent.coerceIn(0L, 50L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateSuperAdminPin(
        userId: String,
        newPin: String
    ): Result<Unit> {
        val docRef = userRoot(userId).collection("settings").document("store")
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanPin = newPin.trim()
            require(cleanPin.length in 4..20) {
                "Kata sandi / PIN Super Admin harus 4–20 karakter."
            }
            docRef.update(
                mapOf(
                    "superAdminPin" to cleanPin,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    /**
     * Redeems a single-use activation code atomically using Firestore Transaction + Server Time.
     */
    suspend fun redeemVoucherCode(userId: String, rawCode: String): Result<Long> {
        val code = rawCode.trim().uppercase(Locale.US)
        val voucherRef = userRoot(userId).collection("vouchers").document(code)
        val subRef = userRoot(userId).collection("subscription").document("current")
        val payRef = userRoot(userId).collection("subscription_payments").document()
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(code.length in 4..40 && code.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                "Format kode voucher tidak valid."
            }
            val serverNowMs = probeServerTime(uid).getOrThrow()

            val addedDays = db.runTransaction { transaction ->
                val vSnap = transaction.get(voucherRef)
                if (!vSnap.exists()) {
                    throw IllegalStateException("Kode aktivasi '$code' tidak ditemukan.")
                }
                val alreadyUsed = vSnap.getBoolean("used") ?: true
                if (alreadyUsed) {
                    throw IllegalStateException("Kode aktivasi '$code' sudah pernah digunakan.")
                }
                val days = (vSnap.getLong("durationDays") ?: 30L).coerceAtLeast(1L)
                val subSnap = transaction.get(subRef)
                val currentExpMs = subSnap.getTimestamp("expiredAt")?.toDate()?.time ?: serverNowMs
                val baseMs = maxOf(serverNowMs, currentExpMs)
                val newExpiry = Timestamp(Date(baseMs + days * 86_400_000L))

                transaction.update(
                    voucherRef,
                    mapOf(
                        "used" to true,
                        "usedAtMs" to serverNowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.update(
                    subRef,
                    mapOf(
                        "planName" to "Aktivasi Voucher (+$days Hari)",
                        "locked" to false,
                        "expiredAt" to newExpiry,
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(
                    payRef,
                    mapOf(
                        "userId" to uid,
                        "packageLabel" to "Voucher $code (+$days Hari)",
                        "method" to "Voucher Aktivasi",
                        "amount" to 0L,
                        "durationDays" to days,
                        "status" to "PAID",
                        "referenceCode" to code,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                days
            }.await()

            Result.success(addedDays)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, voucherRef.path)
            Result.failure(e)
        }
    }

    data class GatewayInvoiceResult(
        val paymentDocId: String,
        val orderId: String,
        val channelLabel: String,
        val qrisOrVaContent: String,
        val amount: Long,
        val durationDays: Long,
        val isLiveMidtrans: Boolean
    )

    /**
     * Initiates a Midtrans/Xendit Sandbox/Live invoice (when MIDTRANS_SERVER_KEY secret is configured)
     * or creates a Sandbox Invoice in Firestore ready for Webhook settlement testing.
     */
    suspend fun createGatewayInvoice(
        userId: String,
        packageLabel: String,
        amount: Long,
        durationDays: Long,
        channel: String // "QRIS" or "Virtual Account"
    ): Result<GatewayInvoiceResult> {
        val payRef = userRoot(userId).collection("subscription_payments").document()
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val orderId = "CGR-SUB-${System.currentTimeMillis().toString().takeLast(6)}-${UUID.randomUUID().toString().take(4).uppercase()}"

            var qrisOrVaPayload = if (channel == "QRIS") {
                "00020101021226580014ID.CO.CIGARA.POS0118936005030000089824520458125303360540${amount}5802ID5917CIGARA COFFEE POS6008DENPASAR62200116$orderId"
            } else {
                "88008${(1000000000L..9999999999L).random()}"
            }
            var isLiveMidtrans = false

            val midtransKey = BuildConfig.MIDTRANS_SERVER_KEY
            if (midtransKey.isNotBlank() && !midtransKey.startsWith("MY_")) {
                withContext(Dispatchers.IO) {
                    try {
                        val reqBodyJson = JSONObject().apply {
                            put("payment_type", if (channel == "QRIS") "qris" else "bank_transfer")
                            put("transaction_details", JSONObject().apply {
                                put("order_id", orderId)
                                put("gross_amount", amount)
                            })
                            if (channel != "QRIS") {
                                put("bank_transfer", JSONObject().apply { put("bank", "bca") })
                            }
                        }
                        val req = Request.Builder()
                            .url("https://api.sandbox.midtrans.com/v2/charge")
                            .addHeader("Authorization", Credentials.basic(midtransKey, ""))
                            .addHeader("Accept", "application/json")
                            .post(reqBodyJson.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            val bodyStr = resp.body?.string().orEmpty()
                            if (resp.isSuccessful && bodyStr.isNotBlank()) {
                                val json = JSONObject(bodyStr)
                                val qrStr = json.optString("qr_string")
                                val vaNums = json.optJSONArray("va_numbers")
                                if (qrStr.isNotBlank()) {
                                    qrisOrVaPayload = qrStr
                                    isLiveMidtrans = true
                                } else if (vaNums != null && vaNums.length() > 0) {
                                    qrisOrVaPayload = vaNums.getJSONObject(0).optString("va_number", qrisOrVaPayload)
                                    isLiveMidtrans = true
                                }
                            }
                        }
                    } catch (netEx: Exception) {
                        Log.w("Gateway", "Midtrans sandbox fallback to local invoice: ${netEx.message}")
                    }
                }
            }

            payRef.set(
                mapOf(
                    "userId" to uid,
                    "packageLabel" to packageLabel,
                    "method" to "Otomatis ($channel)",
                    "amount" to amount,
                    "durationDays" to durationDays,
                    "status" to "PENDING",
                    "referenceCode" to orderId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                GatewayInvoiceResult(
                    paymentDocId = payRef.id,
                    orderId = orderId,
                    channelLabel = channel,
                    qrisOrVaContent = qrisOrVaPayload,
                    amount = amount,
                    durationDays = durationDays,
                    isLiveMidtrans = isLiveMidtrans
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, payRef.path)
            Result.failure(e)
        }
    }

    /**
     * Simulates or processes `/api/payment-webhook` settlement: marks PENDING invoice as PAID
     * and atomically extends subscription `expiredAt` based on authoritative server clock.
     */
    suspend fun settleGatewayWebhook(
        userId: String,
        paymentDocId: String,
        packageLabel: String,
        durationDays: Long
    ): Result<Unit> {
        val payRef = userRoot(userId).collection("subscription_payments").document(paymentDocId)
        val subRef = userRoot(userId).collection("subscription").document("current")
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val serverNowMs = probeServerTime(uid).getOrThrow()

            db.runTransaction { transaction ->
                val pSnap = transaction.get(payRef)
                if (!pSnap.exists()) throw IllegalStateException("Invoice tidak ditemukan.")
                val status = pSnap.getString("status") ?: ""
                if (status != "PENDING") throw IllegalStateException("Invoice sudah diproses ($status).")

                val subSnap = transaction.get(subRef)
                val currentExpMs = subSnap.getTimestamp("expiredAt")?.toDate()?.time ?: serverNowMs
                val baseMs = maxOf(serverNowMs, currentExpMs)
                val newExpiry = Timestamp(Date(baseMs + durationDays * 86_400_000L))

                transaction.update(
                    payRef,
                    mapOf(
                        "status" to "PAID",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.update(
                    subRef,
                    mapOf(
                        "planName" to packageLabel,
                        "locked" to false,
                        "expiredAt" to newExpiry,
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, payRef.path)
            Result.failure(e)
        }
    }

    // --- SUPER ADMIN OPERATIONS ---

    suspend fun adminExtendDays(userId: String, days: Long): Result<Unit> {
        val subRef = userRoot(userId).collection("subscription").document("current")
        val payRef = userRoot(userId).collection("subscription_payments").document()
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val serverNowMs = probeServerTime(uid).getOrThrow()
            db.runTransaction { transaction ->
                val snap = transaction.get(subRef)
                val currentExpMs = snap.getTimestamp("expiredAt")?.toDate()?.time ?: serverNowMs
                val baseMs = maxOf(serverNowMs, currentExpMs)
                val newExpiry = Timestamp(Date(baseMs + days * 86_400_000L))
                transaction.update(
                    subRef,
                    mapOf(
                        "planName" to "Super Admin (+$days Hari)",
                        "locked" to false,
                        "expiredAt" to newExpiry,
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(
                    payRef,
                    mapOf(
                        "userId" to uid,
                        "packageLabel" to "Perpanjangan Admin (+$days Hari)",
                        "method" to "Super Admin Manual",
                        "amount" to 0L,
                        "durationDays" to days,
                        "status" to "PAID",
                        "referenceCode" to "ADM-${System.currentTimeMillis().toString().takeLast(6)}",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, subRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminSetExpiryTimestamp(userId: String, expiryMs: Long): Result<Unit> {
        val subRef = userRoot(userId).collection("subscription").document("current")
        return try {
            val uid = requireUserId()
            check(uid == userId)
            subRef.update(
                mapOf(
                    "planName" to "Atur Tanggal Manual",
                    "locked" to false,
                    "expiredAt" to Timestamp(Date(expiryMs)),
                    "lastServerSyncAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, subRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminToggleLock(userId: String, locked: Boolean): Result<Unit> {
        val subRef = userRoot(userId).collection("subscription").document("current")
        return try {
            val uid = requireUserId()
            check(uid == userId)
            subRef.update(
                mapOf(
                    "locked" to locked,
                    "lastServerSyncAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, subRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminGenerateVoucher(userId: String, customCode: String, durationDays: Long): Result<String> {
        val code = customCode.trim().uppercase(Locale.US).ifBlank {
            "CGR-2026-${UUID.randomUUID().toString().take(4).uppercase()}"
        }
        val docRef = userRoot(userId).collection("vouchers").document(code)
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(code.length in 4..40 && code.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                "Kode hanya boleh huruf, angka, dan tanda hubung (-)."
            }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "code" to code,
                    "durationDays" to durationDays.coerceIn(1L, 3650L),
                    "used" to false,
                    "usedAtMs" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateBillingConfig(
        userId: String,
        priceMonthly: Long,
        priceQuarterly: Long,
        adminWhatsapp: String,
        adminBankInfo: String
    ): Result<Unit> {
        val subRef = userRoot(userId).collection("subscription").document("current")
        return try {
            val uid = requireUserId()
            check(uid == userId)
            subRef.update(
                mapOf(
                    "priceMonthly" to priceMonthly.coerceAtLeast(0L),
                    "priceQuarterly" to priceQuarterly.coerceAtLeast(0L),
                    "adminWhatsapp" to adminWhatsapp.trim().ifBlank { "6281234567890" }.take(30),
                    "adminBankInfo" to adminBankInfo.trim().ifBlank { "BCA 8830-1122-9900" }.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, subRef.path)
            Result.failure(e)
        }
    }
}
