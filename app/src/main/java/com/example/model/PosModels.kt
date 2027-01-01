package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MenuCategory(val label: String) {
    ALL("Semua"),
    KOPI("Kopi"),
    NON_KOPI("Non-Kopi"),
    MAKANAN_BERAT("Makanan Berat"),
    CAMILAN("Camilan");

    companion object {
        val selectableCategories = listOf(KOPI, NON_KOPI, MAKANAN_BERAT, CAMILAN)
        fun fromLabel(raw: String): MenuCategory =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) } ?: KOPI
    }
}

enum class OrderType(val label: String) {
    DINE_IN("Dine-In"),
    TAKEAWAY("Takeaway");

    companion object {
        fun fromLabel(raw: String): OrderType =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) } ?: DINE_IN
    }
}

enum class PaymentMethod(val label: String) {
    TUNAI("Tunai"),
    QRIS("QRIS"),
    TRANSFER("Transfer/Debit");

    companion object {
        fun fromLabel(raw: String): PaymentMethod =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) } ?: TUNAI
    }
}

enum class DiscountMode {
    PERCENT,
    NOMINAL
}

enum class ReportPeriod(val label: String) {
    TODAY("Hari Ini"),
    THIS_WEEK("Minggu Ini"),
    THIS_MONTH("Bulan Ini"),
    CUSTOM("Rentang Tanggal")
}

@Keep
@IgnoreExtraProperties
data class TenantProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ownerEmail: String = "",
    val storeName: String = "CIGARA - COFFEE AND EATERY",
    val authorizedEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MainCashierMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val memberId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionStatus(
    @DocumentId val id: String = "current",
    val userId: String = "",
    val planName: String = "Trial 7 Hari",
    val locked: Boolean = false,
    val expiredAt: Timestamp? = null,
    val lastServerSyncAt: Timestamp? = null,
    val priceMonthly: Long = 150_000L,
    val priceQuarterly: Long = 400_000L,
    val adminWhatsapp: String = "6281282845709",
    val adminBankInfo: String = "SeaBank : 901829066443",
    val lastVoucherCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoreSettings(
    @DocumentId val id: String = "store",
    val userId: String = "",
    val storeName: String = "CIGARA - COFFEE AND EATERY",
    val storeAddress: String = "Jl. Pantai Tropis No. 18, Bali - Indonesia",
    val storePhone: String = "0812-3456-7890",
    val cashierName: String = "Kasir Utama",
    val receiptFooter: String = "Terima kasih atas kunjungan Anda! Sampai jumpa kembali.",
    val taxEnabled: Boolean = true,
    val taxPercent: Long = 10L,
    val cashierPinHash: String = "",
    val cashierPinLength: Int = 4,
    val cashierPinEnabled: Boolean = true,
    val cashierPinUpdatedAtMs: Long = 0L,
    val qrisImageBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MenuItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = MenuCategory.KOPI.label,
    val costPrice: Long = 0L,
    val sellingPrice: Long = 0L,
    val stock: Long = 0L,
    val imageUri: String = "",
    val available: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

const val LOW_STOCK_THRESHOLD: Long = 5L

fun MenuItem.isOutOfStock(): Boolean = !available || stock <= 0L

fun MenuItem.isLowStock(threshold: Long = LOW_STOCK_THRESHOLD): Boolean =
    available && stock in 1L..threshold

@Keep
@IgnoreExtraProperties
data class TransactionLineItem(
    val menuId: String = "",
    val name: String = "",
    val quantity: Long = 1L,
    val unitPrice: Long = 0L,
    val unitCost: Long = 0L,
    val note: String = ""
)

@Keep
@IgnoreExtraProperties
data class TransactionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val receiptNumber: String = "",
    val cashierName: String = "",
    val orderType: String = OrderType.DINE_IN.label,
    val tableNumber: String = "",
    val paymentMethod: String = PaymentMethod.TUNAI.label,
    val items: List<TransactionLineItem> = emptyList(),
    val subtotal: Long = 0L,
    val discountAmount: Long = 0L,
    val discountLabel: String = "",
    val taxAmount: Long = 0L,
    val totalAmount: Long = 0L,
    val totalCost: Long = 0L,
    val cashReceived: Long = 0L,
    val changeAmount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExpenseRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "Bahan Baku",
    val amount: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoucherToken(
    @DocumentId val id: String = "",
    val userId: String = "",
    val code: String = "",
    val durationDays: Long = 30L,
    val used: Boolean = false,
    val usedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val packageLabel: String = "",
    val method: String = "",
    val amount: Long = 0L,
    val durationDays: Long = 30L,
    val status: String = "PAID",
    val referenceCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CartItem(
    val menu: MenuItem,
    val quantity: Int,
    val note: String = ""
)

data class FinancialSummary(
    val grossRevenue: Long = 0L,
    val totalHpp: Long = 0L,
    val totalExpenses: Long = 0L,
    val netProfit: Long = 0L,
    val transactionCount: Int = 0,
    val bestSellers: List<BestSellerEntry> = emptyList(),
    val dailySeries: List<DailyChartPoint> = emptyList()
)

data class BestSellerEntry(
    val name: String,
    val quantitySold: Long,
    val revenue: Long
)

data class DailyChartPoint(
    val label: String,
    val revenue: Long,
    val profit: Long
)

data class DailySalesVolumePoint(
    val label: String,
    val fullDateLabel: String,
    val itemsSold: Long,
    val transactionCount: Int,
    val revenue: Long
)

data class DatabaseBackupResult(
    val fileName: String,
    val csvContent: String,
    val menuCount: Int,
    val transactionCount: Int,
    val storeCount: Int
)

data class TransactionFeed(
    val transactions: List<TransactionRecord> = emptyList(),
    val pendingWriteIds: Set<String> = emptySet(),
    val isFromCache: Boolean = false
)

data class CheckoutOutcome(
    val record: TransactionRecord,
    val queuedOffline: Boolean
)

enum class SplitBillMode(val label: String) {
    BY_ITEM("Pilih Item"),
    EQUAL("Bagi Rata")
}

data class SplitPaymentShare(
    val shareIndex: Int,
    val totalShares: Int,
    val paymentMethod: PaymentMethod,
    val subtotal: Long,
    val discountAmount: Long,
    val taxAmount: Long,
    val totalAmount: Long,
    val totalCost: Long,
    val cashReceived: Long,
    val changeAmount: Long
)

data class SplitCheckoutOutcome(
    val records: List<TransactionRecord>,
    val queuedOffline: Boolean
)

object Formatters {
    private val idrLocale: Locale = Locale.forLanguageTag("id-ID")
    private val currencyFormat = NumberFormat.getNumberInstance(idrLocale)

    fun rupiah(amount: Long): String {
        val sign = if (amount < 0) "-" else ""
        return "${sign}Rp${currencyFormat.format(kotlin.math.abs(amount))}"
    }

    fun dateTime(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return "-"
        return SimpleDateFormat("dd MMM yyyy, HH:mm", idrLocale).format(date)
    }

    fun dateOnly(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return "-"
        return SimpleDateFormat("dd MMM yyyy", idrLocale).format(date)
    }

    fun shortDay(date: Date): String {
        return SimpleDateFormat("dd/MM", idrLocale).format(date)
    }

    fun dayWithWeekday(date: Date): String {
        return SimpleDateFormat("EEE, dd MMM", idrLocale).format(date)
    }

    fun receiptDateTime(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        return SimpleDateFormat("dd/MM/yy HH:mm", idrLocale).format(date)
    }
}
