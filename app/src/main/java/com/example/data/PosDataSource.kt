package com.example.data

import com.example.model.CartItem
import com.example.model.CheckoutOutcome
import com.example.model.ExpenseRecord
import com.example.model.MenuItem
import com.example.model.OrderType
import com.example.model.PaymentMethod
import com.example.model.SplitCheckoutOutcome
import com.example.model.SplitPaymentShare
import com.example.model.StoreSettings
import com.example.model.SubscriptionStatus
import com.example.model.TransactionFeed
import kotlinx.coroutines.flow.Flow

interface PosDataSource {
    fun observeSubscription(userId: String): Flow<SubscriptionStatus?>
    fun observeSettings(userId: String): Flow<StoreSettings?>
    fun observeMenus(userId: String): Flow<List<MenuItem>>
    fun observeTransactionsWithMetadata(userId: String): Flow<TransactionFeed>
    fun observeExpenses(userId: String): Flow<List<ExpenseRecord>>

    suspend fun waitForPendingWrites(): Result<Unit>
    suspend fun syncServerTimeAndInitializeStore(userId: String, isOnline: Boolean = true): Result<Long>
    suspend fun probeServerTime(userId: String, isOnline: Boolean = true): Result<Long>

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
        changeAmount: Long,
        isOnline: Boolean = true,
        onQueuedSyncFailure: ((Throwable) -> Unit)? = null
    ): Result<CheckoutOutcome>

    suspend fun checkoutSplitShares(
        userId: String,
        cartItems: List<CartItem>,
        orderType: OrderType,
        tableNumber: String,
        cashierName: String,
        discountLabel: String,
        shares: List<SplitPaymentShare>,
        isOnline: Boolean = true,
        onQueuedSyncFailure: ((Throwable) -> Unit)? = null
    ): Result<SplitCheckoutOutcome>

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
    ): Result<Unit>

    suspend fun deleteMenuItem(userId: String, menuId: String): Result<Unit>
    suspend fun deleteTransaction(userId: String, transactionId: String): Result<Unit>
    suspend fun deleteTransactionsBulk(userId: String, transactionIds: List<String>): Result<Int>

    suspend fun addExpense(
        userId: String,
        title: String,
        category: String,
        amount: Long,
        notes: String
    ): Result<Unit>

    suspend fun deleteExpense(userId: String, expenseId: String): Result<Unit>

    suspend fun updateStoreSettings(
        userId: String,
        storeName: String,
        storeAddress: String,
        storePhone: String,
        cashierName: String,
        receiptFooter: String,
        taxEnabled: Boolean,
        taxPercent: Long
    ): Result<Unit>

    suspend fun redeemVoucherCode(userId: String, rawCode: String): Result<Long>

    suspend fun activateDirectPayment(
        userId: String,
        packageLabel: String,
        method: String,
        amount: Long,
        durationDays: Long,
        referenceNote: String = ""
    ): Result<Long>
}
