package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.CartItem
import com.example.model.CheckoutOutcome
import com.example.model.DatabaseBackupResult
import com.example.model.ExpenseRecord
import com.example.model.MainCashierMember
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
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class CigaraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : PosDataSource {
    companion object {
        const val ADMIN_EMAIL = "idhamajja1122@gmail.com"
        private const val SERVER_PROBE_TIMEOUT_MS = 3_500L

        fun isAdminEmail(email: String?): Boolean =
            email?.trim()?.equals(ADMIN_EMAIL, ignoreCase = true) == true

        fun hashEmailKey(email: String): String {
            val clean = email.trim().lowercase(Locale.US)
            val digest = MessageDigest.getInstance("SHA-256")
            return digest.digest(clean.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }

        fun isOfflineException(error: Throwable): Boolean {
            if (error is TimeoutCancellationException) return true
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError != null) {
                return firestoreError.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    firestoreError.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            }
            val msg = error.message.orEmpty()
            return msg.contains("offline", ignoreCase = true) ||
                msg.contains("unavailable", ignoreCase = true) ||
                msg.contains("network", ignoreCase = true)
        }
    }

    constructor(context: Context) : this(
        FirestoreProvider.getDatabase(context)
    )

    private val syncMutex = Mutex()

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun requireStoreAccess(targetStoreId: String): String {
        val uid = requireUserId()
        val isSharedMain = targetStoreId == LocalPosRepository.LOCAL_CASHIER_ID
        check(uid == targetStoreId || isSharedMain) { "Sesi pengguna tidak cocok." }
        return targetStoreId
    }

    private fun requireAdmin() {
        check(isAdminEmail(auth.currentUser?.email)) {
            "Akses ditolak: hanya akun Admin ($ADMIN_EMAIL) yang diizinkan."
        }
    }

    suspend fun isAuthorizedMainCashier(email: String?): Boolean {
        val cleanEmail = email?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanEmail.isBlank() || isAdminEmail(cleanEmail)) return false
        val memberKey = hashEmailKey(cleanEmail)
        val docRef = userRoot(LocalPosRepository.LOCAL_CASHIER_ID)
            .collection("members")
            .document(memberKey)
        return try {
            requireUserId()
            // Ensure Firebase Auth token is loaded before evaluating email_verified rules
            runCatching { auth.currentUser?.getIdToken(false)?.await() }
            val snap = try {
                withTimeout(SERVER_PROBE_TIMEOUT_MS + 1_500L) {
                    docRef.get(Source.SERVER).await()
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    docRef.get(Source.CACHE).await()
                } else {
                    throw e
                }
            } catch (serverErr: Exception) {
                if (isOfflineException(serverErr)) {
                    docRef.get(Source.CACHE).await()
                } else {
                    throw serverErr
                }
            }
            snap.exists() && snap.getString("email")?.trim()?.lowercase(Locale.US) == cleanEmail
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Log.w("CigaraRepository", "Main cashier membership check failed (defaulting to branch store)", e)
            false
        }
    }

    fun observeIsAuthorizedMainCashier(email: String?): Flow<Boolean> = flow {
        val cleanEmail = email?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanEmail.isBlank() || isAdminEmail(cleanEmail)) {
            emit(false)
            return@flow
        }
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(false)
            return@flow
        }
        val memberKey = hashEmailKey(cleanEmail)
        val docRef = userRoot(LocalPosRepository.LOCAL_CASHIER_ID)
            .collection("members")
            .document(memberKey)

        // Check fresh server state first so newly added Gmail accounts join Kasir Utama immediately.
        var lastKnown = isAuthorizedMainCashier(cleanEmail)
        emit(lastKnown)

        while (true) {
            var shouldRetry = false
            try {
                docRef.snapshots().collect { snap ->
                    val authorized = snap.exists() &&
                        snap.getString("email")?.trim()?.lowercase(Locale.US) == cleanEmail
                    if (authorized != lastKnown) {
                        lastKnown = authorized
                        emit(authorized)
                    }
                }
                break
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                Log.w("CigaraRepository", "Live main cashier membership stream paused; retrying", error)
                handleFirestoreError(error, OperationType.GET, docRef.path)
                shouldRetry = true
            }
            if (!shouldRetry) break
            kotlinx.coroutines.delay(3_000L)
        }
    }

    fun observeMainStoreExists(): Flow<Boolean> = flow {
        val uid = requireUserId()
        requireAdmin()
        val docRef = userRoot(LocalPosRepository.LOCAL_CASHIER_ID)
        emitAll(
            docRef.snapshots()
                .map { snap -> snap.exists() }
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w("CigaraRepository", "Failed observing main store existence for $uid", error)
                    emit(false)
                }
        )
    }

    fun observeMainCashierMembers(): Flow<List<MainCashierMember>> = flow {
        val uid = requireUserId()
        requireAdmin()
        val colRef = userRoot(LocalPosRepository.LOCAL_CASHIER_ID).collection("members")
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    snap.toObjects(MainCashierMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, uid) }
        )
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    fun observeAllTenants(): Flow<List<TenantProfile>> = flow {
        val uid = requireUserId()
        requireAdmin()
        val colRef = db.collection("users")
        emitAll(
            colRef.orderBy("updatedAt", Query.Direction.DESCENDING).snapshots()
                .map { snap -> snap.toObjects(TenantProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, uid) }
        )
    }

    override fun observeSubscription(userId: String): Flow<SubscriptionStatus?> = flow {
        val docRef = userRoot(userId).collection("subscription").document("current")
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    val status = snap.toObject(SubscriptionStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (status != null) {
                        val normalizedBank = if (status.adminBankInfo.isBlank() || status.adminBankInfo.startsWith("BCA 8830-1122-9900")) {
                            "SeaBank : 901829066443"
                        } else {
                            status.adminBankInfo
                        }
                        val normalizedWa = if (status.adminWhatsapp.isBlank() || status.adminWhatsapp == "6281234567890") {
                            "6281282845709"
                        } else {
                            status.adminWhatsapp
                        }
                        if (normalizedBank != status.adminBankInfo || normalizedWa != status.adminWhatsapp) {
                            status.copy(adminBankInfo = normalizedBank, adminWhatsapp = normalizedWa)
                        } else {
                            status
                        }
                    } else {
                        null
                    }
                }
                .catch { error -> handleStreamError(error, OperationType.GET, docRef.path, userId) }
        )
    }

    override fun observeSettings(userId: String): Flow<StoreSettings?> = flow {
        val docRef = userRoot(userId).collection("settings").document("store")
        emitAll(
            docRef.snapshots()
                .map { it.toObject(StoreSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.GET, docRef.path, userId) }
        )
    }

    override fun observeMenus(userId: String): Flow<List<MenuItem>> = flow {
        val colRef = userRoot(userId).collection("menus")
        emitAll(
            colRef.orderBy("name", Query.Direction.ASCENDING).snapshots()
                .map { snap -> snap.toObjects(MenuItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, userId) }
        )
    }

    override fun observeTransactionsWithMetadata(userId: String): Flow<TransactionFeed> = flow {
        val colRef = userRoot(userId).collection("transactions")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    val txs = snap.toObjects(TransactionRecord::class.java, est)
                    val pendingIds = snap.documents
                        .filter { it.metadata.hasPendingWrites() }
                        .map { it.id }
                        .toSet()
                    TransactionFeed(
                        transactions = txs,
                        pendingWriteIds = pendingIds,
                        isFromCache = snap.metadata.isFromCache
                    )
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, colRef.path, userId) }
        )
    }

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> =
        observeTransactionsWithMetadata(userId).map { it.transactions }

    override fun observeExpenses(userId: String): Flow<List<ExpenseRecord>> = flow {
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
        if (exceptionToLog != null && (auth.currentUser?.uid == expectedUid || expectedUid == LocalPosRepository.LOCAL_CASHIER_ID)) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    override suspend fun waitForPendingWrites(): Result<Unit> {
        return try {
            requireUserId()
            db.waitForPendingWrites().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "pending_writes")
            Result.failure(e)
        }
    }

    /**
     * Probes authoritative Firestore server timestamp (immune to device clock tampering)
     * and seeds initial Cigara POS trial + demo catalog if first launch.
     * Falls back cleanly to local persistent cache when offline.
     */
    override suspend fun syncServerTimeAndInitializeStore(
        userId: String,
        isOnline: Boolean
    ): Result<Long> = syncMutex.withLock {
        val subRef = userRoot(userId).collection("subscription").document("current")
        val settingsRef = userRoot(userId).collection("settings").document("store")
        return@withLock try {
            val uid = requireStoreAccess(userId)
            val isSharedMain = uid == LocalPosRepository.LOCAL_CASHIER_ID

            if (!isOnline) {
                return@withLock readCachedServerClockFallback(subRef, settingsRef)
            }

            try {
                withTimeout(SERVER_PROBE_TIMEOUT_MS + 2_500L) {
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
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        settingsRef.set(defaultSettings).await()
                    } else {
                        settingsRef.update(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()
                    }

                    val freshSettings = settingsRef.get(Source.SERVER).await()
                    val resolvedStoreName = freshSettings.getString("storeName")
                        ?.takeIf { it.isNotBlank() }
                        ?.take(100)
                        ?: "CIGARA - COFFEE AND EATERY"
                    val ownerEmail = auth.currentUser?.email.orEmpty().trim().take(120)

                    // Upsert /users/{uid} directory profile so Admin can list and manage stores remotely
                    if (!isSharedMain) {
                        val tenantRef = userRoot(uid)
                        val tenantSnap = tenantRef.get(Source.SERVER).await()
                        if (!tenantSnap.exists()) {
                            tenantRef.set(
                                mapOf(
                                    "userId" to uid,
                                    "ownerEmail" to ownerEmail,
                                    "storeName" to resolvedStoreName,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        } else {
                            tenantRef.update(
                                mapOf(
                                    "ownerEmail" to ownerEmail,
                                    "storeName" to resolvedStoreName,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }

                    val serverNowMs = freshSettings.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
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
                            "adminWhatsapp" to "6281282845709",
                            "adminBankInfo" to "SeaBank : 901829066443",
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
                    val authoritativeNowMs = freshSub.getTimestamp("lastServerSyncAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                        ?: freshSub.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                        ?: serverNowMs

                    // 3. Seed initial demo menu, transactions, and expenses if empty
                    seedInitialDataIfEmpty(uid)

                    Result.success(authoritativeNowMs)
                }
            } catch (timeout: TimeoutCancellationException) {
                Log.w("CigaraRepository", "Server sync timed out; falling back to local cache", timeout)
                readCachedServerClockFallback(subRef, settingsRef)
            } catch (e: Exception) {
                if (isOfflineException(e)) {
                    Log.w("CigaraRepository", "Offline during store init; falling back to local cache", e)
                    readCachedServerClockFallback(subRef, settingsRef)
                } else {
                    throw e
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, subRef.path)
            Result.failure(e)
        }
    }

    private suspend fun readCachedServerClockFallback(
        subRef: com.google.firebase.firestore.DocumentReference,
        settingsRef: com.google.firebase.firestore.DocumentReference
    ): Result<Long> {
        val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val cachedSub = runCatching { subRef.get(Source.CACHE).await() }.getOrNull()
        val cachedSettings = runCatching { settingsRef.get(Source.CACHE).await() }.getOrNull()
        if (cachedSub != null && cachedSub.exists()) {
            val cachedSyncMs = cachedSub.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
                ?: cachedSub.getTimestamp("updatedAt", est)?.toDate()?.time
                ?: cachedSettings?.getTimestamp("updatedAt", est)?.toDate()?.time
                ?: System.currentTimeMillis()
            return Result.success(maxOf(cachedSyncMs, System.currentTimeMillis()))
        }
        return Result.failure(
            IllegalStateException("Offline: tidak dapat memuat data toko karena belum pernah tersinkronisasi ke perangkat.")
        )
    }

    override suspend fun probeServerTime(userId: String, isOnline: Boolean): Result<Long> = syncMutex.withLock {
        val subRef = userRoot(userId).collection("subscription").document("current")
        val settingsRef = userRoot(userId).collection("settings").document("store")
        return@withLock try {
            val uid = requireStoreAccess(userId)
            if (!isOnline) {
                return@withLock readCachedServerClockFallback(subRef, settingsRef)
            }
            val serverMs = withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                val existingSnap = subRef.get(Source.SERVER).await()
                if (!existingSnap.exists()) {
                    return@withTimeout initializeInsideLock(uid).getOrThrow()
                }
                subRef.update(
                    mapOf(
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val snap = subRef.get(Source.SERVER).await()
                val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                snap.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
                    ?: snap.getTimestamp("updatedAt", est)?.toDate()?.time
                    ?: existingSnap.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
                    ?: existingSnap.getTimestamp("updatedAt", est)?.toDate()?.time
                    ?: System.currentTimeMillis()
            }
            Result.success(serverMs)
        } catch (timeout: TimeoutCancellationException) {
            readCachedServerClockFallback(subRef, settingsRef)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isOfflineException(e)) {
                readCachedServerClockFallback(subRef, settingsRef)
            } else {
                handleFirestoreError(e, OperationType.UPDATE, subRef.path)
                Result.failure(e)
            }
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
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            settingsRef.set(defaultSettings).await()
        }
        val isSharedMain = uid == LocalPosRepository.LOCAL_CASHIER_ID
        if (isSharedMain) {
            return Result.failure(
                IllegalStateException("Kasir Utama Cloud belum aktif atau lisensi belum disiapkan Admin.")
            )
        }
        val freshSettings = settingsRef.get(Source.SERVER).await()
        val resolvedStoreName = freshSettings.getString("storeName")
            ?.takeIf { it.isNotBlank() }
            ?.take(100)
            ?: "CIGARA - COFFEE AND EATERY"
        val ownerEmail = auth.currentUser?.email.orEmpty().trim().take(120)
        val tenantRef = userRoot(uid)
        val tenantSnap = tenantRef.get(Source.SERVER).await()
        if (!tenantSnap.exists()) {
            tenantRef.set(
                mapOf(
                    "userId" to uid,
                    "ownerEmail" to ownerEmail,
                    "storeName" to resolvedStoreName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        val serverNowMs = freshSettings.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: System.currentTimeMillis()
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
                "adminWhatsapp" to "6281282845709",
                "adminBankInfo" to "SeaBank : 901829066443",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        val freshSub = subRef.get(Source.SERVER).await()
        seedInitialDataIfEmpty(uid)
        val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        return Result.success(
            freshSub.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
                ?: freshSub.getTimestamp("updatedAt", est)?.toDate()?.time
                ?: serverNowMs
        )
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
    ): Result<CheckoutOutcome> {
        val txCol = userRoot(userId).collection("transactions")
        val subRef = userRoot(userId).collection("subscription").document("current")
        val txDocRef = txCol.document()
        return try {
            val uid = requireStoreAccess(userId)
            require(cartItems.isNotEmpty()) { "Keranjang masih kosong." }
            require(cartItems.size <= 50) { "Maksimal 50 jenis item per struk." }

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
            val cleanCashier = cashierName.ifBlank { "Kasir Utama" }.take(60)
            val cleanTable = if (orderType == OrderType.DINE_IN) tableNumber.take(30) else ""
            val cleanDiscountLabel = discountLabel.take(40)
            val isAdmin = isAdminEmail(auth.currentUser?.email)

            if (isOnline) {
                try {
                    val serverMs = withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                        val existingSub = subRef.get(Source.SERVER).await()
                        if (!existingSub.exists()) {
                            initializeInsideLock(uid).getOrThrow()
                        } else {
                            subRef.update(
                                mapOf(
                                    "lastServerSyncAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            val snap = subRef.get(Source.SERVER).await()
                            val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            snap.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
                                ?: snap.getTimestamp("updatedAt", est)?.toDate()?.time
                                ?: System.currentTimeMillis()
                        }
                    }

                    val receiptNum = "CGR-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(serverMs))

                    db.runTransaction { transaction ->
                        val subSnap = transaction.get(subRef)
                        val locked = subSnap.getBoolean("locked") ?: true
                        val expiredAt = subSnap.getTimestamp("expiredAt")?.toDate()?.time ?: 0L
                        if (!isAdmin && (locked || serverMs >= expiredAt)) {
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
                            "cashierName" to cleanCashier,
                            "orderType" to orderType.label,
                            "tableNumber" to cleanTable,
                            "paymentMethod" to paymentMethod.label,
                            "items" to lineMaps,
                            "subtotal" to subtotal,
                            "discountAmount" to discountAmount,
                            "discountLabel" to cleanDiscountLabel,
                            "taxAmount" to taxAmount,
                            "totalAmount" to totalAmount,
                            "totalCost" to totalCost,
                            "cashReceived" to cashReceived,
                            "changeAmount" to changeAmount,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        transaction.set(txDocRef, payload)
                    }.await()

                    val createdSnap = txDocRef.get(Source.DEFAULT).await()
                    val record = createdSnap.toObject(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: buildFallbackTransactionRecord(
                            id = txDocRef.id,
                            uid = uid,
                            receiptNum = receiptNum,
                            cashierName = cleanCashier,
                            orderType = orderType,
                            tableNumber = cleanTable,
                            paymentMethod = paymentMethod,
                            cartItems = cartItems,
                            subtotal = subtotal,
                            discountAmount = discountAmount,
                            discountLabel = cleanDiscountLabel,
                            taxAmount = taxAmount,
                            totalAmount = totalAmount,
                            totalCost = totalCost,
                            cashReceived = cashReceived,
                            changeAmount = changeAmount,
                            createdAtMs = serverMs
                        )
                    return Result.success(CheckoutOutcome(record = record, queuedOffline = false))
                } catch (timeout: TimeoutCancellationException) {
                    Log.w("CigaraRepository", "Online checkout timed out; queueing offline batch", timeout)
                } catch (e: Exception) {
                    if (!isOfflineException(e)) {
                        throw e
                    }
                    Log.w("CigaraRepository", "Network unavailable during checkout; queueing offline batch", e)
                }
            }

            // Offline persistence queue path: validates against local cache & commits atomic WriteBatch locally
            val queuedOutcome = queueOfflineCheckout(
                uid = uid,
                isAdmin = isAdmin,
                subRef = subRef,
                txDocRef = txDocRef,
                cartItems = cartItems,
                lineMaps = lineMaps,
                orderType = orderType,
                tableNumber = cleanTable,
                paymentMethod = paymentMethod,
                cashierName = cleanCashier,
                subtotal = subtotal,
                discountAmount = discountAmount,
                discountLabel = cleanDiscountLabel,
                taxAmount = taxAmount,
                totalAmount = totalAmount,
                totalCost = totalCost,
                cashReceived = cashReceived,
                changeAmount = changeAmount,
                onQueuedSyncFailure = onQueuedSyncFailure
            )
            Result.success(queuedOutcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, txDocRef.path)
            Result.failure(e)
        }
    }

    private suspend fun queueOfflineCheckout(
        uid: String,
        isAdmin: Boolean,
        subRef: com.google.firebase.firestore.DocumentReference,
        txDocRef: com.google.firebase.firestore.DocumentReference,
        cartItems: List<CartItem>,
        lineMaps: List<Map<String, Any>>,
        orderType: OrderType,
        tableNumber: String,
        paymentMethod: PaymentMethod,
        cashierName: String,
        subtotal: Long,
        discountAmount: Long,
        discountLabel: String,
        taxAmount: Long,
        totalAmount: Long,
        totalCost: Long,
        cashReceived: Long,
        changeAmount: Long,
        onQueuedSyncFailure: ((Throwable) -> Unit)?
    ): CheckoutOutcome {
        val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        val subSnap = runCatching { subRef.get(Source.CACHE).await() }.getOrNull()
        val cachedSyncMs = subSnap?.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
            ?: subSnap?.getTimestamp("updatedAt", est)?.toDate()?.time
            ?: 0L
        val effectiveNowMs = maxOf(cachedSyncMs, System.currentTimeMillis())

        if (!isAdmin) {
            if (subSnap == null || !subSnap.exists()) {
                throw IllegalStateException("Data langganan belum tersimpan offline. Hubungkan ke internet terlebih dahulu.")
            }
            val locked = subSnap.getBoolean("locked") ?: true
            val expiredAt = subSnap.getTimestamp("expiredAt")?.toDate()?.time ?: 0L
            if (locked || effectiveNowMs >= expiredAt) {
                throw IllegalStateException("Langganan telah berakhir atau terkunci. Perpanjang untuk melanjutkan transaksi.")
            }
        }

        val batch = db.batch()
        for (item in cartItems) {
            val mRef = userRoot(uid).collection("menus").document(item.menu.id)
            val mSnap = runCatching { mRef.get(Source.CACHE).await() }.getOrNull()
            val currentStock = mSnap?.getLong("stock") ?: item.menu.stock
            if (currentStock < item.quantity) {
                throw IllegalStateException("Stok '${item.menu.name}' tidak mencukupi (sisa $currentStock).")
            }
            batch.update(
                mRef,
                mapOf(
                    "stock" to FieldValue.increment(-item.quantity.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        val receiptNum = "CGR-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(effectiveNowMs))
        val payload = mapOf(
            "userId" to uid,
            "receiptNumber" to receiptNum,
            "cashierName" to cashierName,
            "orderType" to orderType.label,
            "tableNumber" to tableNumber,
            "paymentMethod" to paymentMethod.label,
            "items" to lineMaps,
            "subtotal" to subtotal,
            "discountAmount" to discountAmount,
            "discountLabel" to discountLabel,
            "taxAmount" to taxAmount,
            "totalAmount" to totalAmount,
            "totalCost" to totalCost,
            "cashReceived" to cashReceived,
            "changeAmount" to changeAmount,
            "createdAt" to FieldValue.serverTimestamp()
        )
        batch.set(txDocRef, payload)

        // Commit writes immediately to Firestore's persistent local queue without blocking on server ACK.
        // Server sync happens automatically once connectivity is restored.
        val commitTask = batch.commit()
        commitTask.addOnFailureListener { err ->
            handleFirestoreError(err, OperationType.CREATE, txDocRef.path)
            onQueuedSyncFailure?.invoke(err)
        }

        // Reading from CACHE executes after batch.commit() on Firestore's serial queue, ensuring
        // the mutation is persisted in SQLite cache before returning to the UI.
        val cachedSnap = runCatching { txDocRef.get(Source.CACHE).await() }.getOrNull()
        val record = cachedSnap?.toObject(TransactionRecord::class.java, est)
            ?: buildFallbackTransactionRecord(
                id = txDocRef.id,
                uid = uid,
                receiptNum = receiptNum,
                cashierName = cashierName,
                orderType = orderType,
                tableNumber = tableNumber,
                paymentMethod = paymentMethod,
                cartItems = cartItems,
                subtotal = subtotal,
                discountAmount = discountAmount,
                discountLabel = discountLabel,
                taxAmount = taxAmount,
                totalAmount = totalAmount,
                totalCost = totalCost,
                cashReceived = cashReceived,
                changeAmount = changeAmount,
                createdAtMs = effectiveNowMs
            )
        return CheckoutOutcome(record = record, queuedOffline = true)
    }

    private fun buildFallbackTransactionRecord(
        id: String,
        uid: String,
        receiptNum: String,
        cashierName: String,
        orderType: OrderType,
        tableNumber: String,
        paymentMethod: PaymentMethod,
        cartItems: List<CartItem>,
        subtotal: Long,
        discountAmount: Long,
        discountLabel: String,
        taxAmount: Long,
        totalAmount: Long,
        totalCost: Long,
        cashReceived: Long,
        changeAmount: Long,
        createdAtMs: Long
    ): TransactionRecord = TransactionRecord(
        id = id,
        userId = uid,
        receiptNumber = receiptNum,
        cashierName = cashierName,
        orderType = orderType.label,
        tableNumber = tableNumber,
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
        discountLabel = discountLabel,
        taxAmount = taxAmount,
        totalAmount = totalAmount,
        totalCost = totalCost,
        cashReceived = cashReceived,
        changeAmount = changeAmount,
        createdAt = Timestamp(Date(createdAtMs))
    )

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
    ): Result<SplitCheckoutOutcome> {
        val txCol = userRoot(userId).collection("transactions")
        val subRef = userRoot(userId).collection("subscription").document("current")
        val txRefs = shares.map { txCol.document() }
        return try {
            val uid = requireStoreAccess(userId)
            require(cartItems.isNotEmpty()) { "Keranjang masih kosong." }
            require(cartItems.size <= 50) { "Maksimal 50 jenis item per struk." }
            require(shares.size in 2..10) { "Jumlah split bill harus antara 2 sampai 10 bagian." }

            val cleanCashier = cashierName.ifBlank { "Kasir Utama" }.take(60)
            val itemsSummary = cartItems.joinToString(", ") { "${it.menu.name} x${it.quantity}" }.take(80)
            val cleanDiscountLabel = if (discountLabel.isNotBlank()) {
                "${discountLabel.take(28)} • Split".take(40)
            } else {
                "Split Bagi Rata"
            }
            val isAdmin = isAdminEmail(auth.currentUser?.email)

            fun buildShareRecord(
                docId: String,
                baseReceipt: String,
                share: SplitPaymentShare,
                createdAtMs: Long
            ): Pair<TransactionRecord, Map<String, Any>> {
                val receiptNum = "$baseReceipt-S${share.shareIndex}/${share.totalShares}".take(60)
                val splitTable = if (orderType == OrderType.DINE_IN && tableNumber.isNotBlank()) {
                    "${tableNumber.take(18)} (${share.shareIndex}/${share.totalShares})".take(30)
                } else {
                    "Split ${share.shareIndex}/${share.totalShares}"
                }
                val lineItem = TransactionLineItem(
                    menuId = "split_${share.shareIndex}_of_${share.totalShares}",
                    name = "Split ${share.shareIndex}/${share.totalShares}: $itemsSummary".take(120),
                    quantity = 1L,
                    unitPrice = share.subtotal,
                    unitCost = share.totalCost,
                    note = "Bagi rata ${share.shareIndex} dari ${share.totalShares} orang"
                )
                val lineMap = mapOf(
                    "menuId" to lineItem.menuId,
                    "name" to lineItem.name,
                    "quantity" to lineItem.quantity,
                    "unitPrice" to lineItem.unitPrice,
                    "unitCost" to lineItem.unitCost,
                    "note" to lineItem.note
                )
                val payload = mapOf(
                    "userId" to uid,
                    "receiptNumber" to receiptNum,
                    "cashierName" to cleanCashier,
                    "orderType" to orderType.label,
                    "tableNumber" to splitTable,
                    "paymentMethod" to share.paymentMethod.label,
                    "items" to listOf(lineMap),
                    "subtotal" to share.subtotal,
                    "discountAmount" to share.discountAmount,
                    "discountLabel" to cleanDiscountLabel,
                    "taxAmount" to share.taxAmount,
                    "totalAmount" to share.totalAmount,
                    "totalCost" to share.totalCost,
                    "cashReceived" to share.cashReceived,
                    "changeAmount" to share.changeAmount,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                val record = TransactionRecord(
                    id = docId,
                    userId = uid,
                    receiptNumber = receiptNum,
                    cashierName = cleanCashier,
                    orderType = orderType.label,
                    tableNumber = splitTable,
                    paymentMethod = share.paymentMethod.label,
                    items = listOf(lineItem),
                    subtotal = share.subtotal,
                    discountAmount = share.discountAmount,
                    discountLabel = cleanDiscountLabel,
                    taxAmount = share.taxAmount,
                    totalAmount = share.totalAmount,
                    totalCost = share.totalCost,
                    cashReceived = share.cashReceived,
                    changeAmount = share.changeAmount,
                    createdAt = Timestamp(Date(createdAtMs))
                )
                return record to payload
            }

            if (isOnline) {
                try {
                    val serverMs = withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                        val existingSub = subRef.get(Source.SERVER).await()
                        if (!existingSub.exists()) {
                            initializeInsideLock(uid).getOrThrow()
                        } else {
                            subRef.update(
                                mapOf(
                                    "lastServerSyncAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            val snap = subRef.get(Source.SERVER).await()
                            val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            snap.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
                                ?: snap.getTimestamp("updatedAt", est)?.toDate()?.time
                                ?: System.currentTimeMillis()
                        }
                    }

                    val baseReceipt = "CGR-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(serverMs))
                    val builtPairs = shares.mapIndexed { idx, share ->
                        buildShareRecord(txRefs[idx].id, baseReceipt, share, serverMs)
                    }

                    db.runTransaction { transaction ->
                        val subSnap = transaction.get(subRef)
                        val locked = subSnap.getBoolean("locked") ?: true
                        val expiredAt = subSnap.getTimestamp("expiredAt")?.toDate()?.time ?: 0L
                        if (!isAdmin && (locked || serverMs >= expiredAt)) {
                            throw IllegalStateException("Langganan telah berakhir atau terkunci. Perpanjang untuk melanjutkan transaksi.")
                        }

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

                        builtPairs.forEachIndexed { idx, (_, payload) ->
                            transaction.set(txRefs[idx], payload)
                        }
                    }.await()

                    return Result.success(
                        SplitCheckoutOutcome(
                            records = builtPairs.map { it.first },
                            queuedOffline = false
                        )
                    )
                } catch (timeout: TimeoutCancellationException) {
                    Log.w("CigaraRepository", "Online split checkout timed out; queueing offline batch", timeout)
                } catch (e: Exception) {
                    if (!isOfflineException(e)) throw e
                    Log.w("CigaraRepository", "Network unavailable during split checkout; queueing offline batch", e)
                }
            }

            // Offline persistence queue path
            val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            val subSnap = runCatching { subRef.get(Source.CACHE).await() }.getOrNull()
            val cachedSyncMs = subSnap?.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
                ?: subSnap?.getTimestamp("updatedAt", est)?.toDate()?.time
                ?: 0L
            val effectiveNowMs = maxOf(cachedSyncMs, System.currentTimeMillis())

            if (!isAdmin) {
                if (subSnap == null || !subSnap.exists()) {
                    throw IllegalStateException("Data langganan belum tersimpan offline. Hubungkan ke internet terlebih dahulu.")
                }
                val locked = subSnap.getBoolean("locked") ?: true
                val expiredAt = subSnap.getTimestamp("expiredAt")?.toDate()?.time ?: 0L
                if (locked || effectiveNowMs >= expiredAt) {
                    throw IllegalStateException("Langganan telah berakhir atau terkunci. Perpanjang untuk melanjutkan transaksi.")
                }
            }

            val batch = db.batch()
            for (item in cartItems) {
                val mRef = userRoot(uid).collection("menus").document(item.menu.id)
                val mSnap = runCatching { mRef.get(Source.CACHE).await() }.getOrNull()
                val currentStock = mSnap?.getLong("stock") ?: item.menu.stock
                if (currentStock < item.quantity) {
                    throw IllegalStateException("Stok '${item.menu.name}' tidak mencukupi (sisa $currentStock).")
                }
                batch.update(
                    mRef,
                    mapOf(
                        "stock" to FieldValue.increment(-item.quantity.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val baseReceipt = "CGR-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(effectiveNowMs))
            val builtPairs = shares.mapIndexed { idx, share ->
                buildShareRecord(txRefs[idx].id, baseReceipt, share, effectiveNowMs)
            }
            builtPairs.forEachIndexed { idx, (_, payload) ->
                batch.set(txRefs[idx], payload)
            }

            batch.commit().addOnFailureListener { err ->
                handleFirestoreError(err, OperationType.CREATE, txCol.path)
                onQueuedSyncFailure?.invoke(err)
            }

            Result.success(
                SplitCheckoutOutcome(
                    records = builtPairs.map { it.first },
                    queuedOffline = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, txCol.path)
            Result.failure(e)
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
    ): Result<Unit> {
        val col = userRoot(userId).collection("menus")
        val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        return try {
            val uid = requireStoreAccess(userId)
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

    override suspend fun deleteMenuItem(userId: String, menuId: String): Result<Unit> {
        val docRef = userRoot(userId).collection("menus").document(menuId)
        return try {
            requireStoreAccess(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    override suspend fun deleteTransaction(userId: String, transactionId: String): Result<Unit> {
        val cleanId = transactionId.trim()
        require(cleanId.isNotEmpty() && cleanId.length <= 128 && !cleanId.contains('/')) {
            "ID transaksi tidak valid."
        }
        val docRef = userRoot(userId).collection("transactions").document(cleanId)
        return try {
            requireStoreAccess(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    override suspend fun deleteTransactionsBulk(userId: String, transactionIds: List<String>): Result<Int> {
        val cleanIds = transactionIds
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= 128 && !it.contains('/') }
            .distinct()
        if (cleanIds.isEmpty()) return Result.success(0)

        val collectionRef = userRoot(userId).collection("transactions")
        return try {
            requireStoreAccess(userId)
            cleanIds.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { txId ->
                    batch.delete(collectionRef.document(txId))
                }
                batch.commit().await()
            }
            Result.success(cleanIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collectionRef.path)
            Result.failure(e)
        }
    }

    override suspend fun addExpense(
        userId: String,
        title: String,
        category: String,
        amount: Long,
        notes: String
    ): Result<Unit> {
        val docRef = userRoot(userId).collection("expenses").document()
        return try {
            val uid = requireStoreAccess(userId)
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

    override suspend fun deleteExpense(userId: String, expenseId: String): Result<Unit> {
        val docRef = userRoot(userId).collection("expenses").document(expenseId)
        return try {
            requireStoreAccess(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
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
    ): Result<Unit> {
        val docRef = userRoot(userId).collection("settings").document("store")
        return try {
            val uid = requireStoreAccess(userId)
            val cleanStoreName = storeName.trim().take(100)
            require(cleanStoreName.isNotEmpty()) { "Nama toko wajib diisi." }
            docRef.update(
                mapOf(
                    "storeName" to cleanStoreName,
                    "storeAddress" to storeAddress.trim().take(200),
                    "storePhone" to storePhone.trim().take(40),
                    "cashierName" to cashierName.trim().ifEmpty { "Kasir Utama" }.take(60),
                    "receiptFooter" to receiptFooter.trim().take(250),
                    "taxEnabled" to taxEnabled,
                    "taxPercent" to taxPercent.coerceIn(0L, 50L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val profileUpdates = if (uid == LocalPosRepository.LOCAL_CASHIER_ID) {
                mapOf(
                    "storeName" to cleanStoreName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "storeName" to cleanStoreName,
                    "ownerEmail" to auth.currentUser?.email.orEmpty().trim().take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            userRoot(uid).update(profileUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    override suspend fun updateStoreQrisImage(
        userId: String,
        qrisBase64: String
    ): Result<Unit> {
        val docRef = userRoot(userId).collection("settings").document("store")
        return try {
            requireStoreAccess(userId)
            val clean = qrisBase64.trim()
            require(clean.length <= 250_000) { "Ukuran gambar QRIS melebihi batas penyimpanan server." }
            docRef.update(
                mapOf(
                    "qrisImageBase64" to clean,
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

    suspend fun syncCashierPinConfig(
        userId: String,
        pinHash: String,
        pinLength: Int,
        pinEnabled: Boolean,
        updatedAtMs: Long
    ): Result<Unit> {
        val docRef = userRoot(userId).collection("settings").document("store")
        return try {
            requireStoreAccess(userId)
            val cleanHash = pinHash.trim().lowercase(Locale.US)
            require(cleanHash.length == 64 && cleanHash.all { it in '0'..'9' || it in 'a'..'f' }) {
                "Format hash PIN tidak valid."
            }
            val existingUpdatedAtMs = runCatching {
                docRef.get(Source.SERVER).await().getLong("cashierPinUpdatedAtMs") ?: 0L
            }.getOrDefault(0L)
            val effectiveUpdatedAtMs = maxOf(updatedAtMs.coerceAtLeast(0L), existingUpdatedAtMs + 1L)
            docRef.update(
                mapOf(
                    "cashierPinHash" to cleanHash,
                    "cashierPinLength" to pinLength.coerceIn(PinPreferencesManager.MIN_PIN_LENGTH, PinPreferencesManager.MAX_PIN_LENGTH),
                    "cashierPinEnabled" to pinEnabled,
                    "cashierPinUpdatedAtMs" to effectiveUpdatedAtMs,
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

    suspend fun adminResetStoreCashierPin(
        targetUserId: String,
        newPin: String
    ): Result<Unit> {
        val docRef = userRoot(targetUserId).collection("settings").document("store")
        return try {
            requireUserId()
            requireAdmin()
            require(targetUserId.isNotBlank()) { "Toko klien belum dipilih." }
            val cleanPin = newPin.trim()
            require(cleanPin.length in PinPreferencesManager.MIN_PIN_LENGTH..PinPreferencesManager.MAX_PIN_LENGTH && cleanPin.all { it.isDigit() }) {
                "PIN baru harus terdiri dari 4 hingga 6 angka."
            }
            val existingUpdatedAtMs = runCatching {
                docRef.get(Source.SERVER).await().getLong("cashierPinUpdatedAtMs") ?: 0L
            }.getOrDefault(0L)
            val nowMs = maxOf(System.currentTimeMillis(), existingUpdatedAtMs + 1L)
            val hashed = PinPreferencesManager.computePinHash(targetUserId, cleanPin)
            docRef.update(
                mapOf(
                    "cashierPinHash" to hashed,
                    "cashierPinLength" to cleanPin.length,
                    "cashierPinEnabled" to true,
                    "cashierPinUpdatedAtMs" to nowMs,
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
    override suspend fun redeemVoucherCode(userId: String, rawCode: String): Result<Long> {
        val code = rawCode.trim().uppercase(Locale.US)
        val voucherRef = userRoot(userId).collection("vouchers").document(code)
        val subRef = userRoot(userId).collection("subscription").document("current")
        val payRef = userRoot(userId).collection("subscription_payments").document()
        return try {
            val uid = requireStoreAccess(userId)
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
                        "lastVoucherCode" to code,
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

    // --- ADMIN OPERATIONS (idhamajja1122@gmail.com) ---

    suspend fun adminExtendDays(targetUserId: String, days: Long): Result<Unit> {
        val subRef = userRoot(targetUserId).collection("subscription").document("current")
        val payRef = userRoot(targetUserId).collection("subscription_payments").document()
        return try {
            requireUserId()
            requireAdmin()
            require(targetUserId.isNotBlank()) { "Toko klien belum dipilih." }

            // Probe authoritative server clock directly on target store subscription doc
            val initialSnap = subRef.get(Source.SERVER).await()
            if (!initialSnap.exists()) {
                throw IllegalStateException("Data langganan toko belum tersedia.")
            }
            subRef.update(
                mapOf(
                    "lastServerSyncAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val syncedSnap = subRef.get(Source.SERVER).await()
            val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            val serverNowMs = syncedSnap.getTimestamp("lastServerSyncAt", est)?.toDate()?.time
                ?: syncedSnap.getTimestamp("updatedAt", est)?.toDate()?.time
                ?: System.currentTimeMillis()

            db.runTransaction { transaction ->
                val snap = transaction.get(subRef)
                val currentExpMs = snap.getTimestamp("expiredAt")?.toDate()?.time ?: serverNowMs
                val baseMs = maxOf(serverNowMs, currentExpMs)
                val newExpiry = Timestamp(Date(baseMs + days * 86_400_000L))
                transaction.update(
                    subRef,
                    mapOf(
                        "planName" to "Admin (+$days Hari)",
                        "locked" to false,
                        "expiredAt" to newExpiry,
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(
                    payRef,
                    mapOf(
                        "userId" to targetUserId,
                        "packageLabel" to "Perpanjangan Admin (+$days Hari)",
                        "method" to "Admin Idham Store",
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

    suspend fun adminSetExpiryTimestamp(targetUserId: String, expiryMs: Long): Result<Unit> {
        val subRef = userRoot(targetUserId).collection("subscription").document("current")
        return try {
            requireUserId()
            requireAdmin()
            require(targetUserId.isNotBlank()) { "Toko klien belum dipilih." }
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

    suspend fun adminToggleLock(targetUserId: String, locked: Boolean): Result<Unit> {
        val subRef = userRoot(targetUserId).collection("subscription").document("current")
        return try {
            requireUserId()
            requireAdmin()
            require(targetUserId.isNotBlank()) { "Toko klien belum dipilih." }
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

    suspend fun adminGenerateVoucher(targetUserId: String, customCode: String, durationDays: Long): Result<String> {
        val code = customCode.trim().uppercase(Locale.US).ifBlank {
            CigaraVoucherCodec.generateToken(durationDays)
        }
        val docRef = userRoot(targetUserId).collection("vouchers").document(code)
        return try {
            requireUserId()
            requireAdmin()
            require(targetUserId.isNotBlank()) { "Toko klien belum dipilih." }
            require(code.length in 4..40 && code.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                "Kode hanya boleh huruf, angka, dan tanda hubung (-)."
            }
            docRef.set(
                mapOf(
                    "userId" to targetUserId,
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
        targetUserId: String,
        priceMonthly: Long,
        priceQuarterly: Long,
        adminWhatsapp: String,
        adminBankInfo: String
    ): Result<Unit> {
        val subRef = userRoot(targetUserId).collection("subscription").document("current")
        return try {
            requireUserId()
            requireAdmin()
            require(targetUserId.isNotBlank()) { "Toko klien belum dipilih." }
            val normalizedWa = adminWhatsapp.filter { it.isDigit() }.let { digits ->
                when {
                    digits.isBlank() -> "6281282845709"
                    digits.startsWith("0") -> "62" + digits.drop(1)
                    else -> digits
                }
            }.take(30)
            subRef.update(
                mapOf(
                    "priceMonthly" to priceMonthly.coerceAtLeast(0L),
                    "priceQuarterly" to priceQuarterly.coerceAtLeast(0L),
                    "adminWhatsapp" to normalizedWa,
                    "adminBankInfo" to adminBankInfo.trim().ifBlank { "SeaBank : 901829066443" }.take(200),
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

    suspend fun adminSyncLocalPinTenantSnapshot(
        profile: TenantProfile,
        settings: StoreSettings,
        subscription: SubscriptionStatus
    ): Result<Unit> {
        val targetId = profile.userId.ifBlank { LocalPosRepository.LOCAL_CASHIER_ID }
        val tenantRef = userRoot(targetId)
        val settingsRef = tenantRef.collection("settings").document("store")
        val subRef = tenantRef.collection("subscription").document("current")
        return try {
            requireUserId()
            requireAdmin()

            val cleanStoreName = settings.storeName.trim().ifBlank { "CIGARA - COFFEE AND EATERY" }.take(100)
            val cleanOwnerEmail = profile.ownerEmail.trim().ifBlank { "Kasir Utama (Mode PIN • Lokal)" }.take(120)

            val tenantSnap = tenantRef.get(Source.SERVER).await()
            if (!tenantSnap.exists()) {
                tenantRef.set(
                    mapOf(
                        "userId" to targetId,
                        "ownerEmail" to cleanOwnerEmail,
                        "storeName" to cleanStoreName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                tenantRef.update(
                    mapOf(
                        "ownerEmail" to cleanOwnerEmail,
                        "storeName" to cleanStoreName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val settingsSnap = settingsRef.get(Source.SERVER).await()
            if (!settingsSnap.exists()) {
                settingsRef.set(
                    mapOf(
                        "userId" to targetId,
                        "storeName" to cleanStoreName,
                        "storeAddress" to settings.storeAddress.trim().take(200),
                        "storePhone" to settings.storePhone.trim().take(40),
                        "cashierName" to settings.cashierName.trim().ifBlank { "Kasir Utama" }.take(60),
                        "receiptFooter" to settings.receiptFooter.trim().take(250),
                        "taxEnabled" to settings.taxEnabled,
                        "taxPercent" to settings.taxPercent.coerceIn(0L, 50L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                settingsRef.update(
                    mapOf(
                        "storeName" to cleanStoreName,
                        "storeAddress" to settings.storeAddress.trim().take(200),
                        "storePhone" to settings.storePhone.trim().take(40),
                        "cashierName" to settings.cashierName.trim().ifBlank { "Kasir Utama" }.take(60),
                        "receiptFooter" to settings.receiptFooter.trim().take(250),
                        "taxEnabled" to settings.taxEnabled,
                        "taxPercent" to settings.taxPercent.coerceIn(0L, 50L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val cleanPlan = subscription.planName.trim().ifBlank { "Trial 7 Hari" }.take(80)
            val cleanWa = subscription.adminWhatsapp.filter { it.isDigit() }.let { digits ->
                when {
                    digits.length < 5 -> "6281282845709"
                    digits.startsWith("0") -> "62" + digits.drop(1)
                    else -> digits
                }
            }.take(30)
            val cleanBank = subscription.adminBankInfo.trim().ifBlank { "SeaBank : 901829066443" }.take(200)
            val expTs = subscription.expiredAt ?: Timestamp(Date(System.currentTimeMillis() + 7L * 86_400_000L))

            val subSnap = subRef.get(Source.SERVER).await()
            if (!subSnap.exists()) {
                subRef.set(
                    mapOf(
                        "userId" to targetId,
                        "planName" to cleanPlan,
                        "locked" to subscription.locked,
                        "expiredAt" to expTs,
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "priceMonthly" to subscription.priceMonthly.coerceIn(0L, 100_000_000L),
                        "priceQuarterly" to subscription.priceQuarterly.coerceIn(0L, 300_000_000L),
                        "adminWhatsapp" to cleanWa,
                        "adminBankInfo" to cleanBank,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                subRef.update(
                    mapOf(
                        "planName" to cleanPlan,
                        "locked" to subscription.locked,
                        "expiredAt" to expTs,
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "priceMonthly" to subscription.priceMonthly.coerceIn(0L, 100_000_000L),
                        "priceQuarterly" to subscription.priceQuarterly.coerceIn(0L, 300_000_000L),
                        "adminWhatsapp" to cleanWa,
                        "adminBankInfo" to cleanBank,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, tenantRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminEnsureMainStoreCloudSeeded(
        settings: StoreSettings,
        subscription: SubscriptionStatus,
        localMenus: List<MenuItem>,
        localTransactions: List<TransactionRecord>,
        localExpenses: List<ExpenseRecord>,
        pinHash: String,
        pinLength: Int,
        pinEnabled: Boolean,
        pinUpdatedAtMs: Long
    ): Result<Unit> {
        val targetId = LocalPosRepository.LOCAL_CASHIER_ID
        val tenantRef = userRoot(targetId)
        val settingsRef = tenantRef.collection("settings").document("store")
        val subRef = tenantRef.collection("subscription").document("current")
        return try {
            requireUserId()
            requireAdmin()

            val cleanStoreName = settings.storeName.trim().ifBlank { "CIGARA - COFFEE AND EATERY" }.take(100)
            val tenantSnap = tenantRef.get(Source.SERVER).await()
            if (!tenantSnap.exists()) {
                tenantRef.set(
                    mapOf(
                        "userId" to targetId,
                        "ownerEmail" to "Kasir Utama (Cloud Multi-Device)",
                        "storeName" to cleanStoreName,
                        "authorizedEmails" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val settingsSnap = settingsRef.get(Source.SERVER).await()
            val cleanHash = pinHash.trim().lowercase(Locale.US)
            val hasValidHash = cleanHash.length == 64 && cleanHash.all { it in '0'..'9' || it in 'a'..'f' }
            if (!settingsSnap.exists()) {
                val settingsMap = mutableMapOf<String, Any>(
                    "userId" to targetId,
                    "storeName" to cleanStoreName,
                    "storeAddress" to settings.storeAddress.trim().take(200),
                    "storePhone" to settings.storePhone.trim().take(40),
                    "cashierName" to settings.cashierName.trim().ifBlank { "Kasir Utama" }.take(60),
                    "receiptFooter" to settings.receiptFooter.trim().take(250),
                    "taxEnabled" to settings.taxEnabled,
                    "taxPercent" to settings.taxPercent.coerceIn(0L, 50L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (settings.qrisImageBase64.isNotBlank() && settings.qrisImageBase64.length <= 250_000) {
                    settingsMap["qrisImageBase64"] = settings.qrisImageBase64
                }
                if (hasValidHash) {
                    settingsMap["cashierPinHash"] = cleanHash
                    settingsMap["cashierPinLength"] = pinLength.coerceIn(PinPreferencesManager.MIN_PIN_LENGTH, PinPreferencesManager.MAX_PIN_LENGTH)
                    settingsMap["cashierPinEnabled"] = pinEnabled
                    settingsMap["cashierPinUpdatedAtMs"] = maxOf(pinUpdatedAtMs, System.currentTimeMillis())
                }
                settingsRef.set(settingsMap).await()
            }

            val subSnap = subRef.get(Source.SERVER).await()
            if (!subSnap.exists()) {
                val cleanWa = subscription.adminWhatsapp.filter { it.isDigit() }.let { digits ->
                    when {
                        digits.length < 5 -> "6281282845709"
                        digits.startsWith("0") -> "62" + digits.drop(1)
                        else -> digits
                    }
                }.take(30)
                val expTs = subscription.expiredAt ?: Timestamp(Date(System.currentTimeMillis() + 7L * 86_400_000L))
                subRef.set(
                    mapOf(
                        "userId" to targetId,
                        "planName" to subscription.planName.trim().ifBlank { "Trial 7 Hari" }.take(80),
                        "locked" to subscription.locked,
                        "expiredAt" to expTs,
                        "lastServerSyncAt" to FieldValue.serverTimestamp(),
                        "priceMonthly" to subscription.priceMonthly.coerceIn(0L, 100_000_000L),
                        "priceQuarterly" to subscription.priceQuarterly.coerceIn(0L, 300_000_000L),
                        "adminWhatsapp" to cleanWa,
                        "adminBankInfo" to subscription.adminBankInfo.trim().ifBlank { "SeaBank : 901829066443" }.take(200),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val existingMenus = tenantRef.collection("menus").limit(1).get(Source.SERVER).await()
            if (existingMenus.isEmpty && localMenus.isNotEmpty()) {
                localMenus.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { menu ->
                        val docId = menu.id.takeIf { it.isNotBlank() && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                            ?: tenantRef.collection("menus").document().id
                        batch.set(
                            tenantRef.collection("menus").document(docId),
                            mapOf(
                                "userId" to targetId,
                                "name" to menu.name.trim().ifBlank { "Menu" }.take(100),
                                "category" to if (menu.category in listOf("Kopi", "Non-Kopi", "Makanan Berat", "Camilan")) menu.category else "Kopi",
                                "costPrice" to menu.costPrice.coerceIn(0L, 100_000_000L),
                                "sellingPrice" to menu.sellingPrice.coerceIn(0L, 100_000_000L),
                                "stock" to menu.stock.coerceIn(0L, 1_000_000L),
                                "imageUri" to menu.imageUri.take(1000),
                                "available" to menu.available,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
            }

            val existingExpenses = tenantRef.collection("expenses").limit(1).get(Source.SERVER).await()
            if (existingExpenses.isEmpty && localExpenses.isNotEmpty()) {
                localExpenses.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { exp ->
                        val docId = exp.id.takeIf { it.isNotBlank() && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                            ?: tenantRef.collection("expenses").document().id
                        batch.set(
                            tenantRef.collection("expenses").document(docId),
                            mapOf(
                                "userId" to targetId,
                                "title" to exp.title.trim().ifBlank { "Pengeluaran" }.take(120),
                                "category" to exp.category.trim().ifBlank { "Operasional" }.take(50),
                                "amount" to exp.amount.coerceIn(0L, 1_000_000_000L),
                                "notes" to exp.notes.trim().take(300),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
            }

            val existingTxs = tenantRef.collection("transactions").limit(1).get(Source.SERVER).await()
            if (existingTxs.isEmpty && localTransactions.isNotEmpty()) {
                localTransactions.take(200).chunked(200).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { tx ->
                        val docId = tx.id.takeIf { it.isNotBlank() && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                            ?: tenantRef.collection("transactions").document().id
                        val itemsList = tx.items.take(50).map { line ->
                            mapOf(
                                "menuId" to line.menuId,
                                "name" to line.name,
                                "quantity" to line.quantity,
                                "unitPrice" to line.unitPrice,
                                "unitCost" to line.unitCost,
                                "note" to line.note.take(100)
                            )
                        }
                        if (itemsList.isNotEmpty()) {
                            batch.set(
                                tenantRef.collection("transactions").document(docId),
                                mapOf(
                                    "userId" to targetId,
                                    "receiptNumber" to tx.receiptNumber.trim().ifBlank { "CGR-MIG-$docId" }.take(60),
                                    "cashierName" to tx.cashierName.trim().ifBlank { "Kasir Utama" }.take(60),
                                    "orderType" to if (tx.orderType in listOf("Dine-In", "Takeaway")) tx.orderType else "Dine-In",
                                    "tableNumber" to tx.tableNumber.take(30),
                                    "paymentMethod" to if (tx.paymentMethod in listOf("Tunai", "QRIS", "Transfer/Debit")) tx.paymentMethod else "Tunai",
                                    "items" to itemsList,
                                    "subtotal" to tx.subtotal.coerceAtLeast(0L),
                                    "discountAmount" to tx.discountAmount.coerceAtLeast(0L),
                                    "discountLabel" to tx.discountLabel.take(40),
                                    "taxAmount" to tx.taxAmount.coerceAtLeast(0L),
                                    "totalAmount" to tx.totalAmount.coerceAtLeast(0L),
                                    "totalCost" to tx.totalCost.coerceAtLeast(0L),
                                    "cashReceived" to tx.cashReceived.coerceAtLeast(0L),
                                    "changeAmount" to tx.changeAmount.coerceAtLeast(0L),
                                    "createdAt" to (tx.createdAt ?: FieldValue.serverTimestamp())
                                )
                            )
                        }
                    }
                    batch.commit().await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, tenantRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminAddMainCashierMember(rawEmail: String): Result<Unit> {
        val cleanEmail = rawEmail.trim().lowercase(Locale.US)
        val targetId = LocalPosRepository.LOCAL_CASHIER_ID
        val tenantRef = userRoot(targetId)
        val memberKey = hashEmailKey(cleanEmail)
        val memberRef = tenantRef.collection("members").document(memberKey)
        return try {
            requireUserId()
            requireAdmin()
            require(cleanEmail.length in 5..120 && cleanEmail.contains('@') && cleanEmail.contains('.')) {
                "Masukkan alamat Gmail yang valid."
            }
            require(!isAdminEmail(cleanEmail)) {
                "Akun Admin sudah memiliki akses penuh otomatis."
            }

            val tenantSnap = tenantRef.get(Source.SERVER).await()
            if (!tenantSnap.exists()) {
                throw IllegalStateException("Aktifkan Cloud Kasir Utama terlebih dahulu.")
            }

            val memberSnap = memberRef.get(Source.SERVER).await()
            val batch = db.batch()
            batch.update(
                tenantRef,
                mapOf(
                    "authorizedEmails" to FieldValue.arrayUnion(cleanEmail),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Members collection disallows updates by rule; only create when missing so re-adding safely repairs authorizedEmails.
            if (!memberSnap.exists()) {
                batch.set(
                    memberRef,
                    mapOf(
                        "userId" to targetId,
                        "email" to cleanEmail,
                        "memberId" to memberKey,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, memberRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminRemoveMainCashierMember(rawEmail: String): Result<Unit> {
        val cleanEmail = rawEmail.trim().lowercase(Locale.US)
        val targetId = LocalPosRepository.LOCAL_CASHIER_ID
        val tenantRef = userRoot(targetId)
        val memberKey = hashEmailKey(cleanEmail)
        val memberRef = tenantRef.collection("members").document(memberKey)
        return try {
            requireUserId()
            requireAdmin()
            val batch = db.batch()
            batch.update(
                tenantRef,
                mapOf(
                    "authorizedEmails" to FieldValue.arrayRemove(cleanEmail),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(memberRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, memberRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteTenantStore(targetUserId: String): Result<Unit> {
        val tenantRef = userRoot(targetUserId)
        return try {
            val adminUid = requireUserId()
            requireAdmin()
            require(targetUserId.isNotBlank()) { "Toko klien tidak valid." }
            require(targetUserId != LocalPosRepository.LOCAL_CASHIER_ID) {
                "Toko Kasir Utama tidak boleh dihapus."
            }
            require(targetUserId != adminUid) {
                "Akun Admin sendiri tidak boleh dihapus."
            }

            val subCollections = listOf(
                "menus",
                "transactions",
                "expenses",
                "vouchers",
                "subscription_payments",
                "settings",
                "subscription"
            )
            for (colName in subCollections) {
                val colRef = tenantRef.collection(colName)
                while (true) {
                    val snap = colRef.limit(350).get(Source.SERVER).await()
                    if (snap.isEmpty) break
                    val batch = db.batch()
                    snap.documents.forEach { doc -> batch.delete(doc.reference) }
                    batch.commit().await()
                }
            }
            tenantRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, tenantRef.path)
            Result.failure(e)
        }
    }

    suspend fun exportAllDatabaseBackupCsv(
        tenants: List<TenantProfile>,
        fallbackStoreName: String,
        localMenus: List<MenuItem> = emptyList(),
        localTransactions: List<TransactionRecord> = emptyList()
    ): Result<DatabaseBackupResult> {
        return try {
            val uid = requireUserId()
            requireAdmin()

            val targetStores = if (tenants.isNotEmpty()) {
                tenants
            } else {
                listOf(
                    TenantProfile(
                        userId = uid,
                        storeName = fallbackStoreName.ifBlank { "CIGARA - COFFEE AND EATERY" }
                    )
                )
            }

            val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            val isoFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

            val allMenus = mutableListOf<Pair<TenantProfile, MenuItem>>()
            val allTransactions = mutableListOf<Pair<TenantProfile, TransactionRecord>>()

            for (store in targetStores) {
                if (store.userId == LocalPosRepository.LOCAL_CASHIER_ID) {
                    localMenus.forEach { allMenus += store to it }
                    localTransactions.forEach { allTransactions += store to it }
                    continue
                }
                val menuSnap = userRoot(store.userId)
                    .collection("menus")
                    .orderBy("name", Query.Direction.ASCENDING)
                    .get(Source.DEFAULT)
                    .await()
                val storeMenus = menuSnap.toObjects(MenuItem::class.java, est)
                storeMenus.forEach { allMenus += store to it }

                val txSnap = userRoot(store.userId)
                    .collection("transactions")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .get(Source.DEFAULT)
                    .await()
                val storeTxs = txSnap.toObjects(TransactionRecord::class.java, est)
                storeTxs.forEach { allTransactions += store to it }
            }

            val csv = buildString {
                append('\uFEFF')
                appendLine("# CIGARA POS DATABASE BACKUP")
                appendLine("exported_at,total_stores,total_menus,total_transactions")
                appendLine(
                    listOf(
                        isoFormat.format(Date()),
                        targetStores.size.toString(),
                        allMenus.size.toString(),
                        allTransactions.size.toString()
                    ).joinToString(",") { csvEscape(it) }
                )
                appendLine()
                appendLine("# MENU DATA")
                appendLine("store_name,store_user_id,menu_id,name,category,cost_price,selling_price,stock,available,image_uri,updated_at")
                for ((store, menu) in allMenus) {
                    val updatedAtStr = menu.updatedAt?.toDate()?.let { isoFormat.format(it) } ?: ""
                    appendLine(
                        listOf(
                            store.storeName,
                            store.userId,
                            menu.id,
                            menu.name,
                            menu.category,
                            menu.costPrice.toString(),
                            menu.sellingPrice.toString(),
                            menu.stock.toString(),
                            menu.available.toString(),
                            menu.imageUri,
                            updatedAtStr
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
                appendLine()
                appendLine("# TRANSACTION DATA")
                appendLine("store_name,store_user_id,transaction_id,receipt_number,cashier_name,order_type,table_number,payment_method,subtotal,discount_label,discount_amount,tax_amount,total_amount,total_cost,cash_received,change_amount,items_summary,created_at")
                for ((store, tx) in allTransactions) {
                    val createdAtStr = tx.createdAt?.toDate()?.let { isoFormat.format(it) } ?: ""
                    val itemsSummary = tx.items.joinToString("; ") { line ->
                        val noteSuffix = if (line.note.isNotBlank()) " [${line.note}]" else ""
                        "${line.quantity}x ${line.name} (${line.unitPrice})$noteSuffix"
                    }
                    appendLine(
                        listOf(
                            store.storeName,
                            store.userId,
                            tx.id,
                            tx.receiptNumber,
                            tx.cashierName,
                            tx.orderType,
                            tx.tableNumber,
                            tx.paymentMethod,
                            tx.subtotal.toString(),
                            tx.discountLabel,
                            tx.discountAmount.toString(),
                            tx.taxAmount.toString(),
                            tx.totalAmount.toString(),
                            tx.totalCost.toString(),
                            tx.cashReceived.toString(),
                            tx.changeAmount.toString(),
                            itemsSummary,
                            createdAtStr
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
            }

            Result.success(
                DatabaseBackupResult(
                    fileName = "cigara_pos_backup_$fileStamp.csv",
                    csvContent = csv,
                    menuCount = allMenus.size,
                    transactionCount = allTransactions.size,
                    storeCount = targetStores.size
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/*/backup")
            Result.failure(e)
        }
    }

    private fun csvEscape(raw: String): String {
        val clean = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val needsQuotes = clean.contains(',') || clean.contains('"') || clean.startsWith(' ') || clean.endsWith(' ')
        return if (needsQuotes) "\"${clean.replace("\"", "\"\"")}\"" else clean
    }
}
